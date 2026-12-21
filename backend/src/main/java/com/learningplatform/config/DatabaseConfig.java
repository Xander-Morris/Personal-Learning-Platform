package com.learningplatform.config;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.util.UriUtils;

/** Lets the database URL be written the way hosting providers give it: postgres://user:password@host/db. */
@Configuration
class DatabaseConfig {

    private record ConnectionDetails(String getJdbcUrl, String getUsername, String getPassword)
            implements JdbcConnectionDetails {}

    @Bean
    JdbcConnectionDetails jdbcConnectionDetails(
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username:}") String username,
            @Value("${spring.datasource.password:}") String password) {
        // Quotes are common in .env files, but Spring keeps them as part of the value.
        String address = url.strip().replaceAll("^([\"'])(.*)\\1$", "$2");
        if (address.startsWith("jdbc:")) {
            return new ConnectionDetails(address, username, password);
        }

        URI uri = parse(address);
        String jdbcUrl = "jdbc:postgresql://" + uri.getHost()
                + (uri.getPort() == -1 ? "" : ":" + uri.getPort())
                + uri.getRawPath()
                + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
        if (uri.getRawUserInfo() == null) {
            return new ConnectionDetails(jdbcUrl, username, password);
        }
        String[] credentials = uri.getRawUserInfo().split(":", 2);
        return new ConnectionDetails(jdbcUrl, decode(credentials[0]),
                credentials.length == 2 ? decode(credentials[1]) : password);
    }

    private static URI parse(String address) {
        try {
            URI uri = new URI(address);
            if (uri.getHost() != null) {
                return uri;
            }
        } catch (URISyntaxException e) {
            // Its message contains the URL, and so the password. Fall through to a safe one.
        }
        throw new IllegalArgumentException("The database URL is not valid. Expected postgres://user:password@host/db, "
                + "with special characters in the password percent-encoded.");
    }

    private static String decode(String value) {
        return UriUtils.decode(value, StandardCharsets.UTF_8);
    }
}
