package com.learningplatform.study.text;

import java.util.ArrayList;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;

/** Splits text into pieces small enough for the local model, which does better with less at a time. */
public final class Pieces {
    private static final int MAX_CHARACTERS = 12_000;
    private static final String GAP = "\n\n";

    private Pieces() {}

    /** Pages stay whole when they fit. Each one starts with a marker such as "[Page 3]". */
    public static List<Piece> split(List<Page> pages) {
        List<Piece> pieces = new ArrayList<>();
        SortedSet<Integer> numbers = new TreeSet<>();
        StringBuilder text = new StringBuilder();
        for (Page page : pages) {
            String marker = "[Page " + page.number() + "]\n";
            for (String part : cut(page.text(), MAX_CHARACTERS - marker.length())) {
                if (!text.isEmpty()
                        && text.length() + GAP.length() + marker.length() + part.length() > MAX_CHARACTERS) {
                    pieces.add(new Piece(numbers, text.toString()));
                    numbers = new TreeSet<>();
                    text.setLength(0);
                }
                text.append(text.isEmpty() ? "" : GAP).append(marker).append(part);
                numbers.add(page.number());
            }
        }
        if (!text.isEmpty()) {
            pieces.add(new Piece(numbers, text.toString()));
        }
        return pieces;
    }

    /** Cuts after the last line that fits, or in the middle of a line that is too long itself. */
    private static List<String> cut(String text, int max) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        while (text.length() - start > max) {
            int newline = text.lastIndexOf('\n', start + max - 1);
            int end = newline > start ? newline + 1 : start + max;
            parts.add(text.substring(start, end));
            start = end;
        }
        parts.add(text.substring(start));
        return parts;
    }
}
