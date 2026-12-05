package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GameSessionInvariantTest {
    private static final UUID OUTSIDER = new UUID(0, 0);
    private static final Set<String> PRIVATE_EVENTS = Set.of("role", "pack", "selection", "pack-changed",
            "pack-cancelled", "pack-abstained", "lovers", "inspect", "witch-victim", "potion-life",
            "potion-death", "hunter-turn", "successor-turn", "reprieve-granted", "reprieve-received", "raven-defied");

    @Test void noisyMatchesRemainConsistentAndRepeatableAcrossAllSupportedSizes() {
        Set<ActionType> exercised = EnumSet.noneOf(ActionType.class);
        Set<String> observed = new HashSet<>();
        for (int size = 3; size <= 24; size++) {
            for (boolean accelerated : List.of(false, true)) {
                for (int run = 0; run < 3; run++) {
                    long seed = 830_087L + size * 31L + run * 1_009L + (accelerated ? 1 : 0);
                    GameRules rules = rules(size, accelerated, run > 0);
                    Trace trace = play(size, rules, seed, exercised);
                    assertEquals(trace, play(size, rules, seed, exercised), "Graine " + seed);
                    trace.events().forEach(event -> observed.add(event.key()));
                }
            }
        }
        EnumSet<ActionType> classicActions = EnumSet.of(ActionType.VOTE, ActionType.CUPID,
                ActionType.PROTECT, ActionType.INSPECT, ActionType.PACK_VOTE, ActionType.WHITE_KILL,
                ActionType.HEAL, ActionType.POISON, ActionType.RAVEN, ActionType.SHOOT,
                ActionType.SUCCESSOR, ActionType.REPRIEVE, ActionType.DEFY_RAVEN);
        assertEquals(classicActions, exercised);
        assertTrue(observed.containsAll(Set.of("disconnect", "reconnect", "death", "return-lobby", "tribunal-finalists")));
    }

    private Trace play(int size, GameRules rules, long seed, Set<ActionType> exercised) {
        GameSession game = new GameSession(rules, seed);
        Random requests = new Random(seed);
        List<UUID> roster = new ArrayList<>();
        List<GameEvent> timeline = new ArrayList<>();
        Set<UUID> deaths = new HashSet<>();
        for (int seat = 1; seat <= size; seat++) {
            UUID id = new UUID(seed, seat);
            roster.add(id);
            assertTrue(game.join(id, "Joueur" + seat));
            assertTrue(game.ready(id, true));
        }
        game.start(size < 6 ? Map.of(RoleId.WEREWOLF, 1, RoleId.SEER, 1, RoleId.VILLAGER, size - 2)
                : new RoleAssignmentService().preset(size));
        assertFalse(game.join(OUTSIDER, "Retard"));
        Set<UUID> registered = Set.copyOf(roster);

        for (int tick = 0; game.active() && tick < 2_000; tick++) {
            try {
                UUID id = roster.get(requests.nextInt(size));
                switch (requests.nextInt(12)) {
                    case 0 -> {
                        game.disconnect(id);
                        if (requests.nextBoolean()) game.disconnect(roster.get(requests.nextInt(size)));
                    }
                    case 1, 2 -> assertTrue(game.join(id, game.name(id)));
                    case 3 -> checkPause(game);
                    default -> { }
                }
                submitRequests(game, roster, requests, exercised);
                collect(game, timeline, deaths);
                checkState(game, registered, deaths);
                if (game.active()) game.tick();
                collect(game, timeline, deaths);
                checkState(game, registered, deaths);
            } catch (AssertionError error) {
                throw new AssertionError("Graine " + seed + ", tick " + tick + ", " + game.phase() + " / " + game.turn(), error);
            }
        }

        assertEquals(GamePhase.GAME_END, game.phase(), "Partie inachevée, graine " + seed);
        GameResult result = game.result();
        assertTrue(registered.containsAll(result.winners()));
        assertEquals(game.individualWinners(), result.individualWinners());
        assertEquals(1, timeline.stream().filter(event -> event.key().equals("game-end")).count());
        List<GameSession.AuditRecord> audit = game.auditTrail();
        Set<UUID> connected = new HashSet<>();
        for (Participant player : game.participants().values()) {
            if (player.connected()) connected.add(player.id());
        }
        while (game.phase() == GamePhase.GAME_END) game.tick();
        collect(game, timeline, deaths);
        assertEquals(connected.isEmpty() ? GamePhase.IDLE : GamePhase.LOBBY, game.phase());
        assertEquals(connected, game.participants().keySet());
        assertNull(game.result());
        assertTrue(game.auditTrail().isEmpty());
        assertTrue(game.participants().values().stream().allMatch(p -> p.alive() && !p.ready()
                && p.role() == null && p.lover() == null && p.votesCast() == 0 && p.lifePotion() && p.deathPotion()));
        return new Trace(result, audit, List.copyOf(timeline));
    }

    private void submitRequests(GameSession game, List<UUID> roster, Random requests, Set<ActionType> exercised) {
        ActionToken token = game.token();
        List<UUID> senders = new ArrayList<>(roster);
        Collections.shuffle(senders, requests);
        for (UUID id : senders) {
            if (!token.equals(game.token())) {
                // A second request prepared on the same tick may arrive after the transition.
                for (UUID sender : senders) {
                    if (!game.availableActions(sender).isEmpty()) assertFalse(game.pass(sender, token));
                }
                break;
            }
            var available = game.availableActions(id);
            if (available.isEmpty() || requests.nextInt(6) == 0) continue;
            if (requests.nextInt(7) == 0) {
                assertEquals(!available.contains(ActionType.REPRIEVE), game.pass(id, token));
                continue;
            }
            List<ActionType> actions = available.stream().sorted().toList();
            ActionType action = actions.get(actions.size() == 1 ? 0 : requests.nextInt(actions.size()));
            assertFalse(game.submit(id, action, List.of(OUTSIDER), token));
            if (action.targetCount() == 0) {
                assertTrue(game.submit(id, action, List.of(), token));
                exercised.add(action);
                continue;
            }
            List<UUID> candidates = game.eligibleTargets(id, action);
            assertFalse(candidates.isEmpty(), "Action sans cible : " + action);
            int index = requests.nextInt(4) == 0 ? requests.nextInt(candidates.size()) : 0;
            List<UUID> targets = switch (action) {
                case HEAL -> List.of();
                case CUPID -> List.of(candidates.get(index), candidates.get((index + 1) % candidates.size()));
                default -> List.of(candidates.get(index));
            };
            assertTrue(game.submit(id, action, targets, token), "Action proposée mais refusée : " + action);
            exercised.add(action);
        }
    }

    private void checkState(GameSession game, Set<UUID> roster, Set<UUID> deaths) {
        assertEquals(roster, game.participants().keySet());
        assertEquals(game.phase() == GamePhase.GAME_END, game.result() != null);
        assertTrue(game.remainingSeconds() > 0 && game.remainingSeconds() <= game.phaseDuration());
        for (Participant player : game.participants().values()) {
            assertEquals(!deaths.contains(player.id()), player.alive());
            if (player.lover() != null) {
                Participant lover = game.participants().get(player.lover());
                assertNotNull(lover);
                assertEquals(player.id(), lover.lover());
                assertEquals(player.alive(), lover.alive());
            }
            var actions = game.availableActions(player.id());
            if (!player.connected()) assertTrue(actions.isEmpty());
            if (!player.alive()) assertTrue(Set.of(ActionType.SHOOT, ActionType.SUCCESSOR).containsAll(actions));
        }
        Map<UUID, Integer> ballotsPerTarget = new HashMap<>();
        game.voteBallots().forEach((voter, target) -> {
            assertFalse(deaths.contains(voter));
            assertFalse(deaths.contains(target));
            ballotsPerTarget.merge(target, 1, Integer::sum);
        });
        Map<UUID, Integer> counts = game.voteCounts();
        assertTrue(counts.keySet().containsAll(ballotsPerTarget.keySet()));
        counts.forEach((target, votes) -> {
            assertTrue(roster.contains(target));
            assertFalse(deaths.contains(target));
            int bonus = votes - ballotsPerTarget.getOrDefault(target, 0);
            assertTrue(bonus == 0 || bonus == 2 && target.equals(game.ravenTarget()));
        });
    }

    private void checkPause(GameSession game) {
        GamePhase phase = game.phase();
        int seconds = game.remainingSeconds();
        boolean hidden = game.nightHidden();
        assertTrue(game.pause());
        game.tick();
        assertEquals(seconds, game.remainingSeconds());
        assertEquals(hidden, game.nightHidden());
        assertTrue(game.resume());
        assertEquals(phase, game.phase());
        assertEquals(seconds, game.remainingSeconds());
        assertEquals(hidden, game.nightHidden());
    }

    private void collect(GameSession game, List<GameEvent> timeline, Set<UUID> deaths) {
        for (GameEvent event : game.drainEvents()) {
            if (PRIVATE_EVENTS.contains(event.key())) assertNotNull(event.recipient(), event.key());
            if (event.key().equals("death")) {
                assertNull(event.recipient());
                assertTrue(deaths.add(UUID.fromString(event.values().get("uuid"))), "Mort comptée deux fois");
            }
            timeline.add(event);
        }
    }

    private GameRules rules(int size, boolean accelerated, boolean veillees) {
        Map<String, Integer> timers = accelerated ? Map.of() : Map.of("role-reveal", 3, "night-transition", 3,
                "day-discussion", 30, "day-vote", 20, "mayor-election", 20, "dawn", 3, "game-end", 3);
        return size < 6 ? GameRules.devRules(timers, 3, 5, accelerated)
                : new GameRules(timers, 6, 5, accelerated, false, veillees, veillees, veillees);
    }

    private record Trace(GameResult result, List<GameSession.AuditRecord> audit, List<GameEvent> events) {}
}
