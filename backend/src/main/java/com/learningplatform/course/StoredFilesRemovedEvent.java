package com.learningplatform.course;

/** Database rows were deleted, so the files stored under this key are no longer needed. */
record StoredFilesRemovedEvent(String keyPrefix) {}
