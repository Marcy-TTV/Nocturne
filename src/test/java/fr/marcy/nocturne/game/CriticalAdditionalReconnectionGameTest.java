package fr.marcy.nocturne.game;

import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.Camp;
import fr.marcy.nocturne.role.RoleId;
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

/** INT-050: reconnect through borrowed powers, spent charges and persistent choices. */
@Tag("critical-interactions")
class CriticalAdditionalReconnectionGameTest {
    private UUID id(int seat) { return new UUID(0, seat); }

    private GameSession game(Map<Integer, RoleId> seats, RoleId... reserve) {
        GameSession game = new GameSession(new GameRules(Map.of(), 6, 60, false, false,
                false, false, false, RuleProfile.THIERCELIEUX), 9059);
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

    private Participant player(GameSession game, int seat) { return game.participants().get(id(seat)); }

    private void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 8_000; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn() + " / " + game.night());
    }

    private void turn(GameSession game, int night, NightTurn turn) {
        until(game, current -> current.night() == night
                && current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == turn);
    }

    private boolean act(GameSession game, int seat, ActionType action, int... targets) {
        return game.submit(id(seat), action,
                java.util.Arrays.stream(targets).mapToObj(this::id).toList(), game.token());
    }

    private void reconnect(GameSession game, int seat) {
        Participant before = player(game, seat);
        ActionToken token = game.token();
        game.disconnect(id(seat));
        assertTrue(game.availableActions(id(seat)).isEmpty());
        assertTrue(game.join(id(seat), "Joueur" + seat));
        assertSame(before, player(game, seat));
        assertEquals(token, game.token());
    }

    private void voteFor(GameSession game, int target) {
        assertEquals(GamePhase.DAY_VOTE, game.phase());
        for (Participant voter : game.alive()) {
            if (game.availableActions(voter.id()).contains(ActionType.VOTE)) {
                assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(target)), game.token()));
            }
        }
    }

    @Test void reconnectingComedianPreservesItsLoanThroughPauseAndDoesNotRestoreTheConsumedCard() {
        GameSession game = game(Map.of(1, RoleId.COMEDIAN, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                RoleId.SEER, RoleId.GUARD, RoleId.HUNTER);
        turn(game, 1, NightTurn.COMEDIAN);
        reconnect(game, 1);
        assertTrue(game.chooseRole(id(1), RoleId.SEER, game.token()));
        reconnect(game, 1);
        turn(game, 1, NightTurn.SEER);
        ActionToken beforePause = game.token();
        assertTrue(game.pause());
        for (int tick = 0; tick < 120; tick++) game.tick();
        reconnect(game, 1);
        assertTrue(game.resume());
        assertEquals(RoleId.COMEDIAN, player(game, 1).role());
        assertEquals(RoleId.SEER, player(game, 1).powerRole());
        assertFalse(game.submit(id(1), ActionType.INSPECT, List.of(id(2)), beforePause));
        assertTrue(act(game, 1, ActionType.INSPECT, 2));
        reconnect(game, 1);
        assertFalse(act(game, 1, ActionType.INSPECT, 8));
        assertEquals(1, game.nightClues(id(1)).stream()
                .filter(clue -> clue.event().key().equals("inspect")).count());
        assertTrue(game.nightClues(id(3)).stream().noneMatch(clue -> clue.event().key().equals("inspect")));
        turn(game, 2, NightTurn.COMEDIAN);
        reconnect(game, 1);
        assertEquals(RoleId.COMEDIAN, player(game, 1).powerRole());
        assertEquals(Set.of(RoleId.GUARD, RoleId.HUNTER), Set.copyOf(game.roleChoices(id(1))));
        assertFalse(game.chooseRole(id(1), RoleId.SEER, game.token()));
    }

    @Test void reconnectingFoxAfterANegativeResultCannotInspectAgainOnTheFollowingNight() {
        GameSession game = game(Map.of(1, RoleId.FOX, 4, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, 1, NightTurn.FOX);
        reconnect(game, 1);
        assertTrue(act(game, 1, ActionType.FOX_SNIFF, 1));
        reconnect(game, 1);
        assertFalse(player(game, 1).foxPowerAvailable());
        assertFalse(act(game, 1, ActionType.FOX_SNIFF, 4));
        assertEquals(1, game.nightClues(id(1)).stream()
                .filter(clue -> clue.event().key().equals("fox-result")).count());
        assertTrue(game.nightClues(id(3)).stream().noneMatch(clue -> clue.event().key().equals("fox-result")));
        until(game, current -> current.night() == 2 && current.phase() == GamePhase.DAWN);
        reconnect(game, 1);
        assertFalse(player(game, 1).foxPowerAvailable());
        assertFalse(act(game, 1, ActionType.FOX_SNIFF, 4));
    }

    @Test void reconnectingJudgeKeepsItsPendingSecondVoteWithoutRearmingItsSignal() {
        GameSession game = game(Map.of(1, RoleId.STUTTERING_JUDGE, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        until(game, current -> current.phase() == GamePhase.DAY_VOTE);
        assertTrue(act(game, 1, ActionType.SECOND_VOTE));
        ActionToken firstVote = game.token();
        reconnect(game, 1);
        assertFalse(player(game, 1).judgePowerAvailable());
        assertFalse(act(game, 1, ActionType.SECOND_VOTE));
        voteFor(game, 3);
        until(game, current -> !firstVote.equals(current.token()));
        assertEquals(GamePhase.DAY_VOTE, game.phase());
        reconnect(game, 1);
        assertFalse(game.submit(id(1), ActionType.VOTE, List.of(id(4)), firstVote));
        assertFalse(act(game, 1, ActionType.SECOND_VOTE));
        voteFor(game, 4);
        until(game, current -> current.night() == 2);
        assertFalse(player(game, 3).alive());
        assertFalse(player(game, 4).alive());
        assertEquals(1, game.drainEvents().stream()
                .filter(event -> event.key().equals("judge-second-vote")).count());
    }

    @Test void reconnectingWildChildRetainsItsModelAndConvertsOnlyAfterThatPersonsDeath() {
        GameSession game = game(Map.of(1, RoleId.WILD_CHILD, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, 1, NightTurn.WILD_CHILD);
        assertTrue(act(game, 1, ActionType.MODEL, 3));
        reconnect(game, 1);
        assertFalse(act(game, 1, ActionType.MODEL, 4));
        turn(game, 1, NightTurn.PACK);
        assertTrue(act(game, 2, ActionType.PACK_VOTE, 4));
        assertTrue(act(game, 8, ActionType.PACK_VOTE, 4));
        until(game, current -> current.phase() == GamePhase.DAWN);
        reconnect(game, 1);
        assertEquals(Camp.VILLAGE, player(game, 1).activeCamp());
        turn(game, 2, NightTurn.PACK);
        assertTrue(act(game, 2, ActionType.PACK_VOTE, 3));
        assertTrue(act(game, 8, ActionType.PACK_VOTE, 3));
        until(game, current -> current.phase() == GamePhase.DAWN);
        reconnect(game, 1);
        assertEquals(Camp.WOLVES, player(game, 1).activeCamp());
        turn(game, 3, NightTurn.PACK);
        assertTrue(game.availableActions(id(1)).contains(ActionType.PACK_VOTE));
        assertFalse(act(game, 1, ActionType.MODEL, 5));
        assertTrue(game.nightClues(id(5)).stream().noneMatch(clue ->
                Set.of("wild-child-model", "wild-child-converted").contains(clue.event().key())));
    }

    @Test void reconnectingWolfDogKeepsEitherDefinitiveCampAndCannotChooseAgain() {
        for (boolean joins : List.of(false, true)) {
            GameSession game = game(Map.of(1, RoleId.WOLF_DOG, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
            turn(game, 1, NightTurn.WOLF_DOG);
            reconnect(game, 1);
            assertTrue(act(game, 1, joins ? ActionType.WOLF_JOIN : ActionType.WOLF_STAY));
            reconnect(game, 1);
            assertFalse(act(game, 1, joins ? ActionType.WOLF_STAY : ActionType.WOLF_JOIN));
            turn(game, 2, NightTurn.PACK);
            reconnect(game, 1);
            assertEquals(joins ? Camp.WOLVES : Camp.VILLAGE, player(game, 1).activeCamp());
            assertEquals(joins, game.availableActions(id(1)).contains(ActionType.PACK_VOTE));
            assertFalse(act(game, 1, ActionType.WOLF_JOIN));
            assertFalse(act(game, 1, ActionType.WOLF_STAY));
            assertTrue(game.nightClues(id(3)).stream().noneMatch(clue -> clue.event().key().equals("wolf-dog-camp")));
        }
    }

    @Test void reconnectingFlutePlayerAndCharmedPlayersKeepsRecognitionWithoutAnotherSameNightCharm() {
        GameSession game = game(Map.of(1, RoleId.FLUTE_PLAYER, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, 1, NightTurn.FLUTE_PLAYER);
        assertTrue(act(game, 1, ActionType.CHARM, 3, 4));
        reconnect(game, 1);
        reconnect(game, 3);
        reconnect(game, 4);
        assertTrue(player(game, 3).charmed());
        assertTrue(player(game, 4).charmed());
        assertFalse(act(game, 1, ActionType.CHARM, 5));
        assertTrue(game.nightClues(id(3)).stream().anyMatch(clue -> clue.event().key().equals("charmed-members")));
        assertTrue(game.nightClues(id(5)).stream().noneMatch(clue ->
                Set.of("flute-charmed", "charmed-members").contains(clue.event().key())));
        turn(game, 2, NightTurn.FLUTE_PLAYER);
        reconnect(game, 1);
        assertFalse(game.eligibleTargets(id(1), ActionType.CHARM).contains(id(3)));
        assertFalse(act(game, 1, ActionType.CHARM, 3));
        assertTrue(act(game, 1, ActionType.CHARM, 5));
        assertTrue(player(game, 5).charmed());
        assertNull(game.result());
    }

    @Test void reconnectingSeerPreservesPrivateInspectionsWithoutRearmingTheSameNight() {
        GameSession game = game(Map.of(1, RoleId.SEER, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));

        turn(game, 1, NightTurn.SEER);
        reconnect(game, 1);
        assertTrue(game.availableActions(id(1)).contains(ActionType.INSPECT));
        assertTrue(act(game, 1, ActionType.INSPECT, 2));
        reconnect(game, 1);
        assertEquals(RoleId.SEER, player(game, 1).role());
        assertFalse(game.availableActions(id(1)).contains(ActionType.INSPECT));
        assertFalse(act(game, 1, ActionType.INSPECT, 8));

        var firstInspection = game.nightClues(id(1)).stream()
                .filter(clue -> clue.event().key().equals("inspect")).toList();
        assertEquals(1, firstInspection.size());
        assertEquals("Joueur2", firstInspection.getFirst().event().values().get("target"));
        assertEquals(RoleId.WEREWOLF.name(), firstInspection.getFirst().event().values().get("role"));
        assertTrue(game.nightClues(id(3)).stream()
                .noneMatch(clue -> clue.event().key().equals("inspect")));

        turn(game, 2, NightTurn.SEER);
        reconnect(game, 1);
        assertTrue(game.availableActions(id(1)).contains(ActionType.INSPECT));
        assertTrue(act(game, 1, ActionType.INSPECT, 8));
        reconnect(game, 1);
        assertFalse(game.availableActions(id(1)).contains(ActionType.INSPECT));
        assertFalse(act(game, 1, ActionType.INSPECT, 2));

        var inspections = game.nightClues(id(1)).stream()
                .filter(clue -> clue.event().key().equals("inspect")).toList();
        assertEquals(2, inspections.size());
        assertEquals("Joueur8", inspections.getFirst().event().values().get("target"));
        assertTrue(game.nightClues(id(3)).stream()
                .noneMatch(clue -> clue.event().key().equals("inspect")));
    }

    @Test void reconnectingPowerfulMotherKeepsBothCalendarWindowsWithoutReplayingEitherChoice() {
        GameSession game = game(Map.of(1, RoleId.POWERFUL_WOLF_MOTHER, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 4, RoleId.GUARD, 8, RoleId.WEREWOLF));

        turn(game, 1, NightTurn.POWERFUL_WOLF_MOTHER);
        reconnect(game, 1);
        assertTrue(game.availableActions(id(1)).contains(ActionType.MOTHER_SUPPRESS));
        assertTrue(act(game, 1, ActionType.MOTHER_SUPPRESS, 3));
        assertEquals(RoleId.VILLAGER, player(game, 3).role());
        assertEquals(RoleId.SEER, player(game, 3).initialRole());

        reconnect(game, 1);
        reconnect(game, 3);
        assertFalse(game.availableActions(id(1)).contains(ActionType.MOTHER_SUPPRESS));
        assertFalse(act(game, 1, ActionType.MOTHER_SUPPRESS, 4));
        assertTrue(game.nightClues(id(1)).stream().anyMatch(clue ->
                clue.event().key().equals("mother-choice")
                        && clue.event().values().get("player").equals("Joueur3")));
        assertTrue(game.nightClues(id(3)).stream().anyMatch(clue ->
                clue.event().key().equals("mother-targeted")));
        assertTrue(game.nightClues(id(5)).stream().noneMatch(clue ->
                Set.of("mother-choice", "mother-targeted").contains(clue.event().key())));

        turn(game, 2, NightTurn.POWERFUL_WOLF_MOTHER);
        reconnect(game, 1);
        assertTrue(game.availableActions(id(1)).contains(ActionType.MOTHER_SUPPRESS));
        assertTrue(act(game, 1, ActionType.MOTHER_SUPPRESS, 4));
        assertEquals(RoleId.VILLAGER, player(game, 4).role());
        reconnect(game, 1);
        assertFalse(game.availableActions(id(1)).contains(ActionType.MOTHER_SUPPRESS));
        assertFalse(act(game, 1, ActionType.MOTHER_SUPPRESS, 5));
        assertTrue(game.nightClues(id(4)).stream().anyMatch(clue ->
                clue.event().key().equals("mother-targeted")));

        until(game, current -> current.night() == 3 && current.phase() == GamePhase.DAWN);
        reconnect(game, 1);
        assertFalse(game.availableActions(id(1)).contains(ActionType.MOTHER_SUPPRESS));
        assertEquals(2, game.nightClues(id(1)).stream()
                .filter(clue -> clue.event().key().equals("mother-choice")).count());
    }

    @Test void reconnectingSeerBeforeAndAfterInspectionKeepsOnePrivateResult() {
        GameSession game = game(Map.of(1, RoleId.SEER, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, 1, NightTurn.SEER);

        reconnect(game, 1);
        assertTrue(act(game, 1, ActionType.INSPECT, 2));
        var result = game.nightClues(id(1)).stream()
                .filter(clue -> clue.event().key().equals("inspect")).toList();
        assertEquals(1, result.size());
        assertEquals(id(1), result.getFirst().event().recipient());
        assertEquals("WEREWOLF", result.getFirst().event().values().get("role"));

        reconnect(game, 1);
        reconnect(game, 1);
        assertFalse(act(game, 1, ActionType.INSPECT, 8));
        assertEquals(1, game.nightClues(id(1)).stream()
                .filter(clue -> clue.event().key().equals("inspect")).count());
        for (int observer : List.of(2, 3, 8, 12)) {
            assertTrue(game.nightClues(id(observer)).stream()
                    .noneMatch(clue -> clue.event().key().equals("inspect")));
        }
        assertTrue(game.drainEvents().stream()
                .filter(event -> event.key().equals("inspect"))
                .allMatch(event -> id(1).equals(event.recipient())));
    }
}
