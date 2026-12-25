package com.firefighters.auth;

/**
 * Simple message-only error structure; {@link ApiError} is used by the shared account exception advice.
 *
 * @param message failure description without credentials
 */
public record Error(String message) {}
