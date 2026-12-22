package com.learningplatform.study.model;

/** An exam that a text mentions. The sentence is really in the text, but may not give a date. */
public record FoundExam(String name, String sentence) {}
