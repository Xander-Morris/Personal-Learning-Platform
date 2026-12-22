package com.learningplatform.study.model;

import java.util.Map;

import tools.jackson.databind.JsonNode;

/** The AI model on this computer. Nothing is sent to an online service. */
public interface LocalModel {
    /** The longest list of topic names for one question. More would push the rest of it out of the model's window. */
    int MAX_NAMES = 300;

    /**
     * Waits for its turn, because only one request runs at a time. The answer follows the JSON schema, but what it
     * says can still be wrong.
     *
     * @throws ModelOfflineException if Ollama isn't running or doesn't have the model
     * @throws BadAnswerException if the answer was cut off or isn't valid
     */
    JsonNode ask(String system, String text, Map<String, Object> schema);
}
