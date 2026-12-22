package com.learningplatform.storage;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;

import org.springframework.core.io.Resource;

/** Keeps file contents outside the database. Keys look like folder paths: "user/course/file". */
public interface FileStorage {

    /** Stores the whole stream or nothing, and returns its size. An earlier copy is replaced only on success. */
    long save(String key, InputStream content, long maxBytes) throws IOException;

    Optional<Resource> open(String key);

    /** Deletes the file with this key, or everything in the folder with this name. */
    void deleteAll(String keyPrefix);
}
