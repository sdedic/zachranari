package com.firefighters.auth.impl;

import com.firefighters.auth.AccountException;
import org.springframework.http.HttpStatus;

final class AccountErrorResponses {
    private AccountErrorResponses() {}

    static HttpStatus status(AccountException exception) {
        return switch (exception.reason()) {
            case INVALID_INPUT, INVALID_CODE -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case TOO_MANY_REQUESTS -> HttpStatus.TOO_MANY_REQUESTS;
        };
    }
}
