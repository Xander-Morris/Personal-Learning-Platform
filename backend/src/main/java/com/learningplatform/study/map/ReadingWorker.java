package com.learningplatform.study.map;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import com.learningplatform.storage.FileStorage;
import com.learningplatform.study.model.BadAnswerException;
import com.learningplatform.study.model.FoundExam;
import com.learningplatform.study.model.FoundTopic;
import com.learningplatform.study.model.ModelOfflineException;
import com.learningplatform.study.model.PieceReader;
import com.learningplatform.study.model.TopicMatcher;
import com.learningplatform.study.text.FileText;
import com.learningplatform.study.text.HtmlText;
import com.learningplatform.study.text.Page;
import com.learningplatform.study.text.Piece;
import com.learningplatform.study.text.Pieces;

import lombok.RequiredArgsConstructor;

/** Reads new and changed material with the local model, one item at a time. Not in a transaction: answers take seconds. */
@Component
@RequiredArgsConstructor
public class ReadingWorker {
    private static final Logger log = LoggerFactory.getLogger(ReadingWorker.class);

    private final StudyStore store;
    private final PieceReader reader;
    private final TopicMatcher matcher;
    private final AssignmentLinker linker;
    private final FileStorage storage;
    private final Clock clock;
    private volatile boolean offline;

    /** Reads until nothing is left, reading is paused, or Ollama can't be reached. */
    public void work() {
        store.forgetMissingItems();
        try {
            store.finishedCourses().forEach(this::link);
            for (Optional<Item> item = store.nextItem(); item.isPresent(); item = store.nextItem()) {
                read(item.get());
                if (store.finishedCourses().contains(item.get().courseId())) {
                    link(item.get().courseId());
                }
            }
            offline = false;
        } catch (ModelOfflineException e) {
            log.info("Reading stopped: {}", e.getMessage());
            offline = true;
        }
    }

    boolean isOffline() {
        return offline;
    }

    private void read(Item item) {
        try {
            readPieces(item);
        } catch (ModelOfflineException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            log.warn("An item of kind {} couldn't be read: {}", item.kind(), e.toString());
            store.saveFailure(item);
        }
    }

    private void readPieces(Item item) throws IOException {
        List<Piece> pieces = Pieces.split(pages(item));
        if (pieces.isEmpty()) {
            store.saveWithoutText(item);
            return;
        }
        List<FoundTopic> topics = new ArrayList<>();
        List<FoundExam> exams = new ArrayList<>();
        for (Piece piece : pieces) {
            if (store.isPaused(item.userId())) {
                return;
            }
            if (item.kind().hasTopics()) {
                topics.addAll(reader.topics(item.title(), piece));
            } else {
                exams.addAll(reader.exams(item.title(), piece));
            }
            offline = false;
        }
        store.save(item, merge(item, topics), dated(item, exams));
    }

    private List<DatedExam> dated(Item item, List<FoundExam> exams) {
        StudyStore.Term term = store.term(item.courseId());
        if (term.startsAt() == null || term.endsAt() == null) {
            return List.of();
        }
        LocalDate start = LocalDate.ofInstant(term.startsAt().toInstant(), clock.getZone());
        LocalDate end = LocalDate.ofInstant(term.endsAt().toInstant(), clock.getZone());
        return exams.stream().flatMap(exam -> ExamDates.check(exam.sentence(), start, end)
                .map(date -> new DatedExam(exam.name(), date, exam.sentence())).stream()).toList();
    }

    /** Links assignments again when they, or the topics of their class, have changed. */
    private void link(UUID courseId) {
        List<AssignmentLinker.Material> materials = store.materials(courseId);
        for (StudyStore.Assignment assignment : store.assignments(courseId)) {
            String version = version(assignment.work() + "\n" + materials);
            if (version.equals(assignment.linkedVersion())) {
                continue;
            }
            try {
                store.saveLinks(assignment.id(), linker.link(assignment.work(), materials), version);
            } catch (BadAnswerException e) {
                log.warn("An assignment couldn't be linked to topics: {}", e.getMessage());
            }
        }
    }

    private static String version(String text) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private List<Page> pages(Item item) throws IOException {
        if (item.kind() == Item.Kind.FILE) {
            Resource file = store.fileKey(item).flatMap(storage::open)
                    .orElseThrow(() -> new IOException("The file isn't on this computer"));
            return FileText.read(file.getFile().toPath(), item.title());
        }
        String text = store.html(item).map(HtmlText::read).orElse("");
        return text.isEmpty() ? List.of() : List.of(new Page(1, text));
    }

    /** One entry for each topic, under the name that the class already uses for it. */
    private List<FoundTopic> merge(Item item, List<FoundTopic> found) {
        Map<String, String> names = matcher.match(store.topicNames(item.courseId()),
                found.stream().map(FoundTopic::name).toList());
        Map<String, FoundTopic> topics = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (FoundTopic topic : found) {
            String name = names.get(topic.name());
            topics.merge(name, new FoundTopic(name, topic.summary(), topic.pages()), (first, second) -> {
                var pages = new TreeSet<>(first.pages());
                pages.addAll(second.pages());
                return new FoundTopic(name, first.summary(), pages);
            });
        }
        return List.copyOf(topics.values());
    }
}
