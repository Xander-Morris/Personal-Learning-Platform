package com.learningplatform.study.map;

import java.util.concurrent.Semaphore;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.learningplatform.canvas.ClassSwitchedOnEvent;
import com.learningplatform.canvas.SyncFinishedEvent;
import com.learningplatform.study.ReadingWakeEvent;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;

/** Runs the reading in the background when the site starts, after each sync, when reading is continued, and for a new tip. */
@Component
@Profile("!test")
@RequiredArgsConstructor
class ReadingThread {
    private static final Logger log = LoggerFactory.getLogger(ReadingThread.class);

    private final ReadingWorker worker;
    private final Semaphore wakes = new Semaphore(0);
    private final Thread thread = Thread.ofPlatform().name("reading").daemon().unstarted(this::run);

    @EventListener(ApplicationReadyEvent.class)
    void start() {
        thread.start();
        wakes.release();
    }

    /** After the commit, or the thread might look before the new material is there. */
    @TransactionalEventListener(classes = {SyncFinishedEvent.class, ClassSwitchedOnEvent.class,
            ReadingWakeEvent.class}, fallbackExecution = true)
    void wake() {
        wakes.release();
    }

    @PreDestroy
    void stop() {
        thread.interrupt();
    }

    private void run() {
        try {
            while (true) {
                wakes.acquire();
                wakes.drainPermits();
                try {
                    worker.work();
                } catch (RuntimeException e) {
                    log.error("Reading stopped until the next sync", e);
                }
            }
        } catch (InterruptedException e) {
            // The site is stopping.
        }
    }
}
