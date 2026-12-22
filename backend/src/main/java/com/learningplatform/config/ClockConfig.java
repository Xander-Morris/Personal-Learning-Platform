package com.learningplatform.config;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class ClockConfig {

    /** Setting app.clock.fixed to an instant makes the site act as if it were that moment, to try out an old class. */
    @Bean
    Clock clock(@Value("${app.clock.fixed:}") String fixed) {
        return fixed.isBlank() ? Clock.systemDefaultZone() : Clock.fixed(Instant.parse(fixed), ZoneId.systemDefault());
    }
}
