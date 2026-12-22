package com.learningplatform.study.map;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.learningplatform.storage.FileStorage;
import com.learningplatform.study.text.FileText;
import com.learningplatform.study.text.HtmlText;
import com.learningplatform.study.text.Page;

import lombok.RequiredArgsConstructor;

/** Gets the text of anything that came from Canvas. */
@Component
@RequiredArgsConstructor
public class Material {
    private final JdbcClient jdbc;
    private final FileStorage storage;

    /** Empty when there is no text. Everything but files counts as one page. */
    public List<Page> read(Item.Kind kind, UUID itemId, String title) throws IOException {
        String column = switch (kind) {
            case FILE -> "storage_key, '') FROM course_files";
            case PAGE -> "body_html, '') FROM pages";
            case ANNOUNCEMENT -> "body_html, '') FROM announcements";
            case SYLLABUS -> "syllabus_html, '') FROM courses";
            case ASSIGNMENT -> "description_html, '') FROM assignments";
        };
        Optional<String> value = jdbc.sql("SELECT COALESCE(" + column + " WHERE id = :id").param("id", itemId)
                .query(String.class).optional().filter(text -> !text.isEmpty());
        if (kind == Item.Kind.FILE) {
            Resource file = value.flatMap(storage::open)
                    .orElseThrow(() -> new IOException("The file isn't on this computer"));
            return FileText.read(file.getFile().toPath(), title);
        }
        String text = value.map(HtmlText::read).orElse("");
        return text.isEmpty() ? List.of() : List.of(new Page(1, text));
    }
}
