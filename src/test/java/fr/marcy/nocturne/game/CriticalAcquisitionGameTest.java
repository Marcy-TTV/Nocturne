package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.village.VillageBuilding;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.Camp;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/** Acquisitions and model changes depend on effective use and actual deaths. */
@Tag("critical-interactions")
class CriticalAcquisitionGameTest {
    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private GameSession game(Map<Integer, RoleId> seats, Map<Integer, VillageBuilding> homes,
                             RoleId... reserve) {
        GameRules rules = new GameRules(Map.of(), 6, 60, false, false,
                false, false, false, RuleProfile.THIERCELIEUX, !homes.isEmpty());
        GameSession game = new GameSession(rules, 9054);
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        Map<UUID, VillageBuilding> placements = new LinkedHashMap<>();
        for (int seat = 1; seat <= 12; seat++) {
            RoleId role = seats.getOrDefault(seat, RoleId.VILLAGER);
            assertTrue(game.join(id(seat), "Joueur" + seat));
            assertTrue(game.ready(id(seat), true));
            pinned.put(id(seat), role);
            composition.merge(role, 1, Integer::sum);
            if (homes.containsKey(seat)) placements.put(id(seat), homes.get(seat));
        }
        for (RoleId role : reserve) composition.merge(role, 1, Integer::sum);
        game.start(composition, pinned, placements);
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
        fail("Etape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
    }

    private void phase(GameSession game, GamePhase phase) {
        until(game, current -> current.phase() == phase);
    }

    private void turn(GameSession game, int night, NightTurn turn) {
        until(game, current -> current.night() == night
                && current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == turn);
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

    private List<GameEvent> events(List<GameEvent> source, String key) {
        return source.stream().filter(event -> key.equals(event.key())).toList();
    }

    private long deaths(List<GameEvent> source, int seat) {
        return source.stream().filter(event -> "death".equals(event.key())
                && id(seat).toString().equals(event.values().get("uuid"))).count();
    }

    @Test
    @DisplayName("INT-021 - La Servante herite seulement des cartes restantes du Comedien")
    void servantAcquiringTheComedianCannotRestoreReserveCardsConsumedBeforeTheInheritance() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                        3, RoleId.COMEDIAN, 8, RoleId.WEREWOLF), Map.of(),
                RoleId.SEER, RoleId.GUARD, RoleId.HUNTER);
        turn(game, 1, NightTurn.COMEDIAN);
        assertEquals(Set.of(RoleId.SEER, RoleId.GUARD, RoleId.HUNTER),
                Set.copyOf(game.roleChoices(id(3))));
        assertTrue(game.chooseRole(id(3), RoleId.SEER, game.token()));
        turn(game, 1, NightTurn.SEER);
        assertTrue(act(game, 3, ActionType.INSPECT, id(2)));

        turn(game, 2, NightTurn.COMEDIAN);
        assertEquals(Set.of(RoleId.GUARD, RoleId.HUNTER), Set.copyOf(game.roleChoices(id(3))));
        assertTrue(game.chooseRole(id(3), RoleId.GUARD, game.token()));
        turn(game, 2, NightTurn.GUARD);
        assertTrue(act(game, 3, ActionType.PROTECT, id(4)));
        assertEquals(RoleId.GUARD, player(game, 3).powerRole());
        voteFor(game, 3);
        phase(game, GamePhase.SERVANT_CHOICE);
        game.drainEvents();
        assertTrue(act(game, 1, ActionType.SERVE));
        assertEquals(RoleId.DEVOTED_SERVANT, player(game, 1).initialRole());
        assertEquals(RoleId.COMEDIAN, player(game, 1).role());
        assertEquals(RoleId.COMEDIAN, player(game, 1).powerRole());
        assertFalse(player(game, 3).alive());

        turn(game, 3, NightTurn.COMEDIAN);
        assertEquals(List.of(RoleId.HUNTER), game.roleChoices(id(1)));
        assertTrue(game.roleChoices(id(3)).isEmpty());
        assertTrue(game.roleChoices(id(4)).isEmpty());
        assertFalse(game.chooseRole(id(1), RoleId.SEER, game.token()));
        assertFalse(game.chooseRole(id(1), RoleId.GUARD, game.token()));
        assertTrue(game.chooseRole(id(1), RoleId.HUNTER, game.token()));
        assertEquals(RoleId.COMEDIAN, player(game, 1).role());
        assertEquals(RoleId.HUNTER, player(game, 1).powerRole());

        List<GameEvent> inherited = game.drainEvents();
        assertTrue(events(inherited, "comedian-reserve-public").isEmpty());
        assertEquals(1, events(inherited, "comedian-reserve").size());
        GameEvent reserve = events(inherited, "comedian-reserve").getFirst();
        assertEquals(id(1), reserve.recipient());
        assertEquals(RoleId.HUNTER.name(), reserve.values().get("cards"));
        assertEquals(1, events(inherited, "comedian-power").size());
        assertEquals(id(1), events(inherited, "comedian-power").getFirst().recipient());
        assertEquals(RoleId.HUNTER.name(), events(inherited, "comedian-power").getFirst().values().get("role"));
        assertEquals(1, events(inherited, "servant-role").size());
        assertEquals(id(1), events(inherited, "servant-role").getFirst().recipient());
        assertEquals(RoleId.COMEDIAN.name(), events(inherited, "servant-role").getFirst().values().get("role"));
        assertEquals(1, deaths(inherited, 3));
    }

    @Test
    @DisplayName("INT-024 - Le modele gracie ne transforme pas l'Enfant Sauvage avant sa mort reelle")
    void pardoningTheWildChildModelPreservesTheOriginalModelAndRejectsLateReplacement() {
        GameSession game = game(Map.of(1, RoleId.WILD_CHILD, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                Map.of(3, VillageBuilding.CASTELLAN, 4, VillageBuilding.FARM_1));
        turn(game, 1, NightTurn.WILD_CHILD);
        ActionToken initialChoice = game.token();
        assertTrue(game.submit(id(1), ActionType.MODEL, List.of(id(4)), initialChoice));
        voteFor(game, 4);
        phase(game, GamePhase.VILLAGE_VERDICT);
        assertTrue(player(game, 4).alive());
        assertEquals(Camp.VILLAGE, player(game, 1).activeCamp());
        assertFalse(player(game, 1).wolfAligned());
        assertFalse(game.submit(id(1), ActionType.MODEL, List.of(id(5)), initialChoice));
        assertFalse(act(game, 1, ActionType.MODEL, id(5)));
        assertTrue(act(game, 4, ActionType.REQUEST_PARDON));
        assertTrue(act(game, 3, ActionType.PARDON));
        assertTrue(player(game, 4).alive());
        assertEquals(Camp.VILLAGE, player(game, 1).activeCamp());
        assertFalse(player(game, 1).wolfAligned());
        assertEquals(RoleId.WILD_CHILD, player(game, 1).role());
        List<GameEvent> pardoned = game.drainEvents();
        assertEquals(1, events(pardoned, "village-pardoned").size());
        assertEquals(0, deaths(pardoned, 4));
        assertTrue(events(pardoned, "wild-child-converted").isEmpty());
        assertEquals(1, events(pardoned, "wild-child-model").size());
        assertEquals(id(1), events(pardoned, "wild-child-model").getFirst().recipient());
        assertEquals("Joueur4", events(pardoned, "wild-child-model").getFirst().values().get("player"));

        turn(game, 2, NightTurn.PACK);
        assertFalse(game.availableActions(id(1)).contains(ActionType.MODEL));
        assertFalse(game.availableActions(id(1)).contains(ActionType.PACK_VOTE));
        assertTrue(game.eligibleTargets(id(2), ActionType.PACK_VOTE).contains(id(1)));
        assertTrue(game.eligibleTargets(id(8), ActionType.PACK_VOTE).contains(id(1)));
        assertFalse(game.submit(id(1), ActionType.MODEL, List.of(id(5)), initialChoice));
        assertFalse(act(game, 1, ActionType.MODEL, id(5)));
        for (Participant wolf : game.alive().stream().filter(Participant::wolfAligned).toList()) {
            assertTrue(game.submit(wolf.id(), ActionType.PACK_VOTE, List.of(id(4)), game.token()));
        }
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 4).alive());
        assertTrue(player(game, 5).alive());
        assertEquals(RoleId.WILD_CHILD, player(game, 1).initialRole());
        assertEquals(RoleId.WILD_CHILD, player(game, 1).role());
        assertEquals(Camp.WOLVES, player(game, 1).activeCamp());
        assertTrue(player(game, 1).wolfAligned());
        List<GameEvent> converted = game.drainEvents();
        assertEquals(1, deaths(converted, 4));
        assertEquals(1, events(converted, "wild-child-converted").size());
        assertEquals(id(1), events(converted, "wild-child-converted").getFirst().recipient());
        assertTrue(events(converted, "wild-child-model").isEmpty());
    }

    @ParameterizedTest(name = "INT-018 - succession distincte, Capitaine initial siege {0}")
    @ValueSource(ints = {1, 4})
    void servantAcquisitionNeverCopiesTheCaptainOfficeAndResolvesTheOriginalHoldersSuccession(int captain) {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                4, RoleId.SEER, 8, RoleId.WEREWOLF), Map.of());
        phase(game, GamePhase.MAYOR_ELECTION);
        for (Participant voter : game.alive()) {
            assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(captain)), game.token()));
        }
        phase(game, GamePhase.DAY_VOTE);
        assertEquals(id(captain), game.mayor());
        voteFor(game, 4);
        phase(game, GamePhase.SERVANT_CHOICE);
        game.drainEvents();
        assertTrue(act(game, 1, ActionType.SERVE));
        assertEquals(RoleId.SEER, player(game, 1).role());
        assertTrue(player(game, 1).alive());
        assertFalse(player(game, 4).alive());
        assertNull(game.mayor());
        assertEquals(GamePhase.DEATH_RESOLUTION, game.phase());
        assertEquals(Set.of(ActionType.SUCCESSOR), game.availableActions(id(captain)));
        assertFalse(game.availableActions(id(captain == 1 ? 4 : 1)).contains(ActionType.SUCCESSOR));
        ActionToken succession = game.token();
        assertTrue(game.submit(id(captain), ActionType.SUCCESSOR, List.of(id(5)), succession));
        assertEquals(id(5), game.mayor());
        assertFalse(game.submit(id(captain), ActionType.SUCCESSOR, List.of(id(6)), succession));
        List<GameEvent> resolved = game.drainEvents();
        assertEquals(1, events(resolved, "successor-turn").size());
        assertEquals(id(captain), events(resolved, "successor-turn").getFirst().recipient());
        assertEquals(1, events(resolved, "mayor").size());
        assertEquals(1, deaths(resolved, 4));
        assertEquals(0, deaths(resolved, 1));
    }
}
