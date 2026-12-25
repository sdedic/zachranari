package com.firefighters.auth.rest;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Documents a missing-authentication rejection on protected HTTP operations.
 * Apply only where the response is possible; its body and media type are unspecified.
 */
@Target({ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
@ApiResponse(responseCode = "401", ref = "#/components/responses/AuthenticationRequired")
public @interface AuthenticationRequired {}
