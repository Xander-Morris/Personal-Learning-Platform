package com.learningplatform;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;

/** Signs in, starts syncs and sends requests to the real HTTP API and database. Each test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class ApiTest {
    protected static final String CANVAS = "https://canvas.example.edu";

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected EntityManager entityManager;

    protected record Sync(String id, String token) {}

    protected MockHttpSession signUp(String email) throws Exception {
        sendJson(post("/api/users"), """
                {"email": "%s", "password": "correct horse", "firstName": "Ada", "lastName": "Lovelace"}
                """.formatted(email)).andExpect(status().isCreated());
        return (MockHttpSession) mvc.perform(post("/api/auth/login")
                .param("email", email).param("password", "correct horse").with(csrf()))
                .andExpect(status().isNoContent())
                .andReturn().getRequest().getSession(false);
    }

    protected Sync startSync(MockHttpSession session, String... courseIds) throws Exception {
        String response = sendJson(post("/api/canvas/syncs").session(session), """
                {"canvasOrigin": "%s", "courseIds": ["%s"]}
                """.formatted(CANVAS, String.join("\", \"", List.of(courseIds))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Sync(JsonPath.read(response, "$.id"), JsonPath.read(response, "$.token"));
    }

    protected ResultActions sendJson(MockHttpServletRequestBuilder request, String json) throws Exception {
        return perform(request.contentType(MediaType.APPLICATION_JSON).content(json).with(csrf()));
    }

    /** What the extension sends: the sync's token, and no cookies. */
    protected ResultActions upload(Sync sync, MockHttpServletRequestBuilder request, String json) throws Exception {
        return perform(request.header("Authorization", "Bearer " + sync.token())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** Every request of a test shares its transaction, so start each one without cached entities, as in real use. */
    protected ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        entityManager.flush();
        entityManager.clear();
        ResultActions result = mvc.perform(request);
        entityManager.flush();
        return result;
    }

    protected static RequestPostProcessor csrf() {
        return request -> {
            request.setCookies(new Cookie("XSRF-TOKEN", "test-token"));
            request.addHeader("X-XSRF-TOKEN", "test-token");
            return request;
        };
    }
}
