package com.learningplatform.error;

import java.util.Map;
import java.util.TreeMap;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.learningplatform.storage.FileTooLargeException;

/** Adds an "errors" object to error responses, mapping each rejected field to a message. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler
    ProblemDetail handleField(FieldException exception) {
        return problem(exception.getStatus(), Map.of(exception.getField(), exception.getMessage()));
    }

    @ExceptionHandler
    ProblemDetail handleTooLarge(FileTooLargeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, exception.getMessage());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new TreeMap<>();
        exception.getFieldErrors().forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return ResponseEntity.badRequest().body(problem(HttpStatus.BAD_REQUEST, errors));
    }

    private static ProblemDetail problem(HttpStatus status, Map<String, String> errors) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, String.join(". ", errors.values()));
        problem.setProperty("errors", errors);
        return problem;
    }
}
