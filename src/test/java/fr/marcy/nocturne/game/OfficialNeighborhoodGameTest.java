package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class OfficialNeighborhoodGameTest {
    private static final RuleProfile PROFILE = RuleProfile.THIERCELIEUX;

    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private Map<RoleId, Integer> composition(int count, Map<Integer, RoleId> seats) {
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        for (int seat = 1; seat <= count; seat++) {
            composition.merge(seats.getOrDefault(seat, RoleId.VILLAGER), 1, Integer::sum);
        }
        return composition;
    }

    private GameSession game(int count, Map<Integer, RoleId> seats) {
        return game(count, seats, 60);
    }

    private GameSession game(int count, Map<Integer, RoleId> seats, int reconnectGraceSeconds) {
        GameRules rules = new GameRules(Map.of(), 6, reconnectGraceSeconds, false, false,
                false, false, false, PROFILE);
        GameSession game = new GameSession(rules, 9041);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (int seat = 1; seat <= count; seat++) {
            assertTrue(game.join(id(seat), "Joueur" + (seat - 1)));
            assertTrue(game.ready(id(seat), true));
            pinned.put(id(seat), seats.getOrDefault(seat, RoleId.VILLAGER));
        }
        game.start(composition(count, seats), pinned);
        return game;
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

    private boolean act(GameSession game, UUID actor, ActionType action, UUID... targets) {
        return game.submit(actor, action, List.of(targets), game.token());
    }

    private void attack(GameSession game, UUID target) {
        turn(game, NightTurn.PACK);
        for (Participant wolf : game.alive().stream().filter(player -> player.role().isWolf()).toList()) {
            assertTrue(act(game, wolf.id(), ActionType.PACK_VOTE, target));
        }
    }

    private void condemn(GameSession game, UUID target) {
        phase(game, GamePhase.DAY_VOTE);
        for (Participant voter : game.alive()) {
            if (game.availableActions(voter.id()).contains(ActionType.VOTE)) {
                assertTrue(act(game, voter.id(), ActionType.VOTE, target));
            }
        }
        until(game, current -> !current.participants().get(target).alive());
    }

    private List<GameEvent> events(List<GameEvent> events, String key) {
        return events.stream().filter(event -> event.key().equals(key)).toList();
    }

    private List<GameEvent> deaths(List<GameEvent> events, UUID player) {
        return events.stream().filter(event -> event.key().equals("death")
                && player.toString().equals(event.values().get("uuid"))).toList();
    }

    private String names(GameSession game, List<UUID> players) {
        return players.stream().map(player -> game.participants().get(player).name())
                .collect(Collectors.joining(", "));
    }

    private void secondNightStarts(GameSession game) {
        until(game, current -> current.night() == 2 && current.phase() == GamePhase.NIGHT_TRANSITION);
    }

    @Test void revealedVillagerIsPublicFromRoleRevealAndHasNoSecretAction() {
        GameSession game = game(10, Map.of(1, RoleId.REVEALED_VILLAGER,
                2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));

        assertEquals(GamePhase.ROLE_REVEAL, game.phase());
        List<GameEvent> reveals = events(game.drainEvents(), "revealed-villager");
        assertEquals(1, reveals.size());
        assertNull(reveals.getFirst().recipient());
        assertEquals(Map.of("player", "Joueur0"), reveals.getFirst().values());
        assertTrue(game.availableActions(id(1)).isEmpty());

        phase(game, GamePhase.DAY_VOTE);
        assertEquals(Set.of(ActionType.VOTE), game.availableActions(id(1)));
        assertTrue(events(game.drainEvents(), "revealed-villager").isEmpty());
    }

    @Test void sisterAndBrotherCardsRequireTheirExactGroupSizes() {
        RoleAssignmentService assignment = new RoleAssignmentService(PROFILE);
        for (int sisters : List.of(1, 3)) {
            assertFalse(assignment.validate(Map.of(RoleId.TWO_SISTERS, sisters,
                    RoleId.WEREWOLF, 2, RoleId.VILLAGER, 8 - sisters), 10, 6).isEmpty());
        }
        for (int brothers : List.of(1, 2, 4)) {
            assertFalse(assignment.validate(Map.of(RoleId.THREE_BROTHERS, brothers,
                    RoleId.WEREWOLF, 2, RoleId.VILLAGER, 8 - brothers), 10, 6).isEmpty());
        }
        assertTrue(assignment.validate(Map.of(RoleId.TWO_SISTERS, 2,
                RoleId.WEREWOLF, 2, RoleId.VILLAGER, 6), 10, 6).isEmpty());
        assertTrue(assignment.validate(Map.of(RoleId.THREE_BROTHERS, 3,
                RoleId.WEREWOLF, 2, RoleId.VILLAGER, 5), 10, 6).isEmpty());
    }

    private void assertPrivateFirstNightRecognition(RoleId role, List<Integer> memberSeats) {
        Map<Integer, RoleId> seats = new LinkedHashMap<>();
        seats.put(2, RoleId.WEREWOLF);
        seats.put(8, RoleId.WEREWOLF);
        memberSeats.forEach(seat -> seats.put(seat, role));
        GameSession game = game(10, seats);
        assertTrue(events(game.drainEvents(), "siblings").isEmpty());

        until(game, current -> current.night() == 1 && current.phase() == GamePhase.NIGHT_ACTIONS);
        List<GameEvent> recognitions = events(game.drainEvents(), "siblings");
        assertEquals(memberSeats.size(), recognitions.size());
        for (int seat : memberSeats) {
            List<GameEvent> privateEvents = recognitions.stream()
                    .filter(event -> id(seat).equals(event.recipient())).toList();
            assertEquals(1, privateEvents.size());
            List<UUID> otherMembers = memberSeats.stream().filter(other -> other != seat)
                    .map(this::id).toList();
            assertEquals(Map.of("members", names(game, otherMembers)), privateEvents.getFirst().values());
        }
        assertTrue(recognitions.stream().noneMatch(event -> event.recipient() == null));

        until(game, current -> current.night() == 2 && current.phase() == GamePhase.NIGHT_ACTIONS);
        assertTrue(events(game.drainEvents(), "siblings").isEmpty());
    }

    @Test void twoSistersRecognizeOnlyOneAnotherPrivatelyOnTheFirstNight() {
        assertPrivateFirstNightRecognition(RoleId.TWO_SISTERS, List.of(1, 4));
    }

    @Test void threeBrothersRecognizeExactlyTheOtherTwoPrivatelyOnTheFirstNight() {
        assertPrivateFirstNightRecognition(RoleId.THREE_BROTHERS, List.of(1, 4, 6));
    }

    @Test void foxCanInspectItsOwnTrioWithoutIdentifyingWhichNeighborIsAWolf() {
        GameSession game = game(10, Map.of(1, RoleId.FOX, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.FOX);
        List<UUID> expectedTrio = List.of(id(10), id(1), id(2));
        assertEquals(expectedTrio, game.foxTrio(id(1)));
        assertEquals(expectedTrio, game.foxTrio(id(1)));
        assertTrue(game.availableActions(id(1)).contains(ActionType.FOX_SNIFF));
        assertTrue(game.eligibleTargets(id(1), ActionType.FOX_SNIFF).contains(id(1)));
        game.drainEvents();

        assertTrue(act(game, id(1), ActionType.FOX_SNIFF, id(1)));

        List<GameEvent> results = events(game.drainEvents(), "fox-result");
        assertEquals(1, results.size());
        assertEquals(id(1), results.getFirst().recipient());
        assertEquals(Map.of("result", "oui", "players", names(game, expectedTrio)),
                results.getFirst().values());
        assertFalse(act(game, id(1), ActionType.FOX_SNIFF, id(1)));
        assertTrue(game.chronicle().stream().noneMatch(entry -> entry.key().contains("fox")));

        until(game, current -> current.night() == 2 && current.phase() == GamePhase.NIGHT_ACTIONS
                && current.turn() == NightTurn.FOX);
        assertTrue(game.availableActions(id(1)).contains(ActionType.FOX_SNIFF));
    }

    @Test void negativeFoxResultPermanentlyRemovesTheActionAndIsPrivate() {
        GameSession game = game(10, Map.of(1, RoleId.FOX, 4, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.FOX);
        game.drainEvents();

        assertTrue(act(game, id(1), ActionType.FOX_SNIFF, id(1)));

        List<GameEvent> results = events(game.drainEvents(), "fox-result");
        assertEquals(1, results.size());
        assertEquals(id(1), results.getFirst().recipient());
        assertEquals(Map.of("result", "non", "players", "Joueur9, Joueur0, Joueur1"),
                results.getFirst().values());
        until(game, current -> current.night() == 2 && current.phase() == GamePhase.DAWN);
        assertTrue(game.availableActions(id(1)).isEmpty());
        List<GameEvent> followingEvents = game.drainEvents();
        assertTrue(events(followingEvents, "fox-result").isEmpty());
        assertTrue(events(followingEvents, "phase").stream()
                .noneMatch(event -> NightTurn.FOX.name().equals(event.values().get("turn"))));
        assertTrue(game.nightClues(id(2)).stream().noneMatch(clue -> clue.event().key().equals("fox-result")));
    }

    @Test void foxMayPassWithoutReceivingAResultOrLosingItsNextNightAction() {
        GameSession game = game(10, Map.of(1, RoleId.FOX, 4, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.FOX);
        game.drainEvents();

        assertTrue(game.pass(id(1), game.token()));
        assertTrue(events(game.drainEvents(), "fox-result").isEmpty());

        until(game, current -> current.night() == 2 && current.phase() == GamePhase.NIGHT_ACTIONS
                && current.turn() == NightTurn.FOX);
        assertTrue(game.availableActions(id(1)).contains(ActionType.FOX_SNIFF));
    }

    @Test void foxTrioSkipsDeadSeatsAndRejectsADeadOrUnknownCenter() {
        GameSession game = game(10, Map.of(1, RoleId.FOX, 2, RoleId.WEREWOLF, 9, RoleId.WEREWOLF));
        attack(game, id(3));
        phase(game, GamePhase.DAWN);
        assertFalse(game.participants().get(id(3)).alive());

        until(game, current -> current.night() == 2 && current.phase() == GamePhase.NIGHT_ACTIONS
                && current.turn() == NightTurn.FOX);
        List<UUID> expected = List.of(id(2), id(4), id(5));
        assertEquals(expected, game.foxTrio(id(4)));
        assertTrue(game.foxTrio(id(3)).isEmpty());
        assertTrue(game.foxTrio(id(99)).isEmpty());
        assertFalse(game.eligibleTargets(id(1), ActionType.FOX_SNIFF).contains(id(3)));
        game.drainEvents();
        assertTrue(act(game, id(1), ActionType.FOX_SNIFF, id(4)));
        assertEquals(Map.of("result", "oui", "players", names(game, expected)),
                events(game.drainEvents(), "fox-result").getFirst().values());
    }

    @Test void foxMenusCannotActWhilePausedOrReuseThePrePauseToken() {
        GameSession game = game(10, Map.of(1, RoleId.FOX, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.FOX);
        ActionToken token = game.token();
        int remaining = game.remainingSeconds();
        assertTrue(game.pause());
        for (int tick = 0; tick < 200; tick++) game.tick();
        assertEquals(remaining, game.remainingSeconds());
        assertFalse(game.submit(id(1), ActionType.FOX_SNIFF, List.of(id(1)), token));
        assertTrue(game.resume());
        assertFalse(game.submit(id(1), ActionType.FOX_SNIFF, List.of(id(1)), token));
        assertTrue(act(game, id(1), ActionType.FOX_SNIFF, id(1)));
    }

    @Test void bearGrowlsForTheNewLivingNeighborWithoutPublishingAnyIdentity() {
        GameSession game = game(10, Map.of(1, RoleId.BEAR_TAMER,
                3, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        game.drainEvents();
        attack(game, id(2));
        phase(game, GamePhase.DAWN);

        List<GameEvent> growls = events(game.drainEvents(), "bear-growl");
        assertEquals(1, growls.size());
        assertNull(growls.getFirst().recipient());
        assertEquals(Map.of(), growls.getFirst().values());
    }

    @Test void bearEvaluatesNeighborsAfterTheWholeNightDeathBatch() {
        GameSession game = game(10, Map.of(1, RoleId.BEAR_TAMER, 2, RoleId.WEREWOLF,
                5, RoleId.WITCH, 8, RoleId.WEREWOLF));
        game.drainEvents();
        attack(game, id(10));
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, id(5), ActionType.POISON, id(2)));
        phase(game, GamePhase.DAWN);

        assertFalse(game.participants().get(id(10)).alive());
        assertFalse(game.participants().get(id(2)).alive());
        assertTrue(events(game.drainEvents(), "bear-growl").isEmpty());
    }

    @Test void deadBearTamerProducesNoMorningGrowl() {
        GameSession game = game(10, Map.of(1, RoleId.BEAR_TAMER,
                2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        game.drainEvents();
        attack(game, id(1));
        phase(game, GamePhase.DAWN);

        assertFalse(game.participants().get(id(1)).alive());
        assertTrue(events(game.drainEvents(), "bear-growl").isEmpty());
    }

    @Test void devouredKnightKillsTheFirstLeftWolfNextNightAndAnnouncesOnlyAtDawn() {
        GameSession game = game(10, Map.of(5, RoleId.RUSTY_SWORD_KNIGHT,
                2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        attack(game, id(5));
        phase(game, GamePhase.DAWN);
        assertFalse(game.participants().get(id(5)).alive());
        assertTrue(game.participants().get(id(2)).alive());
        int publicCountBeforeContamination = game.publicLivingCount();
        assertEquals(9, publicCountBeforeContamination);
        assertTrue(deaths(game.drainEvents(), id(2)).isEmpty());

        phase(game, GamePhase.DAY_DISCUSSION);
        assertTrue(game.pause());
        for (int tick = 0; tick < 500; tick++) game.tick();
        assertEquals(1, game.night());
        assertTrue(game.participants().get(id(2)).alive());
        assertTrue(game.resume());
        secondNightStarts(game);
        assertFalse(game.participants().get(id(2)).alive());
        assertTrue(game.publiclyAlive(id(2)));
        assertEquals(publicCountBeforeContamination, game.publicLivingCount());
        assertTrue(game.participants().get(id(8)).alive());
        assertTrue(deaths(game.drainEvents(), id(2)).isEmpty());

        phase(game, GamePhase.DAWN);
        assertFalse(game.publiclyAlive(id(2)));
        assertEquals(publicCountBeforeContamination - 1, game.publicLivingCount());
        List<GameEvent> delayedDeaths = deaths(game.drainEvents(), id(2));
        assertEquals(1, delayedDeaths.size());
        assertNull(delayedDeaths.getFirst().recipient());
        assertEquals("WEREWOLF", delayedDeaths.getFirst().values().get("role"));
        until(game, current -> current.night() == 3 && current.phase() == GamePhase.DAWN);
        assertTrue(deaths(game.drainEvents(), id(2)).isEmpty());
    }

    @Test void knightContaminationDoesNotTransferWhenTheMarkedWolfDiesDuringTheDay() {
        GameSession game = game(10, Map.of(5, RoleId.RUSTY_SWORD_KNIGHT,
                2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        attack(game, id(5));
        phase(game, GamePhase.DAWN);
        game.drainEvents();
        condemn(game, id(2));
        assertFalse(game.participants().get(id(2)).alive());
        until(game, current -> current.night() == 2 && current.phase() == GamePhase.DAWN);

        assertTrue(game.participants().get(id(8)).alive());
        List<GameEvent> announcements = game.drainEvents();
        assertEquals(1, deaths(announcements, id(2)).size());
        assertTrue(deaths(announcements, id(8)).isEmpty());
    }

    @Test void unrelatedNightAbandonCannotRevealRustDeathsOrOpenTheirHunterCaptainReactionsEarly() {
        GameSession game = game(10, Map.of(1, RoleId.CUPID, 3, RoleId.HUNTER,
                5, RoleId.RUSTY_SWORD_KNIGHT, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF), 5);
        turn(game, NightTurn.CUPID);
        assertTrue(act(game, id(1), ActionType.CUPID, id(2), id(3)));
        attack(game, id(5));
        phase(game, GamePhase.MAYOR_ELECTION);
        for (Participant voter : game.alive()) {
            assertTrue(act(game, voter.id(), ActionType.VOTE, id(3)));
        }
        phase(game, GamePhase.DAY_DISCUSSION);
        assertEquals(id(3), game.mayor());
        game.drainEvents();

        secondNightStarts(game);
        assertFalse(game.participants().get(id(2)).alive());
        assertFalse(game.participants().get(id(3)).alive());
        assertTrue(game.publiclyAlive(id(2)));
        assertTrue(game.publiclyAlive(id(3)));
        assertTrue(game.availableActions(id(3)).isEmpty());
        List<GameEvent> nightStart = game.drainEvents();
        assertTrue(deaths(nightStart, id(2)).isEmpty());
        assertTrue(deaths(nightStart, id(3)).isEmpty());
        assertTrue(events(nightStart, "hunter-turn").isEmpty());
        assertTrue(events(nightStart, "successor-turn").isEmpty());
        assertTrue(events(nightStart, "game-end").isEmpty());

        game.disconnect(id(8));
        for (int tick = 0; tick < 5; tick++) game.tick();

        assertFalse(game.participants().get(id(8)).alive());
        assertTrue(game.publiclyAlive(id(2)));
        assertTrue(game.publiclyAlive(id(3)));
        assertNull(game.result());
        assertNotEquals(GamePhase.DEATH_RESOLUTION, game.phase());
        assertTrue(game.availableActions(id(3)).isEmpty());
        List<GameEvent> abandonEvents = game.drainEvents();
        assertTrue(deaths(abandonEvents, id(2)).isEmpty());
        assertTrue(deaths(abandonEvents, id(3)).isEmpty());
        assertTrue(events(abandonEvents, "hunter-turn").isEmpty());
        assertTrue(events(abandonEvents, "successor-turn").isEmpty());
        assertTrue(events(abandonEvents, "game-end").isEmpty());

        until(game, current -> current.availableActions(id(3)).contains(ActionType.SHOOT)
                || current.phase() == GamePhase.GAME_END);
        assertEquals(2, game.night());
        assertEquals(GamePhase.DEATH_RESOLUTION, game.phase());
        assertEquals(Set.of(ActionType.SHOOT), game.availableActions(id(3)));
        assertFalse(game.publiclyAlive(id(2)));
        assertFalse(game.publiclyAlive(id(3)));
        List<GameEvent> dawnEvents = game.drainEvents();
        assertEquals(1, deaths(dawnEvents, id(2)).size());
        assertEquals(1, deaths(dawnEvents, id(3)).size());
        assertEquals(id(3), events(dawnEvents, "hunter-turn").getFirst().recipient());
        assertTrue(events(dawnEvents, "successor-turn").isEmpty());
        assertNull(game.result());

        assertTrue(game.pass(id(3), game.token()));
        assertEquals(Set.of(ActionType.SUCCESSOR), game.availableActions(id(3)));
        assertTrue(act(game, id(3), ActionType.SUCCESSOR, id(1)));
        assertEquals(id(1), game.mayor());
        assertEquals(GameResult.Outcome.VILLAGE, game.result().outcome());
    }

    @Test void poisonedKnightDoesNotContaminateAnyWolf() {
        GameSession game = game(10, Map.of(1, RoleId.WITCH, 5, RoleId.RUSTY_SWORD_KNIGHT,
                2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, id(1), ActionType.POISON, id(5)));
        phase(game, GamePhase.DAWN);
        assertFalse(game.participants().get(id(5)).alive());
        game.drainEvents();
        until(game, current -> current.night() == 2 && current.phase() == GamePhase.DAWN);

        assertTrue(game.participants().get(id(2)).alive());
        assertTrue(game.participants().get(id(8)).alive());
        assertTrue(deaths(game.drainEvents(), id(2)).isEmpty());
    }

    @Test void existingKnightContaminationSurvivesTheEldersLaterLossOfVillagePowers() {
        GameSession game = game(12, Map.of(5, RoleId.RUSTY_SWORD_KNIGHT,
                6, RoleId.ELDER, 2, RoleId.WEREWOLF, 10, RoleId.WEREWOLF));
        attack(game, id(5));
        phase(game, GamePhase.DAWN);
        condemn(game, id(6));
        assertFalse(game.participants().get(id(5)).powersActive());
        secondNightStarts(game);

        assertFalse(game.participants().get(id(2)).alive());
        assertTrue(game.participants().get(id(10)).alive());
    }

    @Test void classicProfileStillRejectsAllSixOfficialNeighborhoodRoles() {
        RoleAssignmentService classic = new RoleAssignmentService(RuleProfile.CLASSIC);
        for (RoleId role : List.of(RoleId.REVEALED_VILLAGER, RoleId.TWO_SISTERS,
                RoleId.THREE_BROTHERS, RoleId.FOX, RoleId.BEAR_TAMER, RoleId.RUSTY_SWORD_KNIGHT)) {
            int count = role == RoleId.TWO_SISTERS ? 2 : role == RoleId.THREE_BROTHERS ? 3 : 1;
            assertTrue(classic.validate(Map.of(role, count, RoleId.WEREWOLF, 2,
                    RoleId.VILLAGER, 8 - count), 10, 6).stream()
                    .anyMatch(error -> error.contains("Thiercelieux")), role.name());
        }
    }
}
