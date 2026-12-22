package com.learningplatform.user;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** The session is still open, but its account was deleted, for example from another device. */
@ResponseStatus(HttpStatus.UNAUTHORIZED)
public class AccountGoneException extends RuntimeException {}
