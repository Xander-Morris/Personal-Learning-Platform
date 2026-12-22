package com.learningplatform.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalFileStorageTests {

    @TempDir
    private Path folder;

    private FileStorage storage;

    @BeforeEach
    void setUp() {
        storage = new LocalFileStorage(folder);
    }

    @Test
    void savesAndOpens() throws IOException {
        assertThat(storage.save("ann/math/1", text("slides"), 100)).isEqualTo(6);

        assertThat(read("ann/math/1")).isEqualTo("slides");
        assertThat(storage.open("ann/math/2")).isEmpty();
    }

    @Test
    void failedStreamKeepsPreviousCopy() throws IOException {
        storage.save("ann/math/1", text("first"), 100);
        InputStream broken = new SequenceInputStream(text("sec"), new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("connection lost");
            }
        });

        assertThatThrownBy(() -> storage.save("ann/math/1", broken, 100)).hasMessage("connection lost");

        assertThat(read("ann/math/1")).isEqualTo("first");
        assertThat(filesInFolder()).isEqualTo(1);
    }

    @Test
    void refusesMoreThanTheLimitAndLeavesNothingBehind() throws IOException {
        storage.save("ann/math/1", text("12345"), 5);

        assertThatThrownBy(() -> storage.save("ann/math/2", text("123456"), 5))
                .isInstanceOf(FileTooLargeException.class);

        assertThat(storage.open("ann/math/2")).isEmpty();
        assertThat(filesInFolder()).isEqualTo(1);
    }

    @Test
    void deletesOnlyThePrefix() throws IOException {
        storage.save("ann/math/1", text("a"), 100);
        storage.save("ann/math2/1", text("b"), 100);

        storage.deleteAll("ann/math");
        storage.deleteAll("nobody");

        assertThat(storage.open("ann/math/1")).isEmpty();
        assertThat(read("ann/math2/1")).isEqualTo("b");
    }

    @Test
    void refusesKeysOutsideTheFolder() {
        assertThatThrownBy(() -> storage.save("../x", text("a"), 100)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.open("../x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.deleteAll("")).isInstanceOf(IllegalArgumentException.class);
    }

    private String read(String key) throws IOException {
        return storage.open(key).orElseThrow().getContentAsString(StandardCharsets.UTF_8);
    }

    private long filesInFolder() throws IOException {
        try (var paths = Files.walk(folder)) {
            return paths.filter(Files::isRegularFile).count();
        }
    }

    private static InputStream text(String value) {
        return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
    }
}
