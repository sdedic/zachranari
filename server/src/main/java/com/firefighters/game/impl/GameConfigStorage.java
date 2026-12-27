package com.firefighters.game.impl;

import com.firefighters.setup.GameConfig;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/** Encodes versioned UTF-8 game configuration independently of the HTTP concurrency version. */
@Service
public class GameConfigStorage {
    private final JsonMapper json;

    /** Uses the application's configured JSON mapper for typed options and enums. */
    public GameConfigStorage(JsonMapper json) { this.json = json; }

    /** Encodes schema 1 with core and nullable overrides, excluding HTTP version and projections. */
    public byte[] write(GameConfig config) {
        var configuration = json.createObjectNode();
        configuration.set("core", json.valueToTree(config.core()));
        configuration.set("options", json.valueToTree(config.options()));
        var document = json.createObjectNode().put("schema", 1);
        document.set("configuration", configuration);
        return json.writeValueAsBytes(document);
    }

    /**
     * Decodes the stored configuration with no HTTP concurrency version.
     * @throws IllegalArgumentException if the encoding version or required structure is unsupported
     */
    public GameConfig read(byte[] bytes) {
        var document = json.readTree(bytes);
        if (!document.path("schema").isIntegralNumber() || document.path("schema").asInt() != 1
                || !document.path("configuration").path("core").isObject()
                || !document.path("configuration").path("options").isObject()) {
            throw new IllegalArgumentException("Unsupported or incomplete game configuration document");
        }
        return json.treeToValue(document.path("configuration"), GameConfig.class);
    }
}
