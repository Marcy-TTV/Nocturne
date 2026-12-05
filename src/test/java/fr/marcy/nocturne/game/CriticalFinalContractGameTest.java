package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@Tag("critical-interactions")
class CriticalFinalContractGameTest {
    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private GameSession game(Map<Integer, RoleId> seats, boolean reverseCards) {
        GameRules rules = new GameRules(Map.of(), 6, 60, false, false,
                false, false, false, RuleProfile.THIERCELIEUX);
        GameSession game = new GameSession(rules, 9051);
        Map<RoleId, Integer> composition = new LinkedHashMap<>();
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        // The circle belongs to joining order, which must stay constant in both replays.
        for (int seat = 1; seat <= 10; seat++) {
            RoleId role = seats.getOrDefault(seat, RoleId.VILLAGER);
            assertTrue(game.join(id(seat), "Joueur" + seat));
            assertTrue(game.ready(id(seat), true));
            pinned.put(id(seat), role);
            composition.merge(role, 1, Integer::sum);
        }
        game.start(reverseCards ? reversed(composition) : composition,
                reverseCards ? reversed(pinned) : pinned);
        return game;
    }

    private <K, V> Map<K, V> reversed(Map<K, V> source) {
        List<Map.Entry<K, V>> entries = new ArrayList<>(source.entrySet());
        Collections.reverse(entries);
        Map<K, V> result = new LinkedHashMap<>();
        entries.forEach(entry -> result.put(entry.getKey(), entry.getValue()));
        return result;
    }

    private Participant player(GameSession game, int seat) {
        return game.participants().get(id(seat));
    }

    private void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 8_000; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
    }

    private void phase(GameSession game, GamePhase phase) {
        until(game, current -> current.phase() == phase);
    }

    private void turn(GameSession game, NightTurn turn) {
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == turn);
    }

    private boolean act(GameSession game, int seat, ActionType action, UUID... targets) {
        return game.submit(id(seat), action, List.of(targets), game.token());
    }

    private void voteFor(GameSession game, int target) {
        phase(game, GamePhase.DAY_VOTE);
        for (Participant voter : game.alive()) {
            if (game.availableActions(voter.id()).contains(ActionType.VOTE)) {
                assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(target)), game.token()));
            }
        }
    }

    @Test
    @DisplayName("INT-016 — la Servante ne peut prendre la carte de l'Idiot déjà révélé")
    void servantCannotAcquireAnIdiotRevealedByAnEarlierVerdict() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                3, RoleId.IDIOT, 8, RoleId.WEREWOLF), false);
        voteFor(game, 3);
        phase(game, GamePhase.SERVANT_CHOICE);
        assertTrue(player(game, 3).alive());
        assertFalse(player(game, 3).idiotRevealed());
        assertTrue(game.pass(id(1), game.token()));
        assertTrue(player(game, 3).alive());
        assertTrue(player(game, 3).idiotRevealed());
        List<GameEvent> firstVerdict = game.drainEvents();
        assertEquals(1, firstVerdict.stream().filter(event -> "idiot-revealed".equals(event.key())).count());
        assertTrue(firstVerdict.stream().noneMatch(event -> "death".equals(event.key())));

        voteFor(game, 3);
        until(game, current -> current.phase() == GamePhase.SERVANT_CHOICE || !player(current, 3).alive());
        assertFalse(player(game, 3).alive());
        assertNotEquals(GamePhase.SERVANT_CHOICE, game.phase());
        assertEquals(RoleId.DEVOTED_SERVANT, player(game, 1).role());
        assertEquals(RoleId.IDIOT, player(game, 3).role());
        assertFalse(act(game, 1, ActionType.SERVE));
        List<GameEvent> secondVerdict = game.drainEvents();
        assertTrue(secondVerdict.stream().noneMatch(event -> "servant-turn".equals(event.key())));
        List<GameEvent> deaths = secondVerdict.stream().filter(event -> "death".equals(event.key())
                && id(3).toString().equals(event.values().get("uuid"))).toList();
        assertEquals(1, deaths.size());
        assertEquals("PUBLIC_VOTE", deaths.getFirst().values().get("cause"));
    }

    private record RemainingPower(RoleId role, RoleId powerRole, boolean powersActive,
                                  boolean lifePotion, boolean deathPotion,
                                  boolean foxPowerAvailable, boolean judgePowerAvailable) {}

    private record Replay(Set<UUID> survivors, Map<UUID, RemainingPower> powers,
                          List<GameEvent> events, List<GameSession.ChronicleEntry> chronicle,
                          GameResult result) {}

    private Replay replay(boolean reverseCards) {
        GameSession game = game(Map.of(1, RoleId.SEER, 2, RoleId.WITCH,
                3, RoleId.WEREWOLF, 4, RoleId.WEREWOLF), reverseCards);
        assertEquals(List.of(id(1), id(2), id(3), id(4), id(5),
                id(6), id(7), id(8), id(9), id(10)), List.copyOf(game.participants().keySet()));
        turn(game, NightTurn.SEER);
        assertTrue(act(game, 1, ActionType.INSPECT, id(3)));
        turn(game, NightTurn.PACK);
        assertTrue(act(game, 3, ActionType.PACK_VOTE, id(5)));
        assertTrue(act(game, 4, ActionType.PACK_VOTE, id(5)));
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, 2, ActionType.HEAL, id(5)));
        assertTrue(act(game, 2, ActionType.POISON, id(4)));
        phase(game, GamePhase.DAY_DISCUSSION);
        assertTrue(player(game, 5).alive());
        assertFalse(player(game, 4).alive());
        assertFalse(player(game, 2).lifePotion());
        assertFalse(player(game, 2).deathPotion());
        voteFor(game, 3);
        phase(game, GamePhase.GAME_END);
        assertNotNull(game.result());
        assertEquals(GameResult.Outcome.VILLAGE, game.result().outcome());
        Set<UUID> survivors = game.alive().stream().map(Participant::id).collect(Collectors.toSet());
        assertEquals(Set.of(id(1), id(2), id(5), id(6), id(7), id(8), id(9), id(10)), survivors);
        Map<UUID, RemainingPower> powers = new LinkedHashMap<>();
        game.participants().forEach((playerId, participant) -> powers.put(playerId,
                new RemainingPower(participant.role(), participant.powerRole(), participant.powersActive(),
                        participant.lifePotion(), participant.deathPotion(),
                        participant.foxPowerAvailable(), participant.judgePowerAvailable())));
        List<GameEvent> events = game.drainEvents();
        List<GameEvent> inspection = events.stream().filter(event -> "inspect".equals(event.key())).toList();
        assertEquals(1, inspection.size());
        assertEquals(id(1), inspection.getFirst().recipient());
        assertEquals("WEREWOLF", inspection.getFirst().values().get("role"));
        for (String potion : List.of("potion-life", "potion-death")) {
            List<GameEvent> notices = events.stream().filter(event -> potion.equals(event.key())).toList();
            assertEquals(1, notices.size());
            assertEquals(id(2), notices.getFirst().recipient());
        }
        assertEquals(1, events.stream().filter(event -> "game-end".equals(event.key())).count());
        return new Replay(survivors, powers, events, game.chronicle(), game.result());
    }

    @Test
    @DisplayName("INT-051 / FX-15 — le rejeu permute les cartes sans changer le cercle")
    void replayAtFixedSeatsKeepsSurvivorsResourcesRecipientsAndResultWhenCardMapsAreReversed() {
        Replay direct = replay(false);
        Replay reversed = replay(true);
        assertEquals(direct, reversed,
                "Les mêmes commandes doivent conserver survivants, ressources, audiences et victoire");
    }
}
