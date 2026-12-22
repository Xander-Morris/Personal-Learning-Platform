package com.learningplatform.course;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.learningplatform.storage.FileStorage;
import com.learningplatform.user.UserDeletedEvent;

import lombok.RequiredArgsConstructor;

/** Deletes stored files only after the database change is final, because deleting a file can't be undone. */
@Component
@RequiredArgsConstructor
class StoredFileCleaner {
    private final FileStorage storage;

    @TransactionalEventListener
    void on(StoredFilesRemovedEvent event) {
        storage.deleteAll(event.keyPrefix());
    }

    @TransactionalEventListener
    void on(UserDeletedEvent event) {
        storage.deleteAll(event.userId().toString());
    }
}
