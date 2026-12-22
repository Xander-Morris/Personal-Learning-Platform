package com.learningplatform.study.model;

import java.util.SortedSet;

/** A topic in one piece of text, and the pages it is on. */
public record FoundTopic(String name, String summary, SortedSet<Integer> pages) {}
