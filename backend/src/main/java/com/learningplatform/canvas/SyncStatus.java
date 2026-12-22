package com.learningplatform.canvas;

public enum SyncStatus {
    RUNNING,
    DONE,
    /** Canvas stopped answering because the browser was logged out. */
    LOGGED_OUT,
    FAILED,
    /** The account started another sync. */
    REPLACED,
    /** Never stored: a running sync is shown this way once its token has run out. */
    EXPIRED
}
