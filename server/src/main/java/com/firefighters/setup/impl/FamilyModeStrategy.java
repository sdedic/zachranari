package com.firefighters.setup.impl;

import com.firefighters.setup.GameMode;
import com.firefighters.setup.GameModeStrategy;

/** Family behavior boundary; board preparation and gameplay are implemented later. */
public final class FamilyModeStrategy implements GameModeStrategy {
    @Override public GameMode mode() { return GameMode.FAMILY; }
}
