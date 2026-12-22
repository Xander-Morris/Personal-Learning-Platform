package com.learningplatform.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

/** Stores files in a folder on this computer. */
@Component
class LocalFileStorage implements FileStorage {
    private final Path folder;

    LocalFileStorage(@Value("${app.storage.folder}") Path folder) {
        this.folder = folder.toAbsolutePath().normalize();
    }

    @Override
    public long save(String key, InputStream content, long maxBytes) throws IOException {
        Path target = resolve(key);
        Files.createDirectories(target.getParent());
        // Written beside the target first, so a failed upload never damages the earlier copy.
        Path partial = Files.createTempFile(target.getParent(), "upload-", ".part");
        try {
            long size = copy(content, partial, maxBytes);
            Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
            return size;
        } finally {
            Files.deleteIfExists(partial);
        }
    }

    private static long copy(InputStream content, Path target, long maxBytes) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        long size = 0;
        try (OutputStream out = Files.newOutputStream(target)) {
            for (int read; (read = content.read(buffer)) != -1;) {
                size += read;
                if (size > maxBytes) {
                    throw new FileTooLargeException(maxBytes);
                }
                out.write(buffer, 0, read);
            }
        }
        return size;
    }

    @Override
    public Optional<Resource> open(String key) {
        Path file = resolve(key);
        return Files.isRegularFile(file) ? Optional.of(new FileSystemResource(file)) : Optional.empty();
    }

    @Override
    public void deleteAll(String keyPrefix) {
        try {
            FileSystemUtils.deleteRecursively(resolve(keyPrefix));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path resolve(String key) {
        Path file = folder.resolve(key).normalize();
        if (file.equals(folder) || !file.startsWith(folder)) {
            throw new IllegalArgumentException("Not a valid storage key: " + key);
        }
        return file;
    }
}
