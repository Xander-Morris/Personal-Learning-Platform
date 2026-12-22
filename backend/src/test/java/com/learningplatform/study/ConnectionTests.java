package com.learningplatform.study;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.transaction.TestTransaction;

import com.zaxxer.hikari.HikariDataSource;

/** Other tests share one connection in one transaction, which hides connections that are never given back. */
class ConnectionTests extends StudyTest {
    @Autowired
    private HikariDataSource connections;

    @Test
    void givesEveryConnectionBack() throws Exception {
        UUID course = course(adaId, "MAT");
        UUID homework = assignment(course, "Homework", null, at(2));
        module(course, "Week 1", 1, page(course, "Limits", "<p>x</p>"), homework);
        jdbc.update("INSERT INTO tips (id, user_id, text, created_at) VALUES (gen_random_uuid(), ?, 'Limits', now())", adaId);
        // An address of its own, so nothing left behind by a crash gets in the way of other tests.
        jdbc.update("DELETE FROM users WHERE email = 'connections@example.com'");
        jdbc.update("UPDATE users SET email = 'connections@example.com' WHERE id = ?", adaId);
        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            model.answer(question -> question.text().startsWith("Topics:") ? "{\"numbers\": [0]}" : topics("Limits"));
            worker.work();
            worker.work();
            UUID topic = jdbc.queryForObject("SELECT id FROM topics WHERE course_id = ?", UUID.class, course);
            for (String address : new String[] {"/api/today", "/api/tips", "/api/reading", "/api/topics/" + topic}) {
                mvc.perform(get(address).session(ada)).andExpect(status().isOk());
            }

            assertThat(connections.getHikariPoolMXBean().getActiveConnections()).isZero();
        } finally {
            jdbc.update("DELETE FROM users WHERE id = ?", adaId);
        }
    }
}
