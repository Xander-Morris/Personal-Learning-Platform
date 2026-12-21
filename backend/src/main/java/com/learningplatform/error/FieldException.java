package com.learningplatform.error;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/** A request was refused because of one field, which the form can point to. */
@Getter
public class FieldException extends RuntimeException {
    private final HttpStatus status;
    private final String field;

    public FieldException(HttpStatus status, String field, String message) {
        super(message);
        this.status = status;
        this.field = field;
    }
}
