package com.firefighters.game.impl;

import com.firefighters.game.GameError;
import com.firefighters.game.GameException;
import com.firefighters.game.GameException.Reason;
import com.firefighters.game.GameService;
import com.firefighters.game.GamePhase;
import com.firefighters.game.GameSummary;
import com.firefighters.game.dao.Game;
import com.firefighters.game.dao.GameRepository;
import com.firefighters.setup.GameSettings;
import com.firefighters.setup.GameSetupService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manages game identity and overviews, delegating configuration preparation to the setup service. */
@Service
@Transactional(readOnly = true)
public class DefaultGameService implements GameService {
    private final GameRepository games;
    private final GameSetupService setup;

    /** Uses game persistence and the public setup service, without depending on its implementation. */
    public DefaultGameService(GameRepository games, GameSetupService setup) {
        this.games = games;
        this.setup = setup;
    }

    @Override
    @Transactional
    public GameSummary create(String ownerId, GameSettings settings) {
        requireIdentity(ownerId);
        if (games.findByActiveOwnerId(ownerId).isPresent()) {
            throw failure(Reason.CONFLICT, "game.activeOwnership", "You already own an active game.");
        }
        var config = setup.initialConfiguration(settings);
        return toSummary(games.save(Game.setup(ownerId, config)));
    }

    @Override public GameSummary current(String ownerId) {
        requireIdentity(ownerId);
        return toSummary(games.findByActiveOwnerId(ownerId).orElseThrow(() ->
            failure(Reason.NOT_FOUND, "game.noActiveGame", "No active owned game exists.")));
    }

    @Override public GameSummary summary(String requesterId, String gameId) {
        requireIdentity(requesterId);
        var game = find(gameId);
        if (!game.ownerId().equals(requesterId) && game.phase() != GamePhase.ADVERTISED) {
            throw failure(Reason.FORBIDDEN, "game.forbidden", "You cannot access this game.");
        }
        return toSummary(game);
    }

    private Game find(String gameId) {
        if (gameId == null || gameId.isBlank()) throw missingGame();
        return games.findById(gameId).orElseThrow(DefaultGameService::missingGame);
    }

    private static GameSummary toSummary(Game game) {
        return new GameSummary(game.id(), game.ownerId(), game.phase(), game.settings(), game.available());
    }

    private static void requireIdentity(String identity) {
        if (identity == null || identity.isBlank()) {
            throw failure(Reason.INVALID_INPUT, "game.identityRequired", "An authenticated account identity is required.");
        }
    }

    private static GameException missingGame() {
        return failure(Reason.NOT_FOUND, "game.notFound", "Game not found.");
    }

    private static GameException failure(Reason reason, String code, String message) {
        return new GameException(reason, new GameError(code, message, List.of()));
    }
}
