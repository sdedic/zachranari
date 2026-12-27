package com.firefighters.setup;

/**
 * Computed setup counts returned by {@link RuleOptionsResolver}, separate from saved configuration.
 * These counts are not a persisted or REST occupancy representation.
 * @param currentAi AI present under the selected setup policy, distinct from configured aiCount
 * @param occupied humans plus current AI
 * @param empty physically empty slots
 * @param available additional permitted humans, including replaceable AI slots
 */
public record PlayerCapacity(int currentAi, int occupied, int empty, int available) {}
