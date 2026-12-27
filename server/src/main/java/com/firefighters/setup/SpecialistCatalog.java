package com.firefighters.setup;

import java.util.List;

/** Provides configuration-backed, read-only specialist metadata for setup and gameplay. */
public interface SpecialistCatalog {
    /**
     * Returns the metadata for an exact, case-sensitive specialist ID.
     * @throws IllegalArgumentException if the ID is null, blank, or unknown
     */
    Specialist get(String id);

    /** Returns all configured specialists as an unmodifiable list sorted by ID. */
    List<Specialist> all();
}
