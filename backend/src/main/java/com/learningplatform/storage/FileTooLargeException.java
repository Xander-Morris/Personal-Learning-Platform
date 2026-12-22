package com.learningplatform.storage;

import java.io.IOException;

public class FileTooLargeException extends IOException {
    public FileTooLargeException(long maxBytes) {
        super("The file is larger than " + maxBytes + " bytes");
    }
}
