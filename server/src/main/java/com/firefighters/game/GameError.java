package com.firefighters.game;

import com.firefighters.core.DataFieldMessage;
import java.util.List;

/**
 * Safe game failure body for later REST advice, supplied by {@link GameException}.
 * @param code stable failure code
 * @param message English fallback without internal database details
 * @param issues field messages, empty for failures unrelated to input fields
 */
public record GameError(String code, String message, List<DataFieldMessage> issues) {
    /** Makes the field-message list immutable. */
    public GameError { issues = List.copyOf(issues); }
}
