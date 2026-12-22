package com.learningplatform.study.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.json.JsonMapper;

class OllamaModelTests {
    private static final Map<String, Object> SCHEMA = Schema.object(Map.of("names", Schema.list(Schema.TEXT)));

    private final JsonMapper json = new JsonMapper();
    private final AtomicReference<String> received = new AtomicReference<>();
    private HttpServer server;
    private int status = 200;
    private int failures;
    private String response;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/api/chat", exchange -> {
            received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(failures-- > 0 ? 500 : status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void sendsTheSettingsFromTheTrialAndReadsTheAnswer() {
        response = answer("{\\\"names\\\": [\\\"Déterminant\\\"]}", "stop");

        assertThat(model().ask("Rules", "Text", SCHEMA).at("/names/0").asString()).isEqualTo("Déterminant");

        assertThat(json.readTree(received.get())).isEqualTo(json.readTree("""
                {"model": "test-model", "stream": false, "think": false,
                 "messages": [{"role": "system", "content": "Rules"}, {"role": "user", "content": "Text"}],
                 "format": {"type": "object", "required": ["names"],
                            "properties": {"names": {"type": "array", "items": {"type": "string"}}}},
                 "options": {"num_ctx": 8192, "temperature": 0, "num_predict": 2500}}
                """));
    }

    @Test
    void refusesAnswersThatAreCutOffOrBroken() {
        response = answer("{\\\"names\\\": []}", "length");
        assertThatThrownBy(() -> model().ask("", "", SCHEMA)).isInstanceOf(BadAnswerException.class);

        response = answer("{\\\"names\\\": [", "stop");
        assertThatThrownBy(() -> model().ask("", "", SCHEMA)).isInstanceOf(BadAnswerException.class);

        response = answer("[1]", "stop");
        assertThatThrownBy(() -> model().ask("", "", SCHEMA)).isInstanceOf(BadAnswerException.class);
    }

    @Test
    void saysWhenOllamaIsOffOrLacksTheModel() {
        response = "{\"error\": \"model not found\"}";
        status = 404;
        assertThatThrownBy(() -> model().ask("", "", SCHEMA)).isInstanceOf(ModelOfflineException.class);

        OllamaModel model = model();
        server.stop(0);
        assertThatThrownBy(() -> model.ask("", "", SCHEMA)).isInstanceOf(ModelOfflineException.class);
    }

    @Test
    void tellsAModelThatCannotRunFromOneQuestionThatFails() {
        response = answer("{\\\"names\\\": []}", "stop");
        failures = 1;
        assertThatThrownBy(() -> model().ask("", "", SCHEMA)).isInstanceOf(BadAnswerException.class);

        failures = 9;
        assertThatThrownBy(() -> model().ask("", "", SCHEMA)).isInstanceOf(ModelOfflineException.class);
    }

    private OllamaModel model() {
        return new OllamaModel("http://localhost:" + server.getAddress().getPort(), "test-model", json);
    }

    private static String answer(String content, String reason) {
        return """
                {"message": {"role": "assistant", "content": "%s"}, "done": true, "done_reason": "%s"}
                """.formatted(content, reason);
    }
}
