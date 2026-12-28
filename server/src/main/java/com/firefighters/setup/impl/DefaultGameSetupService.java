package com.firefighters.setup.impl;

import com.firefighters.core.DataFieldMessage;
import com.firefighters.game.GameError;
import com.firefighters.game.GameException;
import com.firefighters.game.GameException.Reason;
import com.firefighters.game.dao.GameRepository;
import com.firefighters.setup.Difficulty;
import com.firefighters.setup.GameConfig;
import com.firefighters.setup.GameMode;
import com.firefighters.setup.GameSettings;
import com.firefighters.setup.GameSetup;
import com.firefighters.setup.GameSetupService;
import com.firefighters.setup.RuleOptions;
import com.firefighters.setup.RuleOptionsResolver;
import com.firefighters.setup.SetupDefaults;
import com.firefighters.setup.Specialist;
import com.firefighters.setup.SpecialistCatalog;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Implements configuration preparation, phase-authorized setup reads, and setup catalog access. */
@Service
public class DefaultGameSetupService implements GameSetupService {
    private final GameRepository games;
    private final SetupDefaults defaults;
    private final RuleOptionsResolver rules;
    private final SpecialistCatalog specialists;

    /** Uses the shared game aggregate and public setup catalogs/rules; game workflows remain separate. */
    public DefaultGameSetupService(GameRepository games, SetupDefaults defaults,
                                    RuleOptionsResolver rules, SpecialistCatalog specialists) {
        this.games = games;
        this.defaults = defaults;
        this.rules = rules;
        this.specialists = specialists;
    }

    @Override public GameConfig initialConfiguration(GameSettings settings) {
        var core = initialSettings(settings);
        var config = new GameConfig(core, new RuleOptions());
        var issues = rules.validate(config);
        if (!issues.isEmpty()) {
            throw new GameException(Reason.INVALID_INPUT,
                new GameError("game.invalidSettings", "Game settings are invalid.", issues));
        }
        return config;
    }

    @Override
    @Transactional(readOnly = true)
    public GameSetup setup(String requesterId, String gameId) {
        if (requesterId == null || requesterId.isBlank()) {
            throw failure(Reason.INVALID_INPUT, "game.identityRequired", "An authenticated account identity is required.");
        }
        if (gameId == null || gameId.isBlank()) throw missingGame();
        var game = games.findById(gameId).orElseThrow(DefaultGameSetupService::missingGame);
        if (!game.ownerId().equals(requesterId) && !game.phase().readableByOthers()) {
            throw failure(Reason.FORBIDDEN, "game.forbidden", "Only the owner can access private game setup.");
        }
        return new GameSetup(game.version(), game.config());
    }

    @Override public GameConfig defaults(GameMode mode, Difficulty difficulty) {
        if (mode == null) {
            throw new GameException(Reason.INVALID_INPUT, new GameError("game.modeRequired", "Game mode is required.",
                List.of(new DataFieldMessage("required", "mode"))));
        }
        var selectedMode = defaults.mode(mode);
        var selectedDifficulty = defaults.difficulty(difficulty == null ? selectedMode.defaultDifficulty() : difficulty);
        var base = new GameSettings();
        var core = new GameSettings(base.name(), base.players(), 1, base.aiCount(), base.aiPolicy(),
            base.firefighters(), mode, selectedDifficulty.difficulty(), base.randomRoles());
        return new GameConfig(core, rules.resolve(new GameConfig(core, null)));
    }

    @Override public List<Specialist> specialists() { return specialists.all(); }

    private GameSettings initialSettings(GameSettings supplied) {
        var base = new GameSettings();
        var difficulty = supplied == null ? null : supplied.difficulty();
        if (supplied == null) supplied = base;
        if (difficulty == null && supplied.mode() != null) difficulty = defaults.mode(supplied.mode()).defaultDifficulty();
        String name = supplied.name() == null || supplied.name().isBlank() ? base.name() : supplied.name();
        return new GameSettings(name, supplied.players(), 1, supplied.aiCount(), supplied.aiPolicy(),
            supplied.firefighters(), supplied.mode(), difficulty, supplied.randomRoles());
    }

    private static GameException missingGame() {
        return failure(Reason.NOT_FOUND, "game.notFound", "Game not found.");
    }

    private static GameException failure(Reason reason, String code, String message) {
        return new GameException(reason, new GameError(code, message, List.of()));
    }
}
