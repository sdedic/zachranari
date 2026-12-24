package com.firefighters.api;

import com.firefighters.auth.AccountException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.relational.core.conversion.DbActionExecutionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class AccountExceptionAdvice {
    @ExceptionHandler(AccountException.class)
    public ResponseEntity<SignupController.ApiError> accountError(AccountException exception) {
        var response = ResponseEntity.status(AccountErrorResponses.status(exception));
        if (exception.reason() == AccountException.Reason.TOO_MANY_REQUESTS && exception.registration() != null) {
            response.header("Retry-After", Long.toString(exception.registration().resendAfterSeconds()));
        }
        return response.body(new SignupController.ApiError(exception.getMessage(), exception.registration()));
    }
    @ExceptionHandler({DataIntegrityViolationException.class, DbActionExecutionException.class})
    public ResponseEntity<SignupController.ApiError> emailConflict(RuntimeException exception) {
        // The unique email constraint also protects simultaneous confirmations by different accounts.
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(new SignupController.ApiError("Unable to save the profile. That email may already be in use.", null));
    }

}
