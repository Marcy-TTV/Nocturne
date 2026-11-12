package fr.marcy.nocturne.simulation.scenario;

import fr.marcy.nocturne.game.ActionToken;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GameEvent;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Drives the same public rule entry points as players, using only virtual identities. */
final class ScenarioExecution {
    private static final Set<String> TRACED_EVENTS = Set.of("phase", "death", "game-end", "mayor", "individual", "deterministic-choice");
    final GameSession game;
    final Map<RoleId, Integer> roles;
    final List<String> actions = new ArrayList<>();
    final List<String> assertions = new ArrayList<>();
    private final List<GameEvent> events = new ArrayList<>();

    ScenarioExecution(GameRules rules, long seed, Map<RoleId, Integer> roles) {
        this.roles = roles;
        game = new GameSession(rules, seed);
    }

    void joinBots() {
        int count = roles.values().stream().mapToInt(Integer::intValue).sum();
        for (int i = 1; i <= count; i++) {
            UUID id = new UUID(0x4E4F435455524E45L, i);
            check(game.join(id, "Bot " + i) && game.ready(id, true), "Le bot " + i + " rejoint le lobby et se déclare prêt.");
        }
        collectEvents();
    }

    void start() {
        actions.add("Lancement de la partie avec la composition du scénario.");
        game.start(roles);
        collectEvents();
        check(game.phase() == GamePhase.ROLE_REVEAL, "La partie passe du lobby à la révélation des rôles.");
    }

    List<UUID> players(RoleId role) {
        return game.participants().values().stream().filter(p -> p.role() == role).map(Participant::id).toList();
    }

    UUID player(RoleId role) { return players(role).getFirst(); }
    boolean alive(UUID player) { return game.participants().get(player).alive(); }

    void phase(GamePhase phase) { until(() -> game.phase() == phase, phase.name()); }

    void turn(int night, NightTurn turn) {
        until(() -> game.night() == night && game.phase() == GamePhase.NIGHT_ACTIONS && game.turn() == turn,
                "nuit " + night + " / " + turn);
    }

    void until(BooleanSupplier condition, String target) {
        for (int seconds = 0; seconds < 5000; seconds++) {
            if (condition.getAsBoolean()) return;
            tick();
        }
        throw new AssertionError("Étape jamais atteinte : " + target + ". État final : " + position());
    }

    void tick() { game.tick(); collectEvents(); }

    void submit(UUID actor, ActionType type, UUID... targets) {
        submit(true, game.token(), actor, type, targets);
    }

    void reject(UUID actor, ActionType type, UUID... targets) {
        submit(false, game.token(), actor, type, targets);
    }

    void reject(ActionToken token, UUID actor, ActionType type, UUID... targets) {
        submit(false, token, actor, type, targets);
    }

    private void submit(boolean expected, ActionToken token, UUID actor, ActionType type, UUID... targets) {
        String action = game.name(actor) + " : " + type + " " + Arrays.stream(targets).map(game::name).toList();
        actions.add(position() + " — " + action);
        boolean accepted = game.submit(actor, type, List.of(targets), token);
        collectEvents();
        check(expected == accepted, action + (expected ? " doit être acceptée." : " doit être refusée."));
    }

    void pack(int night, UUID victim) {
        turn(night, NightTurn.PACK);
        for (Participant p : game.alive()) if (p.role().isWolf()) submit(p.id(), ActionType.PACK_VOTE, victim);
    }

    void unanimous(UUID target) {
        for (Participant p : game.alive()) submit(p.id(), ActionType.VOTE, target);
    }

    void elect(UUID captain) {
        phase(GamePhase.MAYOR_ELECTION);
        unanimous(captain);
        phase(GamePhase.DAY_DISCUSSION);
        check(captain.equals(game.mayor()), game.name(captain) + " est élu Capitaine.");
    }

    void execute(UUID target) {
        phase(GamePhase.DAY_VOTE);
        unanimous(target);
        until(() -> !alive(target), "exécution de " + game.name(target));
    }

    void outcome(GameResult.Outcome outcome) {
        phase(GamePhase.GAME_END);
        check(game.result() != null && game.result().outcome() == outcome, "Résultat attendu : " + outcome + ".");
    }

    List<GameEvent> events(String key) {
        collectEvents();
        return events.stream().filter(event -> event.key().equals(key)).toList();
    }

    void collectEvents() {
        for (GameEvent event : game.drainEvents()) {
            events.add(event);
            if (TRACED_EVENTS.contains(event.key())) actions.add(event.key() + " " + new TreeMap<>(event.values()));
        }
    }

    void stop() {
        actions.add("Arrêt demandé dans l’état " + position() + ".");
        game.stop();
        collectEvents();
    }

    void check(boolean condition, String description) {
        assertions.add((condition ? "Réussi — " : "Échec — ") + description);
        if (!condition) throw new AssertionError(description);
    }

    String position() {
        return "Nuit " + game.night() + " / " + game.phase() + (game.turn() == null ? "" : " / " + game.turn());
    }

    String outcome() {
        List<GameEvent> finished = events("game-end");
        return finished.isEmpty() ? position() : finished.getLast().values().get("result");
    }
}
