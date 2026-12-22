package com.learningplatform.study.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;

/** Decides which new topic names mean a topic that the class already has. */
@Component
@RequiredArgsConstructor
public class TopicMatcher {
    private static final int AT_ONCE = 20;
    /** A fixed order, because the model answers differently when the same names come in another one. */
    private static final Comparator<String> ORDER =
            String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());

    private static final String SAME = """
            Two lists of topics from one university class are given. For each new name, say whether it means the same concept as an existing topic.
            - sameAs: the number of the existing topic, or -1 if there is none.
            Only count it as the same when it is another name for the same thing, such as "SVD" and "Singular Value Decomposition". A part, an example or a use of a topic is not the same.""";
    private static final Map<String, Object> FORM = Schema.object(Map.of("matches", Schema.list(Schema.object(
            Map.of("new", Schema.NUMBER, "sameAs", Schema.NUMBER)))));

    private final LocalModel model;

    /**
     * For each found name, the name to use: that of an existing topic, or one of the found names. What runs before each
     * question can stop it with an exception.
     */
    public Map<String, String> match(Collection<String> existing, Collection<String> found, Runnable beforeEach) {
        List<String> known = existing.stream().distinct().sorted(ORDER).toList();
        Map<String, String> byForm = new HashMap<>();
        known.forEach(name -> byForm.putIfAbsent(form(name), name));

        List<String> names = found.stream().distinct().sorted(ORDER).toList();
        List<String> unknown = new ArrayList<>();
        for (String name : names) {
            if (byForm.putIfAbsent(form(name), name) == null) {
                unknown.add(name);
            }
        }
        for (List<String> part : parts(known, LocalModel.MAX_NAMES)) {
            for (List<String> batch : parts(unknown, AT_ONCE)) {
                beforeEach.run();
                Map<String, String> same = ask(part, batch);
                same.forEach((name, topic) -> byForm.put(form(name), topic));
                unknown.removeAll(same.keySet());
            }
        }
        return names.stream().collect(Collectors.toMap(name -> name, name -> byForm.get(form(name))));
    }

    private Map<String, String> ask(List<String> known, List<String> names) {
        String text = "Existing topics:\n" + numbered(known) + "\n\nNew names:\n" + numbered(names);
        Map<String, String> same = new HashMap<>();
        for (JsonNode match : model.ask(SAME, text, FORM).path("matches")) {
            int name = match.path("new").asInt(-1);
            int topic = match.path("sameAs").asInt(-1);
            if (name >= 0 && name < names.size() && topic >= 0 && topic < known.size()) {
                same.putIfAbsent(names.get(name), known.get(topic));
            }
        }
        return same;
    }

    /** Copies, so the list itself may change. */
    private static List<List<String>> parts(List<String> names, int size) {
        return IntStream.iterate(0, start -> start < names.size(), start -> start + size)
                .mapToObj(start -> List.copyOf(names.subList(start, Math.min(start + size, names.size())))).toList();
    }

    private static String numbered(List<String> names) {
        return IntStream.range(0, names.size()).mapToObj(number -> number + ". " + names.get(number))
                .collect(Collectors.joining("\n"));
    }

    /** Equal for names that differ only in capitals, punctuation, a plural "s" or the order around "and". */
    private static String form(String name) {
        return Arrays.stream(name.toLowerCase(Locale.ROOT).split("&|\\band\\b")).map(TopicMatcher::words).sorted()
                .collect(Collectors.joining(" and "));
    }

    private static String words(String part) {
        return Arrays.stream(part.strip().split("[^\\p{L}\\p{N}]+"))
                .map(word -> word.endsWith("sses") ? word.substring(0, word.length() - 2)
                        : word.matches(".{2,}[^su]s") && !word.endsWith("is") ? word.substring(0, word.length() - 1)
                        : word)
                .collect(Collectors.joining(" "));
    }
}
