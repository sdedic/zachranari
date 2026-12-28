package com.firefighters.core;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

/**
 * Reports a validation result or event associated with a data field.
 *
 * @param code stable message code for client translation
 * @param field field path, or empty for a message about the whole object
 * @param params optional named message parameters; null when absent
 * @param message display message; defaults to code when null
 * @param locale language tag of the display message; null when no translation is supplied
 */
public record DataFieldMessage(String code, String field,
                               @Schema(types = {"object", "null"}) Map<String, Object> params,
                               String message, @Schema(types = {"string", "null"}) String locale) {
    /** Creates a message, substituting its code when the display message is null. */
    public DataFieldMessage {
        if (message == null) message = code;
    }

    /** Creates an untranslated field message without parameters or a locale. */
    public DataFieldMessage(String code, String field) {
        this(code, field, null, null, null);
    }
}
