package com.firefighters.setup;

/**
 * Setup bounds used by {@link RuleOptionsResolver#validate(GameConfig)}.
 * @param maxPlayers configured maximum total human/AI capacity
 * @param minFirefighters minimum firefighter count
 * @param maxFirefighters maximum firefighter count
 */
public record SetupLimits(int maxPlayers, int minFirefighters, int maxFirefighters) {}
