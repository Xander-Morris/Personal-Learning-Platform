package com.learningplatform.study.map;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.learningplatform.study.Versions;
import com.learningplatform.study.model.BadAnswerException;
import com.learningplatform.study.model.FoundExam;
import com.learningplatform.study.model.FoundTopic;
import com.learningplatform.study.model.ModelOfflineException;
import com.learningplatform.study.model.PieceReader;
import com.learningplatform.study.model.TopicMatcher;
import com.learningplatform.study.text.Piece;
import com.learningplatform.study.text.Pieces;
import com.learningplatform.study.topic.TipMatcher;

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
    private final TipMatcher tips;
    private final Material material;
    private volatile boolean offline;

    /** Reads until nothing is left, reading is paused, or Ollama can't be reached. */
    public void work() {
        store.forgetMissingItems();
        try {
            store.finishedCourses().forEach(this::link);
            tips.matchNew();
            for (Optional<Item> item = store.nextItem(); item.isPresent(); item = store.nextItem()) {
                read(item.get());
                if (store.finishedCourses().contains(item.get().courseId())) {
                    link(item.get().courseId());
                    tips.tryAgain(item.get().userId());
                }
                tips.matchNew();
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
        } catch (PausedException e) {
            // Nothing is saved, so it is still the next item.
        } catch (IOException | RuntimeException | LinkageError | VirtualMachineError e) {
            // A strange file can also run out of memory, or need a part of the Office library that isn't there.
            log.warn("An item of kind {} couldn't be read: {}", item.kind(), e.toString());
            store.saveFailure(item);
        }
    }

    private void readPieces(Item item) throws IOException {
        List<Piece> pieces = Pieces.split(material.read(item.kind(), item.itemId(), item.title()));
        if (pieces.isEmpty()) {
            store.saveWithoutText(item);
            return;
        }
        List<FoundTopic> topics = new ArrayList<>();
        List<FoundExam> exams = new ArrayList<>();
        for (Piece piece : pieces) {
            stopWhenPaused(item.userId());
            if (item.kind().hasTopics()) {
                topics.addAll(reader.topics(item.title(), piece));
            } else {
                exams.addAll(reader.exams(item.title(), piece));
            }
            offline = false;
        }
        store.save(item, merge(item, topics), exams);
    }

    /** Links assignments again when they, or the topics of their class, have changed. */
    private void link(UUID courseId) {
        List<AssignmentLinker.Teaching> materials = store.materials(courseId);
        for (StudyStore.Assignment assignment : store.assignments(courseId)) {
            String version = Versions.of(assignment.work() + "\n" + materials);
            if (version.equals(assignment.linkedVersion())) {
                continue;
            }
            if (store.isClassPaused(courseId)) {
                return;
            }
            try {
                store.saveLinks(assignment.id(), linker.link(assignment.work(), materials), version);
            } catch (BadAnswerException e) {
                log.warn("An assignment couldn't be linked to topics: {}", e.getMessage());
            }
        }
    }

    private void stopWhenPaused(UUID userId) {
        if (store.isPaused(userId)) {
            throw new PausedException();
        }
    }

    /** One entry for each topic, under the name that the class already uses for it. */
    private List<FoundTopic> merge(Item item, List<FoundTopic> found) {
        Map<String, String> names = matcher.match(store.topicNames(item.courseId()),
                found.stream().map(FoundTopic::name).toList(), () -> stopWhenPaused(item.userId()));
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
