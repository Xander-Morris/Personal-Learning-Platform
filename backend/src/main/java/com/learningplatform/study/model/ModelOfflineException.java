package com.learningplatform.study.model;

/** Trying again helps only after Ollama has been started. */
public class ModelOfflineException extends RuntimeException {
    public ModelOfflineException(String message, Throwable cause) {
        super(message, cause);
    }
}
