package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.village.VillageBuilding;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.Camp;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Additional D04 matrix: copied powers and reactions queued before the Elder's death. */
@Tag("critical-interactions")
class CriticalSuppressionMatrixGameTest {
    private enum Suppression { MOTHER, ELDER_VERDICT }

    private static Stream<Arguments> copiedPowers() {
        // Every currently playable reserve power, including the two Village-module cards.
        return Stream.of(RoleId.SEER, RoleId.WITCH, RoleId.GUARD, RoleId.HUNTER, RoleId.ELDER,
                        RoleId.SCAPEGOAT, RoleId.RAVEN, RoleId.PYROMANIAC, RoleId.FOX,
                        RoleId.BEAR_TAMER, RoleId.STUTTERING_JUDGE, RoleId.RUSTY_SWORD_KNIGHT,
                        RoleId.WILD_CHILD, RoleId.WOLF_DOG, RoleId.COLOSSUS, RoleId.SAVANT_MONKEY)
                .flatMap(role -> Stream.of(Suppression.values())
                        // An actual Elder plus its reserve card would violate card uniqueness.
                        .filter(source -> source != Suppression.ELDER_VERDICT || role != RoleId.ELDER)
                        .map(source -> Arguments.of(role, source)));
    }

    private static Stream<Arguments> queuedReactions() {
        return Stream.of(RoleId.HUNTER, RoleId.SCAPEGOAT)
                .flatMap(role -> Stream.of(false, true).map(copied -> Arguments.of(role, copied)));
    }

    private UUID id(int seat) { return new UUID(0, seat); }

    private RoleId[] reserve(RoleId role) {
        List<RoleId> reserve = new ArrayList<>();
        reserve.add(role);
        Stream.of(RoleId.SEER, RoleId.GUARD, RoleId.HUNTER)
                .filter(filler -> filler != role).limit(2).forEach(reserve::add);
        return reserve.toArray(RoleId[]::new);
    }

    private GameSession game(Map<Integer, RoleId> seats, RoleId... reserve) {
        boolean village = Stream.concat(seats.values().stream(), Stream.of(reserve))
                .anyMatch(role -> role == RoleId.RAVEN || role == RoleId.PYROMANIAC);
        return game(seats, village, Map.of(), reserve);
    }

    private GameSession game(Map<Integer, RoleId> seats, boolean village,
                             Map<UUID, VillageBuilding> homes, RoleId... reserve) {
        GameRules rules = new GameRules(Map.of(), 6, 5, false, false,
                false, false, false, RuleProfile.THIERCELIEUX, village);
        GameSession game = new GameSession(rules, 9065);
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
        game.start(composition, pinned, homes);
        return game;
    }

    private Participant player(GameSession game, int seat) { return game.participants().get(id(seat)); }

    private void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 8_000; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
    }

    private void turn(GameSession game, int night, NightTurn target) {
        until(game, current -> current.night() == night
                && current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == target);
    }

    private boolean act(GameSession game, int seat, ActionType action, UUID... targets) {
        return game.submit(id(seat), action, List.of(targets), game.token());
    }

    private void attack(GameSession game, int night, int victim) {
        turn(game, night, NightTurn.PACK);
        for (Participant wolf : game.alive().stream().filter(Participant::wolfAligned).toList()) {
            assertTrue(game.submit(wolf.id(), ActionType.PACK_VOTE, List.of(id(victim)), game.token()));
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

    @ParameterizedTest(name = "{0} supprimé par {1}")
    @MethodSource("copiedPowers")
    @DisplayName("INT-005/012 — les pouvoirs copiés jouables ne reviennent pas après suppression")
    void copiedPowersStaySuppressedWithoutErasingPersonalEffects(RoleId copied, Suppression source) {
        RoleId suppressor = source == Suppression.MOTHER ? RoleId.POWERFUL_WOLF_MOTHER : RoleId.ELDER;
        GameSession game = game(Map.of(1, RoleId.COMEDIAN, 2, suppressor,
                3, RoleId.CUPID, 8, RoleId.WEREWOLF), reserve(copied));
        turn(game, 1, NightTurn.COMEDIAN);
        assertTrue(game.chooseRole(id(1), copied, game.token()));
        if (copied == RoleId.WILD_CHILD) {
            turn(game, 1, NightTurn.WILD_CHILD);
            assertTrue(act(game, 1, ActionType.MODEL, id(12)));
        } else if (copied == RoleId.WOLF_DOG) {
            turn(game, 1, NightTurn.WOLF_DOG);
            assertTrue(act(game, 1, ActionType.WOLF_STAY));
        }
        turn(game, 1, NightTurn.CUPID);
        assertTrue(act(game, 3, ActionType.CUPID, id(1), id(11)));
        player(game, 1).charm();
        if (copied == RoleId.GUARD) {
            turn(game, 1, NightTurn.GUARD);
            assertTrue(act(game, 1, ActionType.PROTECT, id(10)));
        } else if (copied == RoleId.SEER) {
            turn(game, 1, NightTurn.SEER);
            assertTrue(act(game, 1, ActionType.INSPECT, id(8)));
        }
        attack(game, 1, 10);
        if (source == Suppression.MOTHER) {
            turn(game, 1, NightTurn.POWERFUL_WOLF_MOTHER);
            assertTrue(act(game, 2, ActionType.MOTHER_SUPPRESS, id(1)));
        } else {
            voteFor(game, 2);
            until(game, current -> !player(current, 2).alive());
        }

        assertEquals(RoleId.COMEDIAN, player(game, 1).initialRole());
        assertEquals(Camp.VILLAGE, player(game, 1).activeCamp());
        assertEquals(Set.of(id(11)), player(game, 1).lovers());
        assertEquals(Set.of(id(1)), player(game, 11).lovers());
        assertTrue(player(game, 1).charmed());
        if (source == Suppression.MOTHER) {
            assertEquals(RoleId.VILLAGER, player(game, 1).role());
            assertEquals(RoleId.VILLAGER, player(game, 1).powerRole());
        } else {
            assertEquals(RoleId.COMEDIAN, player(game, 1).role());
            assertFalse(player(game, 1).powersActive());
            assertNull(player(game, 1).powerRole());
        }
        if (copied == RoleId.SEER) {
            assertTrue(game.nightClues(id(1)).stream().anyMatch(clue -> "inspect".equals(clue.event().key())
                    && "WEREWOLF".equals(clue.event().values().get("role"))));
        }
        until(game, current -> {
            if (current.night() == 2 && current.phase() == GamePhase.NIGHT_ACTIONS) {
                assertFalse(current.pendingRoleChoice(id(1)));
                assertTrue(current.roleChoices(id(1)).isEmpty());
                assertTrue(current.availableActions(id(1)).isEmpty());
            }
            return current.night() == 2 && current.phase() == GamePhase.NIGHT_ACTIONS
                    && current.turn() == NightTurn.PACK;
        });
        assertTrue(player(game, 1).alive());
        assertTrue(player(game, 11).alive());
        if (copied == RoleId.GUARD) {
            assertTrue(player(game, 10).alive(), "La protection déjà posée survit à la suppression de sa source");
        }
        assertFalse(game.chooseRole(id(1), copied, game.token()));
    }

    @ParameterizedTest(name = "{0}, copié={1}")
    @MethodSource("queuedReactions")
    @DisplayName("INT-005/012 — l'Ancien empoisonné annule une réaction déjà en attente dans le même lot")
    void poisonedElderSuppressesOriginalAndCopiedReactionsAlreadyQueued(RoleId reaction, boolean copied) {
        GameSession game = game(Map.of(1, copied ? RoleId.COMEDIAN : reaction,
                        2, RoleId.WEREWOLF, 3, RoleId.WITCH, 4, RoleId.ELDER, 8, RoleId.WEREWOLF),
                copied ? reserve(reaction) : new RoleId[0]);
        if (copied) {
            turn(game, 1, NightTurn.COMEDIAN);
            assertTrue(game.chooseRole(id(1), reaction, game.token()));
        }
        attack(game, 1, 1);
        turn(game, 1, NightTurn.WITCH);
        assertTrue(act(game, 3, ActionType.POISON, id(4)));
        game.drainEvents();
        until(game, current -> current.phase() == GamePhase.DAWN);

        assertFalse(player(game, 1).alive());
        assertFalse(player(game, 4).alive());
        assertFalse(player(game, 1).powersActive());
        assertNull(player(game, 1).powerRole());
        assertFalse(player(game, 3).deathPotion());
        assertTrue(game.availableActions(id(1)).isEmpty());
        assertFalse(act(game, 1, ActionType.SHOOT, id(2)));
        assertFalse(act(game, 1, ActionType.ELECTORATE, id(2)));
        assertTrue(player(game, 2).alive());
        List<GameEvent> resolved = game.drainEvents();
        List<GameEvent> deaths = events(resolved, "death");
        assertEquals(id(1).toString(), deaths.getFirst().values().get("uuid"));
        assertEquals("PACK", deaths.getFirst().values().get("cause"));
        assertEquals(id(4).toString(), deaths.getLast().values().get("uuid"));
        assertEquals("POISON", deaths.getLast().values().get("cause"));
        assertEquals(1, events(resolved, "village-powers-lost").size());
        assertTrue(events(resolved, "hunter-turn").isEmpty());
        assertTrue(events(resolved, "scapegoat-turn").isEmpty());
    }

    @Test
    @DisplayName("INT-005 — le tir sur l'Ancien supprime le prêt vivant et empêche son renouvellement")
    void hunterShootingTheElderSuppressesTheSurvivingBorrower() {
        GameSession game = game(Map.of(1, RoleId.HUNTER, 2, RoleId.ELDER,
                3, RoleId.COMEDIAN, 8, RoleId.WEREWOLF), RoleId.SEER, RoleId.GUARD, RoleId.WITCH);
        turn(game, 1, NightTurn.COMEDIAN);
        assertTrue(game.chooseRole(id(3), RoleId.GUARD, game.token()));
        turn(game, 1, NightTurn.GUARD);
        assertTrue(act(game, 3, ActionType.PROTECT, id(10)));
        attack(game, 1, 1);
        until(game, current -> current.phase() == GamePhase.DEATH_RESOLUTION);
        assertEquals(Set.of(ActionType.SHOOT), game.availableActions(id(1)));
        game.drainEvents();

        assertTrue(act(game, 1, ActionType.SHOOT, id(2)));

        assertFalse(player(game, 2).alive());
        assertTrue(player(game, 3).alive());
        assertEquals(RoleId.COMEDIAN, player(game, 3).role());
        assertFalse(player(game, 3).powersActive());
        assertNull(player(game, 3).powerRole());
        List<GameEvent> resolved = game.drainEvents();
        assertEquals(1, events(resolved, "village-powers-lost").size());
        assertTrue(events(resolved, "death").stream().anyMatch(event -> id(2).toString().equals(event.values().get("uuid"))
                && "HUNTER".equals(event.values().get("cause"))));
        turn(game, 2, NightTurn.PACK);
        assertFalse(game.pendingRoleChoice(id(3)));
        assertTrue(game.availableActions(id(3)).isEmpty());
    }

    @Test
    @DisplayName("INT-005 — raser un Ancien infecté supprime les pouvoirs du Village et conserve l'infection")
    void barberKillingTheInfectedElderSuppressesTheBorrowerAndKeepsCampHistory() {
        GameSession game = game(Map.of(1, RoleId.COMEDIAN, 2, RoleId.ELDER,
                        3, RoleId.INFECTED_WOLF, 8, RoleId.WEREWOLF), true,
                Map.of(id(2), VillageBuilding.CONFESSOR, id(4), VillageBuilding.BARBER),
                RoleId.SEER, RoleId.GUARD, RoleId.HUNTER);
        turn(game, 1, NightTurn.COMEDIAN);
        assertTrue(game.chooseRole(id(1), RoleId.GUARD, game.token()));
        attack(game, 1, 2);
        turn(game, 1, NightTurn.INFECTED_WOLF);
        assertTrue(game.pass(id(3), game.token()));
        turn(game, 2, NightTurn.COMEDIAN);
        assertTrue(player(game, 2).alive());
        assertEquals(1, player(game, 2).resistedWolfAttacks());
        assertTrue(game.chooseRole(id(1), RoleId.GUARD, game.token()));
        attack(game, 2, 2);
        turn(game, 2, NightTurn.INFECTED_WOLF);
        assertTrue(act(game, 3, ActionType.INFECT));
        until(game, current -> current.night() == 2 && current.phase() == GamePhase.DAY_DISCUSSION);
        assertTrue(player(game, 2).infected());
        assertEquals(Camp.WOLVES, player(game, 2).activeCamp());
        assertEquals(RoleId.ELDER, player(game, 2).powerRole());
        assertTrue(game.availableActions(id(4)).contains(ActionType.SHAVE));
        game.drainEvents();

        assertTrue(act(game, 4, ActionType.SHAVE, id(2)));

        assertFalse(player(game, 2).alive());
        assertTrue(player(game, 2).infected());
        assertEquals(Camp.WOLVES, player(game, 2).activeCamp());
        assertEquals(RoleId.ELDER, player(game, 2).role());
        assertTrue(player(game, 1).alive());
        assertFalse(player(game, 1).powersActive());
        assertNull(player(game, 1).powerRole());
        List<GameEvent> resolved = game.drainEvents();
        assertEquals(1, events(resolved, "village-powers-lost").size());
        assertTrue(events(resolved, "death").stream().anyMatch(event -> id(2).toString().equals(event.values().get("uuid"))
                && "BARBER".equals(event.values().get("cause"))));
        assertTrue(player(game, 4).alive());
    }
}
