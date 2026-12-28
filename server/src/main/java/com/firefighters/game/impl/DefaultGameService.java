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
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Manages game identity and overviews, delegating configuration preparation to the setup service. */
@Service
@Transactional(readOnly = true)
public class DefaultGameService implements GameService {
    private final GameRepository games;
    private final GameSetupService setup;
    private final TransactionTemplate creation;

    /** Uses game persistence and the public setup service, without depending on its implementation. */
    public DefaultGameService(GameRepository games, GameSetupService setup, PlatformTransactionManager transactions) {
        this.games = games;
        this.setup = setup;
        this.creation = new TransactionTemplate(transactions);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public GameSummary create(String ownerId, GameSettings settings) {
        requireIdentity(ownerId);
        var existing = games.findActiveByOwnerId(ownerId).orElse(null);
        if (existing != null) {
            throw activeOwnership(existing);
        }
        var attempted = Game.setup(ownerId, setup.initialConfiguration(settings));
        try {
            return creation.execute(status -> toSummary(games.save(attempted)));
        } catch (RuntimeException failure) {
            // The write transaction has rolled back before any conflict lookup runs.
            // Games has two unique keys: UUID and active owner. Do not mask UUID collisions.
            if (isUniqueViolation(failure) && !games.existsById(attempted.id())) {
                var winner = games.findActiveByOwnerId(ownerId).orElse(null);
                if (winner != null) throw activeOwnership(winner);
            }
            throw failure;
        }
    }

    @Override public GameSummary current(String ownerId) {
        requireIdentity(ownerId);
        return toSummary(games.findActiveByOwnerId(ownerId).orElseThrow(() ->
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
        return game.summary();
    }

    private static void requireIdentity(String identity) {
        if (identity == null || identity.isBlank()) {
            throw failure(Reason.INVALID_INPUT, "game.identityRequired", "An authenticated account identity is required.");
        }
    }

    private static GameException missingGame() {
        return failure(Reason.NOT_FOUND, "game.notFound", "Game not found.");
    }

    private static boolean isUniqueViolation(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof DuplicateKeyException) return true;
        }
        return false;
    }

    private static GameException activeOwnership(Game existing) {
        return new GameException(Reason.CONFLICT,
            new GameError("game.activeOwnership", "You already own an active game.", List.of()),
            toSummary(existing));
    }

    private static GameException failure(Reason reason, String code, String message) {
        return new GameException(reason, new GameError(code, message, List.of()));
    }
}
