package com.learningplatform.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DatabaseConfigTests {

    private final DatabaseConfig config = new DatabaseConfig();

    @Test
    void convertsHostedPostgresUrl() {
        var details = config.jdbcConnectionDetails(
                "\"postgres://ann:p%40ss%2Bword@db.example.com:5432/app?sslmode=require\"", "fallback", "fallback");

        assertThat(details.getJdbcUrl()).isEqualTo("jdbc:postgresql://db.example.com:5432/app?sslmode=require");
        assertThat(details.getUsername()).isEqualTo("ann");
        assertThat(details.getPassword()).isEqualTo("p@ss+word");
    }

    @Test
    void keepsJdbcUrlAndSeparateCredentials() {
        var details = config.jdbcConnectionDetails("jdbc:postgresql://localhost:5432/app", "ann", "secret");

        assertThat(details.getJdbcUrl()).isEqualTo("jdbc:postgresql://localhost:5432/app");
        assertThat(details.getUsername()).isEqualTo("ann");
        assertThat(details.getPassword()).isEqualTo("secret");
    }

    @Test
    void doesNotLeakThePasswordWhenTheUrlIsInvalid() {
        assertThatThrownBy(() -> config.jdbcConnectionDetails("postgres://ann:sec ret@host/app", "", ""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("sec ret")
                .hasNoCause();
    }
}
