package com.learningplatform.canvas;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.learningplatform.user.AccountGoneException;

import lombok.RequiredArgsConstructor;

/** Remembers who doesn't want to be asked to connect Canvas. */
@Repository
@RequiredArgsConstructor
class CanvasCard {
    private final JdbcClient jdbc;

    boolean isHidden(UUID userId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM study_settings WHERE user_id = :user AND canvas_card_hidden)")
                .param("user", userId).query(Boolean.class).single();
    }

    void setHidden(UUID userId, boolean hidden) {
        int saved = jdbc.sql("""
                INSERT INTO study_settings (user_id, canvas_card_hidden) SELECT id, :hidden FROM users WHERE id = :user
                ON CONFLICT (user_id) DO UPDATE SET canvas_card_hidden = excluded.canvas_card_hidden
                """).param("user", userId).param("hidden", hidden).update();
        if (saved == 0) {
            throw new AccountGoneException();
        }
    }
}
