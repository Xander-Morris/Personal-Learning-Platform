package com.learningplatform.study.model;

/** This one request failed. Others may still work. */
public class BadAnswerException extends RuntimeException {
    public BadAnswerException(String message) {
        super(message);
    }
}
