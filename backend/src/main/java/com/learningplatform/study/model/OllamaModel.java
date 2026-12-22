package com.learningplatform.study.model;

import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Asks a model that Ollama runs on this computer. */
@Component
class OllamaModel implements LocalModel {
    /** Without num_ctx, Ollama uses 4,096 tokens on most graphics cards and silently drops the rest of the text. */
    private static final Map<String, Object> OPTIONS = Map.of("num_ctx", 8192, "temperature", 0, "num_predict", 2500);

    private final RestClient client;
    private final String model;
    private final JsonMapper json;
    /** Fair, so opening a topic waits for one piece at most, and not for a whole class. */
    private final ReentrantLock turn = new ReentrantLock(true);

    OllamaModel(@Value("${app.study.ollama-url}") String url, @Value("${app.study.model}") String model,
            JsonMapper json) {
        var requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        requests.setReadTimeout(Duration.ofMinutes(5));
        this.client = RestClient.builder().baseUrl(url).requestFactory(requests).build();
        this.model = model;
        this.json = json;
    }

    @Override
    public JsonNode ask(String system, String text, Map<String, Object> schema) {
        var request = Map.of("model", model, "stream", false, "think", false, "format", schema, "options", OPTIONS,
                "messages", List.of(Map.of("role", "system", "content", system),
                        Map.of("role", "user", "content", text)));
        turn.lock();
        try {
            return read(client.post().uri("/api/chat").contentType(MediaType.APPLICATION_JSON)
                    .body(json.writeValueAsString(request)).retrieve().body(byte[].class));
        } catch (HttpServerErrorException e) {
            if (canAnswer()) {
                throw new BadAnswerException("Ollama couldn't answer this question");
            }
            throw new ModelOfflineException("Ollama can't run the model " + model, e);
        } catch (HttpClientErrorException.NotFound e) {
            throw new ModelOfflineException("Ollama doesn't have the model " + model, e);
        } catch (ResourceAccessException e) {
            if (e.getCause() instanceof HttpTimeoutException && !(e.getCause() instanceof HttpConnectTimeoutException)) {
                throw new BadAnswerException("The answer took too long");
            }
            throw new ModelOfflineException("Ollama can't be reached", e);
        } catch (RestClientException e) {
            throw new BadAnswerException("Ollama reported a problem: " + e.getClass().getSimpleName());
        } finally {
            turn.unlock();
        }
    }

    /** Without enough free memory, Ollama runs but refuses everything. Then no text is to blame. */
    private boolean canAnswer() {
        var request = Map.of("model", model, "stream", false, "think", false,
                "options", Map.of("num_ctx", OPTIONS.get("num_ctx"), "num_predict", 1),
                "messages", List.of(Map.of("role", "user", "content", "Hi")));
        try {
            client.post().uri("/api/chat").contentType(MediaType.APPLICATION_JSON).body(json.writeValueAsString(request))
                    .retrieve().toBodilessEntity();
            return true;
        } catch (RestClientException e) {
            return false;
        }
    }

    private JsonNode read(byte[] response) {
        try {
            JsonNode answer = json.readTree(response);
            if (!"stop".equals(answer.path("done_reason").asString(""))) {
                throw new BadAnswerException("The answer was cut off");
            }
            JsonNode content = json.readTree(answer.at("/message/content").asString(""));
            if (!content.isObject()) {
                throw new BadAnswerException("The answer isn't in the requested form");
            }
            return content;
        } catch (JacksonException e) {
            throw new BadAnswerException("The answer isn't valid JSON");
        }
    }
}
