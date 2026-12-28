package com.firefighters.setup;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;

/** Mutable preparation rules used by {@link RuleOptions}; null leaves inherit. */
public class SetupOptions {
    private List<String> roles;
    private Integer hazardCount;
    private Integer explosions;
    private Integer hotspotCount;
    private Integer reserveHotSpots;

    /** Creates empty, inheriting options. */
    public SetupOptions() {}

    /** Copies options, including mutable collections. */
    public SetupOptions(SetupOptions source) {
        roles = source.roles == null ? null : new ArrayList<>(source.roles);
        hazardCount = source.hazardCount;
        explosions = source.explosions;
        hotspotCount = source.hotspotCount;
        reserveHotSpots = source.reserveHotSpots;
    }

    /** Available specialist IDs; null inherits, an empty list selects none. */
    @Schema(types = {"array", "null"}, description = "Null inherits the applicable default.")
    public List<String> getRoles() { return roles; }

    /** Sets roles; null restores inheritance. */
    public SetupOptions setRoles(List<String> value) {
        roles = value == null ? null : new ArrayList<>(value);
        return this;
    }

    /** Initial hazardous-material count. */
    @Schema(types = {"integer", "null"}, description = "Null inherits the applicable default.")
    public Integer getHazardCount() { return hazardCount; }

    /** Sets hazardCount; null restores inheritance. */
    public SetupOptions setHazardCount(Integer value) {
        hazardCount = value;
        return this;
    }

    /** Initial explosion count. */
    @Schema(types = {"integer", "null"}, description = "Null inherits the applicable default.")
    public Integer getExplosions() { return explosions; }

    /** Sets explosions; null restores inheritance. */
    public SetupOptions setExplosions(Integer value) {
        explosions = value;
        return this;
    }

    /** Initial hot spots in addition to explosion markers; null derives difficulty plus firefighter contributions. */
    @Schema(types = {"integer", "null"}, description = "Null inherits the applicable default.")
    public Integer getHotspotCount() { return hotspotCount; }

    /** Sets hotspotCount; null restores the calculated default, and zero explicitly adds no markers. */
    public SetupOptions setHotspotCount(Integer value) {
        hotspotCount = value;
        return this;
    }

    /** Hot spots reserved for later placement. */
    @Schema(types = {"integer", "null"}, description = "Null inherits the applicable default.")
    public Integer getReserveHotSpots() { return reserveHotSpots; }

    /** Sets reserveHotSpots; null restores inheritance. */
    public SetupOptions setReserveHotSpots(Integer value) {
        reserveHotSpots = value;
        return this;
    }

    /** Overlays non-null leaves in place, preserving false, zero, and empty lists; null source is ignored. */
    public SetupOptions mergeFrom(SetupOptions source) {
        if (source == null) return this;
        if (source.roles != null) setRoles(source.roles);
        if (source.hazardCount != null) setHazardCount(source.hazardCount);
        if (source.explosions != null) setExplosions(source.explosions);
        if (source.hotspotCount != null) setHotspotCount(source.hotspotCount);
        if (source.reserveHotSpots != null) setReserveHotSpots(source.reserveHotSpots);
        return this;
    }
}
