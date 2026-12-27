package com.firefighters.setup.impl;

import com.firefighters.setup.GameMode;
import com.firefighters.setup.GameModeStrategy;

/** Regular behavior boundary; board preparation and gameplay are implemented later. */
public final class RegularModeStrategy implements GameModeStrategy {
    @Override public GameMode mode() { return GameMode.REGULAR; }
}
