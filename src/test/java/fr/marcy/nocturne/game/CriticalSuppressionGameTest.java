package fr.marcy.nocturne.game;

import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.Camp;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/** Borrowed death powers must obey the same suppression rules as their original cards. */
@Tag("critical-interactions")
class CriticalSuppressionGameTest {
    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private GameSession game(Map<Integer, RoleId> seats, RoleId... reserve) {
        GameRules rules = new GameRules(Map.of(), 6, 5, false, false,
                false, false, false, RuleProfile.THIERCELIEUX);
        GameSession game = new GameSession(rules, 9052);
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (int seat = 1; seat <= 12; seat++) {
            RoleId role = seats.getOrDefault(seat, RoleId.VILLAGER);
            assertTrue(game.join(id(seat), "Joueur" + seat));
            assertTrue(game.ready(id(seat), true));
            pinned.put(id(seat), role);
            composition.merge(role, 1, Integer::sum);
        }
        for (RoleId role : reserve) composition.merge(role, 1, Integer::sum);
        game.start(composition, pinned);
        return game;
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

    private void turn(GameSession game, NightTurn turn) {
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == turn);
    }

    private boolean act(GameSession game, int seat, ActionType action, UUID... targets) {
        return game.submit(id(seat), action, List.of(targets), game.token());
    }

    private void attack(GameSession game, int target) {
        turn(game, NightTurn.PACK);
        for (Participant wolf : game.alive().stream().filter(Participant::wolfAligned).toList()) {
            assertTrue(game.submit(wolf.id(), ActionType.PACK_VOTE, List.of(id(target)), game.token()));
        }
    }

    private void voteFor(GameSession game, int target) {
        until(game, current -> current.phase() == GamePhase.DAY_VOTE);
        for (Participant voter : game.alive()) {
            if (game.availableActions(voter.id()).contains(ActionType.VOTE)) {
                assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(target)), game.token()));
            }
        }
    }

    private List<GameEvent> events(List<GameEvent> source, String key) {
        return source.stream().filter(event -> key.equals(event.key())).toList();
    }

    @Test
    @DisplayName("INT-005 — l'Ancien supprime le Chasseur emprunté avant le chagrin du Comédien")
    void elderVerdictSuppressesBorrowedHunterBeforeTheLinkedComedianDies() {
        GameSession game = game(Map.of(1, RoleId.COMEDIAN, 2, RoleId.ELDER,
                        3, RoleId.CUPID, 4, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                RoleId.SEER, RoleId.GUARD, RoleId.HUNTER);
        turn(game, NightTurn.COMEDIAN);
        assertTrue(game.chooseRole(id(1), RoleId.HUNTER, game.token()));
        turn(game, NightTurn.CUPID);
        assertTrue(act(game, 3, ActionType.CUPID, id(1), id(2)));
        player(game, 1).charm();
        attack(game, 10);
        until(game, current -> current.phase() == GamePhase.DAY_VOTE);
        assertEquals(1, game.night());
        assertEquals(RoleId.HUNTER, player(game, 1).powerRole());
        assertTrue(player(game, 1).powersActive());
        game.drainEvents();

        voteFor(game, 2);
        until(game, current -> !player(current, 1).alive());

        assertFalse(player(game, 2).alive());
        assertEquals(RoleId.COMEDIAN, player(game, 1).initialRole());
        assertEquals(RoleId.COMEDIAN, player(game, 1).role());
        assertEquals(Camp.VILLAGE, player(game, 1).activeCamp());
        assertFalse(player(game, 1).powersActive());
        assertNull(player(game, 1).powerRole());
        assertEquals(Set.of(id(2)), player(game, 1).lovers());
        assertEquals(Set.of(id(1)), player(game, 2).lovers());
        assertTrue(player(game, 1).charmed());
        assertFalse(game.availableActions(id(1)).contains(ActionType.SHOOT));
        assertFalse(act(game, 1, ActionType.SHOOT, id(4)));
        assertTrue(player(game, 4).alive());
        List<GameEvent> resolution = game.drainEvents();
        assertEquals(1, events(resolution, "village-powers-lost").size());
        assertTrue(resolution.stream().anyMatch(event -> "death".equals(event.key())
                && id(1).toString().equals(event.values().get("uuid"))
                && "HEARTBREAK".equals(event.values().get("cause"))));
        assertTrue(events(resolution, "hunter-turn").isEmpty());

        until(game, current -> current.night() == 2
                && current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == NightTurn.PACK);
        assertFalse(player(game, 1).powersActive());
        assertNull(player(game, 1).powerRole());
        assertFalse(game.pendingRoleChoice(id(1)));
        assertTrue(game.roleChoices(id(1)).isEmpty());
        assertTrue(events(game.drainEvents(), "hunter-turn").isEmpty());
    }

    @Test
    @DisplayName("INT-012 — la Mère retire le prêt actif sans réarmer le Comédien à la nuit suivante")
    void motherClearsBorrowedHunterAndItDoesNotReturnBeforeTheNextDeath() {
        GameSession game = game(Map.of(1, RoleId.POWERFUL_WOLF_MOTHER, 2, RoleId.WEREWOLF,
                        3, RoleId.COMEDIAN, 4, RoleId.CUPID),
                RoleId.SEER, RoleId.GUARD, RoleId.HUNTER);
        turn(game, NightTurn.COMEDIAN);
        assertTrue(game.chooseRole(id(3), RoleId.HUNTER, game.token()));
        turn(game, NightTurn.CUPID);
        assertTrue(act(game, 4, ActionType.CUPID, id(3), id(5)));
        player(game, 3).charm();
        attack(game, 10);
        turn(game, NightTurn.POWERFUL_WOLF_MOTHER);
        assertEquals(RoleId.HUNTER, player(game, 3).powerRole());
        game.drainEvents();

        assertTrue(act(game, 1, ActionType.MOTHER_SUPPRESS, id(3)));

        assertEquals(RoleId.COMEDIAN, player(game, 3).initialRole());
        assertEquals(RoleId.VILLAGER, player(game, 3).role());
        assertEquals(RoleId.VILLAGER, player(game, 3).powerRole());
        assertEquals(Camp.VILLAGE, player(game, 3).activeCamp());
        assertEquals(Set.of(id(5)), player(game, 3).lovers());
        assertEquals(Set.of(id(3)), player(game, 5).lovers());
        assertTrue(player(game, 3).charmed());
        List<GameEvent> suppression = game.drainEvents();
        assertEquals(id(1), events(suppression, "mother-choice").getFirst().recipient());
        assertEquals(id(3), events(suppression, "mother-targeted").getFirst().recipient());

        until(game, current -> {
            if (current.night() == 2) {
                assertEquals(RoleId.VILLAGER, player(current, 3).powerRole());
                assertFalse(current.phase() == GamePhase.NIGHT_ACTIONS
                        && current.turn() == NightTurn.COMEDIAN);
                assertFalse(current.pendingRoleChoice(id(3)));
                assertTrue(current.roleChoices(id(3)).isEmpty());
            }
            return current.night() == 2 && current.phase() == GamePhase.NIGHT_ACTIONS
                    && current.turn() == NightTurn.PACK;
        });
        assertTrue(player(game, 3).alive());
        assertFalse(game.chooseRole(id(3), RoleId.HUNTER, game.token()));
        assertTrue(events(game.drainEvents(), "comedian-reserve").isEmpty());
        attack(game, 3);
        until(game, current -> current.night() == 2 && current.phase() == GamePhase.DAWN);

        assertFalse(player(game, 3).alive());
        assertFalse(player(game, 5).alive());
        assertEquals(RoleId.COMEDIAN, player(game, 3).initialRole());
        assertEquals(RoleId.VILLAGER, player(game, 3).role());
        assertEquals(Camp.VILLAGE, player(game, 3).activeCamp());
        assertEquals(Set.of(id(5)), player(game, 3).lovers());
        assertTrue(player(game, 3).charmed());
        assertFalse(game.availableActions(id(3)).contains(ActionType.SHOOT));
        assertFalse(act(game, 3, ActionType.SHOOT, id(2)));
        assertTrue(player(game, 2).alive());
        assertTrue(events(game.drainEvents(), "hunter-turn").isEmpty());
    }
}
