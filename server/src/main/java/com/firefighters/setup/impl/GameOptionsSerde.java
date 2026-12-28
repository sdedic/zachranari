package com.firefighters.setup.impl;

import com.firefighters.setup.RuleOptions;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/** Stores overrides without duplicating SQL base settings; also reads existing schema-1 configurations. */
@Service
public class GameOptionsSerde {
    private final JsonMapper json;

    /** Uses the application's configured mapper for typed options and enums. */
    public GameOptionsSerde(JsonMapper json) { this.json = json; }

    /** Encodes schema 2 with nullable overrides only; SQL owns settings and row version. */
    public byte[] write(RuleOptions options) {
        var document = json.createObjectNode().put("schema", 2);
        document.set("options", json.valueToTree(options));
        return json.writeValueAsBytes(document);
    }

    /**
     * Decodes current overrides or schema-1 options; legacy core values already have SQL projections.
     * @throws IllegalArgumentException if the encoding version or required structure is unsupported
     */
    public RuleOptions read(byte[] bytes) {
        var document = json.readTree(bytes);
        int schema = document.path("schema").isInt() ? document.path("schema").asInt() : -1;
        var options = document.path("options");
        if (schema == 1 && document.path("configuration").path("core").isObject()) {
            options = document.path("configuration").path("options");
        } else if (schema != 2) {
            throw new IllegalArgumentException("Unsupported or incomplete game options document");
        }
        if (!options.isObject()) throw new IllegalArgumentException("Game options are missing");
        return json.treeToValue(options, RuleOptions.class);
    }
}
