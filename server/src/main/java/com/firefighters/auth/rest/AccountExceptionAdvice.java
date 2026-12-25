package com.firefighters.auth.rest;

import com.firefighters.auth.ApiError;
import com.firefighters.auth.AccountException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.relational.core.conversion.DbActionExecutionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Translates account failures into {@link ApiError} responses for REST controllers.
 * Maps cooldown metadata to Retry-After and persistence write failures to HTTP 409.
 */
@RestControllerAdvice
public class AccountExceptionAdvice {
    /**
     * Maps INVALID_INPUT/INVALID_CODE to 400, NOT_FOUND to 404, CONFLICT to 409, and TOO_MANY_REQUESTS to 429.
     * @param exception account-service failure
     * @return error body and optional Retry-After header for cooldown metadata
     */
    /**
     * Maps handled data-integrity/aggregate-write failures to HTTP 409 with a generic profile/email conflict message.
     * @param exception persistence write failure
     * @return credential-free error response
     */
    @ExceptionHandler(AccountException.class)
    public ResponseEntity<ApiError> accountError(AccountException exception) {
        var response = ResponseEntity.status(AccountErrorResponses.status(exception));
        if (exception.reason() == AccountException.Reason.TOO_MANY_REQUESTS && exception.registration() != null) {
            response.header("Retry-After", Long.toString(exception.registration().resendAfterSeconds()));
        }
        return response.body(new ApiError(exception.getMessage(), exception.registration()));
    }
    @ExceptionHandler({DataIntegrityViolationException.class, DbActionExecutionException.class})
    public ResponseEntity<ApiError> emailConflict(RuntimeException exception) {
        // The unique email constraint also protects simultaneous confirmations by different accounts.
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(new ApiError("Unable to save the profile. That email may already be in use.", null));
    }
}
