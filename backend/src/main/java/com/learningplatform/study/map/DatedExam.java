package com.learningplatform.study.map;

import java.time.LocalDate;

/** An exam found in text, with a day that has been checked. */
record DatedExam(String name, LocalDate date, String sentence) {}
