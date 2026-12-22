package com.learningplatform.study.map;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import com.learningplatform.storage.FileStorage;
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
    private final FileStorage storage;
    private volatile boolean offline;

    /** Reads until nothing is left, reading is paused, or Ollama can't be reached. */
    public void work() {
        store.forgetMissingItems();
        for (Optional<Item> item = store.nextItem(); item.isPresent(); item = store.nextItem()) {
            try {
                read(item.get());
            } catch (ModelOfflineException e) {
                log.info("Reading stopped: {}", e.getMessage());
                offline = true;
                return;
            } catch (IOException | RuntimeException e) {
                log.warn("An item of kind {} couldn't be read: {}", item.get().kind(), e.toString());
                store.saveFailure(item.get());
            }
        }
        offline = false;
    }

    boolean isOffline() {
        return offline;
    }

    private void read(Item item) throws IOException {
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
        store.save(item, merge(item, topics), exams);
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
