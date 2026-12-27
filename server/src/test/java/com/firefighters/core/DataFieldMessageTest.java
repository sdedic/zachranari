package com.firefighters.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class DataFieldMessageTest {
    @Test
    void defaultsNullMessageToCode() {
        var message = new DataFieldMessage("required", "name", null, null, null);

        assertThat(message.message()).isEqualTo("required");
        assertThat(message).isEqualTo(new DataFieldMessage("required", "name"));
        assertThat(message.params()).isNull();
        assertThat(message.locale()).isNull();
    }

    @Test
    void preservesTranslatedMessageAndParameters() {
        Map<String, Object> params = Map.of("min", 1, "max", 6);
        var message = new DataFieldMessage("outOfRange", "core.players", params,
            "Choose between 1 and 6 players.", "en");

        assertThat(message.code()).isEqualTo("outOfRange");
        assertThat(message.field()).isEqualTo("core.players");
        assertThat(message.params()).isEqualTo(params);
        assertThat(message.message()).isEqualTo("Choose between 1 and 6 players.");
        assertThat(message.locale()).isEqualTo("en");
    }

    @Test
    void preservesExplicitEmptyMessage() {
        assertThat(new DataFieldMessage("required", "name", null, "", "en").message()).isEmpty();
    }
}
