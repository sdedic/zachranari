package com.firefighters.setup.impl;

import com.firefighters.setup.DifficultyDefaults;
import com.firefighters.setup.GameConfig;
import com.firefighters.setup.GameSettings;
import com.firefighters.setup.ModeDefaults;
import com.firefighters.setup.RuleOptions;
import com.firefighters.setup.RuleOptionsResolver;
import com.firefighters.setup.SetupDefaults;
import com.firefighters.setup.SetupOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Resolves effective rules from configured defaults and explicit setup overrides. */
@Service
public class SetupOptionResolver implements RuleOptionsResolver {
    private final SetupDefaults defaults;
    private final int defaultAp;

    /** Uses configured setup defaults and the AP fallback for non-specialists. */
    public SetupOptionResolver(SetupDefaults defaults, @Value("${firefighter.gameplay.default-ap}") int defaultAp) {
        this.defaults = defaults;
        this.defaultAp = defaultAp;
    }

    @Override public RuleOptions resolve(GameConfig config) {
        if (config == null) throw new IllegalArgumentException("Game configuration is required");
        var settings = config.core();
        var mode = defaults.mode(settings.mode());
        var difficulty = defaults.difficulty(settings.difficulty());
        var effective = mode.options().mergeFrom(difficulty.options()).mergeFrom(config.options());
        if (effective.getSetup().getHotspotCount() == null) {
            effective.getSetup().setHotspotCount(hotspotContribution(mode, difficulty, settings.firefighters()));
        }
        var gameplay = effective.getGameplay();
        if (gameplay.getAp() == null && Boolean.FALSE.equals(gameplay.getSpecialists())) {
            gameplay.setAp(defaultAp);
        }
        return effective;
    }

    /**
     * Returns an explicit hotspotCount, or the mode/difficulty/firefighter default.
     * Explosion markers and reserve markers are separate from this count. Disabling hot spots
     * suppresses preparation effects later, without changing this value or the saved override.
     *
     * @param settings selected mode, difficulty, and firefighter count
     * @param overrides raw user overrides, before merging defaults; null means none
     * @throws IllegalArgumentException if the mode or required difficulty is missing, or the firefighter count is unsupported
     */
    public int hotspotCount(GameSettings settings, SetupOptions overrides) {
        if (overrides != null && overrides.getHotspotCount() != null) return overrides.getHotspotCount();
        var mode = defaults.mode(settings.mode());
        var difficulty = defaults.difficulty(settings.difficulty());
        var fixed = difficulty.options().getSetup().getHotspotCount();
        if (fixed != null) return fixed;
        fixed = mode.options().getSetup().getHotspotCount();
        if (fixed != null) return fixed;
        return hotspotContribution(mode, difficulty, settings.firefighters());
    }

    private static int hotspotContribution(ModeDefaults mode, DifficultyDefaults difficulty, int firefighters) {
        var contribution = mode.hotspotCounts().get(firefighters);
        if (contribution == null) {
            throw new IllegalArgumentException("Unsupported firefighter count: " + firefighters);
        }
        return contribution + difficulty.hotspotBonus();
    }
}
