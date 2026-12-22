package com.learningplatform.study.text;

import java.util.SortedSet;

/** As much text as the model reads at once, and the pages it comes from. */
public record Piece(SortedSet<Integer> pages, String text) {}
