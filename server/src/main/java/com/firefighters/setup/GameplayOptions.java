package com.firefighters.setup;

import io.swagger.v3.oas.annotations.media.Schema;

/** Mutable gameplay rules used by {@link RuleOptions}; null leaves inherit. */
public class GameplayOptions {
    private Boolean specialists;
    private Boolean switching;
    private Boolean treatment;
    private Boolean vehicles;
    private Boolean transport;
    private Boolean cannon;
    private Boolean clearSector;
    private Boolean hazards;
    private Boolean hotSpots;
    private Boolean loseSavedAp;
    private Integer ap;

    /** Creates empty, inheriting options. */
    public GameplayOptions() {}

    /** Copies the nullable gameplay values. */
    public GameplayOptions(GameplayOptions source) {
        specialists = source.specialists;
        switching = source.switching;
        treatment = source.treatment;
        vehicles = source.vehicles;
        transport = source.transport;
        cannon = source.cannon;
        clearSector = source.clearSector;
        hazards = source.hazards;
        hotSpots = source.hotSpots;
        loseSavedAp = source.loseSavedAp;
        ap = source.ap;
    }

    /** Enable specialist assignments. */
    @Schema(types = {"boolean", "null"}, description = "Null inherits the applicable default.")
    public Boolean getSpecialists() { return specialists; }

    /** Sets specialists; null restores inheritance. */
    public GameplayOptions setSpecialists(Boolean value) {
        specialists = value;
        return this;
    }

    /** Allow changing specialization. */
    @Schema(types = {"boolean", "null"}, description = "Null inherits the applicable default.")
    public Boolean getSwitching() { return switching; }

    /** Sets switching; null restores inheritance. */
    public GameplayOptions setSwitching(Boolean value) {
        switching = value;
        return this;
    }

    /** Enable medic treatment and escorting treated victims. */
    @Schema(types = {"boolean", "null"}, description = "Null inherits the applicable default.")
    public Boolean getTreatment() { return treatment; }

    /** Sets treatment; null restores inheritance. */
    public GameplayOptions setTreatment(Boolean value) {
        treatment = value;
        return this;
    }

    /** Enable vehicles. */
    @Schema(types = {"boolean", "null"}, description = "Null inherits the applicable default.")
    public Boolean getVehicles() { return vehicles; }

    /** Sets vehicles; null restores inheritance. */
    public GameplayOptions setVehicles(Boolean value) {
        vehicles = value;
        return this;
    }

    /** Enable vehicle transport. */
    @Schema(types = {"boolean", "null"}, description = "Null inherits the applicable default.")
    public Boolean getTransport() { return transport; }

    /** Sets transport; null restores inheritance. */
    public GameplayOptions setTransport(Boolean value) {
        transport = value;
        return this;
    }

    /** Enable the water cannon. */
    @Schema(types = {"boolean", "null"}, description = "Null inherits the applicable default.")
    public Boolean getCannon() { return cannon; }

    /** Sets cannon; null restores inheritance. */
    public GameplayOptions setCannon(Boolean value) {
        cannon = value;
        return this;
    }

    /** Require a sector without firefighters for the cannon. */
    @Schema(types = {"boolean", "null"}, description = "Null inherits the applicable default.")
    public Boolean getClearSector() { return clearSector; }

    /** Sets clearSector; null restores inheritance. */
    public GameplayOptions setClearSector(Boolean value) {
        clearSector = value;
        return this;
    }

    /** Enable hazardous materials. */
    @Schema(types = {"boolean", "null"}, description = "Null inherits the applicable default.")
    public Boolean getHazards() { return hazards; }

    /** Sets hazards; null restores inheritance. */
    public GameplayOptions setHazards(Boolean value) {
        hazards = value;
        return this;
    }

    /** Enable hot spots. */
    @Schema(types = {"boolean", "null"}, description = "Null inherits the applicable default.")
    public Boolean getHotSpots() { return hotSpots; }

    /** Sets hotSpots; null restores inheritance. */
    public GameplayOptions setHotSpots(Boolean value) {
        hotSpots = value;
        return this;
    }

    /** Lose saved AP on injury. */
    @Schema(types = {"boolean", "null"}, description = "Null inherits the applicable default.")
    public Boolean getLoseSavedAp() { return loseSavedAp; }

    /** Sets loseSavedAp; null restores inheritance. */
    public GameplayOptions setLoseSavedAp(Boolean value) {
        loseSavedAp = value;
        return this;
    }

    /** Game-wide general AP override; null can retain specialist-specific AP. */
    @Schema(types = {"integer", "null"}, description = "Null inherits the applicable default.")
    public Integer getAp() { return ap; }

    /** Sets ap; null restores inheritance. */
    public GameplayOptions setAp(Integer value) {
        ap = value;
        return this;
    }

    /** Overlays non-null leaves in place, preserving false and zero; null source is ignored. */
    public GameplayOptions mergeFrom(GameplayOptions source) {
        if (source == null) return this;
        if (source.specialists != null) setSpecialists(source.specialists);
        if (source.switching != null) setSwitching(source.switching);
        if (source.treatment != null) setTreatment(source.treatment);
        if (source.vehicles != null) setVehicles(source.vehicles);
        if (source.transport != null) setTransport(source.transport);
        if (source.cannon != null) setCannon(source.cannon);
        if (source.clearSector != null) setClearSector(source.clearSector);
        if (source.hazards != null) setHazards(source.hazards);
        if (source.hotSpots != null) setHotSpots(source.hotSpots);
        if (source.loseSavedAp != null) setLoseSavedAp(source.loseSavedAp);
        if (source.ap != null) setAp(source.ap);
        return this;
    }
}
