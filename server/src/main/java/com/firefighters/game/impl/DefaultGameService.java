package com.firefighters.game.impl;

import com.firefighters.core.DataFieldMessage;
import com.firefighters.game.GameError;
import com.firefighters.game.GameException.Reason;
import com.firefighters.game.GameException;
import com.firefighters.game.GameFilter;
import com.firefighters.game.GameListing;
import com.firefighters.game.GameService;
import com.firefighters.game.GameSummary;
import com.firefighters.game.dao.Game;
import com.firefighters.game.dao.GameRepository;
import com.firefighters.setup.GameSettings;
import com.firefighters.setup.GameSetupService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Manages game identity and overviews, delegating configuration preparation to the setup service. */
@Service
@Transactional(readOnly = true)
public class DefaultGameService implements GameService {
    private static final Map<String, String> SORT_PROPERTIES = Map.ofEntries(
        Map.entry("id", "id"), Map.entry("ownerId", "ownerId"), Map.entry("phase", "phase"),
        Map.entry("createdAt", "createdAt"), Map.entry("updatedAt", "updatedAt"), Map.entry("name", "core.name"),
        Map.entry("players", "core.players"), Map.entry("humans", "core.humans"), Map.entry("aiCount", "core.aiCount"),
        Map.entry("aiPolicy", "core.aiPolicy"), Map.entry("firefighters", "core.firefighters"), Map.entry("mode", "core.mode"),
        Map.entry("difficulty", "core.difficulty"), Map.entry("randomRoles", "core.randomRoles"), Map.entry("available", "available"));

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
        if (!game.ownerId().equals(requesterId) && !game.phase().readableByOthers()) {
            throw failure(Reason.FORBIDDEN, "game.forbidden", "You cannot access this game.");
        }
        return toSummary(game);
    }

    @Override public GameListing list(String requesterId, GameFilter filter, long offset, int size, Sort sort) {
        requireIdentity(requesterId);
        if (offset < 0) throw invalidFilter("offset", "Offset cannot be negative.");
        if (size < 1 || size > 100) throw invalidFilter("size", "Page size must be between 1 and 100.");
        if (filter == null) filter = new GameFilter(null, null, null, null, null, null);
        if (filter.minAvailable() != null && filter.minAvailable() < 0) {
            throw invalidFilter("minAvailable", "Minimum availability cannot be negative.");
        }
        var orders = new ArrayList<Sort.Order>();
        if (sort == null || sort.isUnsorted()) sort = Sort.by(Sort.Direction.DESC, "createdAt");
        for (var order : sort) {
            String property = SORT_PROPERTIES.get(order.getProperty());
            if (property == null) throw invalidFilter("sort", "Unsupported summary sort field.");
            orders.add(new Sort.Order(order.getDirection(), property));
        }
        if (sort.getOrderFor("id") == null) orders.add(Sort.Order.asc("id"));
        return games.findVisible(requesterId, filter, offset, size, Sort.by(orders));
    }

    private static GameException invalidFilter(String field, String message) {
        return new GameException(Reason.INVALID_INPUT,
            new GameError("game.invalidInput", message, List.of(new DataFieldMessage("invalidValue", field))));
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
