package com.learningplatform.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

import jakarta.servlet.http.Cookie;

/** Exercises the real HTTP API and database. Each test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class UserApiTests {

    private static final String EMAIL = "ada@example.com";
    private static final String PASSWORD = "correct horse";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void registersWithNormalizedEmailAndHashedPassword() throws Exception {
        register("  Ada@Example.com ", PASSWORD)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.firstName").value("Ada"))
                .andExpect(jsonPath("$.lastName").value("Lovelace"))
                .andExpect(content().string(not(containsString("password"))));

        assertThat(jdbc.queryForObject("SELECT password FROM users WHERE email = ?", String.class, EMAIL))
                .startsWith("$2");
    }

    @Test
    void rejectsDuplicateEmailIgnoringCase() throws Exception {
        register(EMAIL, PASSWORD);

        register("ADA@example.com", PASSWORD)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.email").isNotEmpty());
    }

    @ParameterizedTest
    @CsvSource({
            "email, not-an-email, long enough, Ada",
            "password, ada@example.com, short, Ada",
            "firstName, ada@example.com, long enough, ' '"
    })
    void rejectsInvalidRegistration(String field, String email, String password, String firstName) throws Exception {
        send(post("/api/users"), """
                {"email": "%s", "password": "%s", "firstName": "%s", "lastName": "Lovelace"}
                """.formatted(email, password, firstName))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors." + field).isNotEmpty())
                .andExpect(jsonPath("$.errors.length()").value(1));
    }

    @Test
    void limitsPasswordsTo72Bytes() throws Exception {
        register(EMAIL, "\u00e9".repeat(37))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").isNotEmpty());
        register(EMAIL, "\u00e9".repeat(36)).andExpect(status().isCreated());
    }

    @Test
    void reportsMissingFields() throws Exception {
        send(post("/api/users"), "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(4));
    }

    @Test
    void logsInIgnoringEmailCaseAndReturnsProfile() throws Exception {
        register(EMAIL, PASSWORD);

        MockHttpSession session = login(" ADA@example.com", PASSWORD);

        mvc.perform(get("/api/users/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL));
    }

    @ParameterizedTest
    @CsvSource({"ada@example.com, wrong password", "nobody@example.com, correct horse"})
    void rejectsWrongLogin(String email, String password) throws Exception {
        register(EMAIL, PASSWORD);

        attemptLogin(email, password).andExpect(status().isUnauthorized());
    }

    @Test
    void requiresSessionForProfile() throws Exception {
        mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        MockHttpSession session = registerAndLogin();

        mvc.perform(post("/api/auth/logout").session(session).with(csrf())).andExpect(status().isNoContent());

        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void requiresCsrfTokenAndHandsOneOut() throws Exception {
        String body = """
                {"email": "ada@example.com", "password": "correct horse", "firstName": "Ada", "lastName": "Lovelace"}
                """;
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        // What the browser does: read the cookie from any response and echo it in a header.
        Cookie token = mvc.perform(get("/api/users/me"))
                .andExpect(cookie().httpOnly("XSRF-TOKEN", false))
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(body)
                .cookie(token).header("X-XSRF-TOKEN", token.getValue()))
                .andExpect(status().isCreated());
    }

    @Test
    void changesName() throws Exception {
        MockHttpSession session = registerAndLogin();

        send(patch("/api/users/me").session(session), """
                {"firstName": " Augusta ", "lastName": "King"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Augusta"))
                .andExpect(jsonPath("$.lastName").value("King"));
    }

    @Test
    void changingOneNameKeepsTheOther() throws Exception {
        MockHttpSession session = registerAndLogin();

        send(patch("/api/users/me").session(session), """
                {"lastName": "King"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Ada"))
                .andExpect(jsonPath("$.lastName").value("King"));
        send(patch("/api/users/me").session(session), """
                {"firstName": " "}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.firstName").isNotEmpty());
    }

    @Test
    void changesPassword() throws Exception {
        MockHttpSession session = registerAndLogin();

        send(put("/api/users/me/password").session(session), """
                {"currentPassword": "correct horse", "newPassword": "battery staple"}
                """).andExpect(status().isNoContent());

        attemptLogin(EMAIL, PASSWORD).andExpect(status().isUnauthorized());
        login(EMAIL, "battery staple");
    }

    @Test
    void passwordChangeRequiresTheCurrentPassword() throws Exception {
        MockHttpSession session = registerAndLogin();

        send(put("/api/users/me/password").session(session), """
                {"currentPassword": "wrong password", "newPassword": "battery staple"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").isNotEmpty());

        login(EMAIL, PASSWORD);
    }

    @Test
    void deletesAccountAndEndsEverySession() throws Exception {
        MockHttpSession session = registerAndLogin();
        MockHttpSession otherDevice = login(EMAIL, PASSWORD);

        send(delete("/api/users/me").session(session), """
                {"password": "correct horse"}
                """).andExpect(status().isNoContent());

        assertThat(session.isInvalid()).isTrue();
        mvc.perform(get("/api/users/me").session(otherDevice)).andExpect(status().isUnauthorized());
        attemptLogin(EMAIL, PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void deletionRequiresThePassword() throws Exception {
        MockHttpSession session = registerAndLogin();

        send(delete("/api/users/me").session(session), """
                {"password": "wrong password"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").isNotEmpty());

        login(EMAIL, PASSWORD);
    }

    private ResultActions register(String email, String password) throws Exception {
        return send(post("/api/users"), """
                {"email": "%s", "password": "%s", "firstName": "Ada", "lastName": "Lovelace"}
                """.formatted(email, password));
    }

    private ResultActions attemptLogin(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").param("email", email).param("password", password).with(csrf()));
    }

    private MockHttpSession login(String email, String password) throws Exception {
        return (MockHttpSession) attemptLogin(email, password)
                .andExpect(status().isNoContent())
                .andReturn().getRequest().getSession(false);
    }

    private MockHttpSession registerAndLogin() throws Exception {
        register(EMAIL, PASSWORD).andExpect(status().isCreated());
        return login(EMAIL, PASSWORD);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json).with(csrf()));
    }

    /** Sends a matching cookie and header, as the browser does. Spring's own csrf() helper replaces the cookie store. */
    private static RequestPostProcessor csrf() {
        return request -> {
            request.setCookies(new Cookie("XSRF-TOKEN", "test-token"));
            request.addHeader("X-XSRF-TOKEN", "test-token");
            return request;
        };
    }
}
