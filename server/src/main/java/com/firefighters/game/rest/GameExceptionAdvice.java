package com.firefighters.game.rest;

import com.firefighters.core.DataFieldMessage;
import com.firefighters.game.GameError;
import com.firefighters.game.GameException;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Maps safe service and binding failures for game management and setup HTTP adapters. */
@RestControllerAdvice(basePackages = {"com.firefighters.game.rest", "com.firefighters.setup.rest"})
public class GameExceptionAdvice {
    /** Returns HTTP 400/403/404/409 according to the service category, preserving optional context. */
    @Hidden
    @ApiResponses({
        @ApiResponse(responseCode = "400", description = "Invalid game input", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GameFailureResponse.class))),
        @ApiResponse(responseCode = "403", description = "Game access denied", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GameFailureResponse.class))),
        @ApiResponse(responseCode = "404", description = "Game not found", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GameFailureResponse.class))),
        @ApiResponse(responseCode = "409", description = "Conflicting game state", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GameFailureResponse.class)))
    })
    @ExceptionHandler(GameException.class)
    public ResponseEntity<GameFailureResponse> gameError(GameException exception) {
        var status = switch (exception.reason()) {
            case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
        };
        return ResponseEntity.status(status).body(new GameFailureResponse(exception.error(), exception.data()));
    }

    /**
     * Returns HTTP 400 with a required/typeMismatch field issue for query binding failures.
     * Malformed JSON has no query field issue.
     */
    @Hidden
    @ApiResponse(responseCode = "400", description = "Malformed JSON or invalid query", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GameFailureResponse.class)))
    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
        MethodArgumentTypeMismatchException.class})
    public ResponseEntity<GameFailureResponse> invalidInput(Exception exception) {
        List<DataFieldMessage> issues;
        if (exception instanceof MissingServletRequestParameterException missing) {
            issues = List.of(new DataFieldMessage("required", missing.getParameterName()));
        } else if (exception instanceof MethodArgumentTypeMismatchException mismatch) {
            issues = List.of(new DataFieldMessage("typeMismatch", mismatch.getName()));
        } else {
            issues = List.of();
        }
        return ResponseEntity.badRequest().body(new GameFailureResponse(
            new GameError("game.invalidInput", "Malformed JSON or invalid query parameter.", issues), null));
    }
}
