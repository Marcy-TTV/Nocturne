package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.Camp;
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

class SolitaryGameTest {
    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private GameSession game(Map<Integer, RoleId> seats) {
        return game(10, seats);
    }

    private GameSession game(int size, Map<Integer, RoleId> seats) {
        GameRules rules = new GameRules(Map.of(), 6, 60, false, false,
                false, false, false, RuleProfile.THIERCELIEUX);
        GameSession game = new GameSession(rules, 9041);
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (int seat = 1; seat <= size; seat++) {
            RoleId role = seats.getOrDefault(seat, RoleId.VILLAGER);
            assertTrue(game.join(id(seat), "Joueur" + (seat - 1)));
            assertTrue(game.ready(id(seat), true));
            pinned.put(id(seat), role);
            composition.merge(role, 1, Integer::sum);
        }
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
        fail("Etape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
    }

    private void phase(GameSession game, GamePhase phase) {
        until(game, current -> current.phase() == phase);
    }

    private void turn(GameSession game, NightTurn turn) {
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == turn);
    }

    private void turn(GameSession game, int night, NightTurn turn) {
        until(game, current -> current.night() == night
                && current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == turn);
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

    private void voteFor(GameSession game, UUID target) {
        phase(game, GamePhase.DAY_VOTE);
        for (Participant voter : game.alive()) {
            if (game.availableActions(voter.id()).contains(ActionType.VOTE)) {
                assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(target), game.token()));
            }
        }
    }

    private void voteFor(GameSession game, int target) {
        voteFor(game, id(target));
    }

    private List<GameEvent> events(List<GameEvent> source, String key) {
        return source.stream().filter(event -> key.equals(event.key())).toList();
    }

    private void dawnWithoutBigBadWolf(GameSession game, int night) {
        until(game, current -> {
            assertFalse(current.night() == night && current.phase() == GamePhase.NIGHT_ACTIONS
                    && current.turn() == NightTurn.BIG_BAD_WOLF);
            return current.night() == night && current.phase() == GamePhase.DAWN;
        });
    }

    @Test void bigBadWolfActsOnceAfterThePackAndBothDistinctVictimsDieAtDawn() {
        GameSession game = game(Map.of(1, RoleId.BIG_BAD_WOLF, 2, RoleId.WEREWOLF));
        turn(game, NightTurn.PACK);
        assertFalse(act(game, 1, ActionType.BIG_BAD_WOLF, id(4)));
        attack(game, 3);
        turn(game, NightTurn.BIG_BAD_WOLF);
        assertEquals(Set.of(ActionType.BIG_BAD_WOLF), game.availableActions(id(1)));
        assertFalse(act(game, 2, ActionType.BIG_BAD_WOLF, id(4)));
        assertFalse(act(game, 1, ActionType.BIG_BAD_WOLF));
        assertFalse(act(game, 1, ActionType.BIG_BAD_WOLF, id(4), id(5)));
        assertFalse(act(game, 1, ActionType.BIG_BAD_WOLF, id(99)));
        ActionToken token = game.token();
        assertTrue(game.submit(id(1), ActionType.BIG_BAD_WOLF, List.of(id(4)), token));
        assertFalse(game.submit(id(1), ActionType.BIG_BAD_WOLF, List.of(id(5)), token));
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 3).alive());
        assertFalse(player(game, 4).alive());
        assertTrue(player(game, 5).alive());
    }

    @Test void ordinaryVillageDeathsDoNotRemoveTheBigBadWolfsNextAttack() {
        GameSession game = game(Map.of(1, RoleId.BIG_BAD_WOLF, 2, RoleId.WEREWOLF));
        attack(game, 3);
        turn(game, NightTurn.BIG_BAD_WOLF);
        assertTrue(game.pass(id(1), game.token()));
        turn(game, 2, NightTurn.BIG_BAD_WOLF);
        assertTrue(game.availableActions(id(1)).contains(ActionType.BIG_BAD_WOLF));
        assertTrue(act(game, 1, ActionType.BIG_BAD_WOLF, id(4)));
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 4).alive());
    }

    @Test void aDeadOrdinaryWhiteOrInfectedWolfPermanentlyStopsTheExtraAttack() {
        for (RoleId victimRole : List.of(RoleId.WEREWOLF, RoleId.WHITE_WOLF, RoleId.INFECTED_WOLF)) {
            GameSession game = game(Map.of(1, RoleId.BIG_BAD_WOLF, 2, victimRole, 8, RoleId.WEREWOLF));
            voteFor(game, 2);
            until(game, current -> !player(current, 2).alive());
            dawnWithoutBigBadWolf(game, 2);
            dawnWithoutBigBadWolf(game, 3);
        }
    }

    @Test void aDeadWildChildStopsTheExtraAttackEvenWithoutHavingJoinedThePack() {
        GameSession game = game(Map.of(1, RoleId.BIG_BAD_WOLF, 2, RoleId.WEREWOLF, 3, RoleId.WILD_CHILD));
        turn(game, NightTurn.WILD_CHILD);
        assertTrue(act(game, 3, ActionType.MODEL, id(9)));
        assertEquals(Camp.VILLAGE, player(game, 3).activeCamp());
        attack(game, 3);
        turn(game, NightTurn.BIG_BAD_WOLF);
        assertTrue(game.pass(id(1), game.token()));
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 3).alive());
        assertFalse(player(game, 3).wolfAligned());
        dawnWithoutBigBadWolf(game, 2);
    }

    @Test void aDeadWolfDogStopsTheExtraAttackEvenAfterChoosingTheVillage() {
        GameSession game = game(Map.of(1, RoleId.BIG_BAD_WOLF, 2, RoleId.WEREWOLF, 3, RoleId.WOLF_DOG));
        turn(game, NightTurn.WOLF_DOG);
        assertTrue(act(game, 3, ActionType.WOLF_STAY));
        attack(game, 3);
        turn(game, NightTurn.BIG_BAD_WOLF);
        assertTrue(game.pass(id(1), game.token()));
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 3).alive());
        assertFalse(player(game, 3).wolfAligned());
        dawnWithoutBigBadWolf(game, 2);
    }

    @Test void flutePlayerChoosesOneOrTwoDistinctOtherUncharmedLivingPlayersOncePerNight() {
        GameSession game = game(Map.of(1, RoleId.FLUTE_PLAYER, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.FLUTE_PLAYER);
        assertEquals(Set.of(ActionType.CHARM), game.availableActions(id(1)));
        assertFalse(game.eligibleTargets(id(1), ActionType.CHARM).contains(id(1)));
        assertFalse(act(game, 1, ActionType.CHARM));
        assertFalse(act(game, 1, ActionType.CHARM, id(1)));
        assertFalse(act(game, 1, ActionType.CHARM, id(3), id(3)));
        assertFalse(act(game, 1, ActionType.CHARM, id(3), id(4), id(5)));
        assertFalse(act(game, 1, ActionType.CHARM, id(99)));
        assertFalse(act(game, 3, ActionType.CHARM, id(4)));
        ActionToken token = game.token();
        assertTrue(game.submit(id(1), ActionType.CHARM, List.of(id(3), id(4)), token));
        assertFalse(game.submit(id(1), ActionType.CHARM, List.of(id(5)), token));
        assertTrue(player(game, 3).charmed());
        assertTrue(player(game, 4).charmed());
        turn(game, 2, NightTurn.FLUTE_PLAYER);
        assertFalse(game.eligibleTargets(id(1), ActionType.CHARM).contains(id(3)));
        assertFalse(act(game, 1, ActionType.CHARM, id(3)));
        assertTrue(act(game, 1, ActionType.CHARM, id(5)));
    }

    @Test void charmRecognitionIsPrivateAndNeverIdentifiesTheFlutePlayerToItsVictims() {
        GameSession game = game(Map.of(1, RoleId.FLUTE_PLAYER, 2, RoleId.WEREWOLF));
        turn(game, NightTurn.FLUTE_PLAYER);
        game.drainEvents();
        assertTrue(act(game, 1, ActionType.CHARM, id(3), id(4)));
        List<GameEvent> accepted = game.drainEvents();
        List<GameEvent> result = events(accepted, "flute-charmed");
        assertEquals(1, result.size());
        assertEquals(id(1), result.getFirst().recipient());
        List<GameEvent> recognition = events(accepted, "charmed-members");
        assertEquals(Set.of(id(3), id(4)), recognition.stream().map(GameEvent::recipient).collect(Collectors.toSet()));
        assertTrue(recognition.stream().noneMatch(event -> event.values().values().stream()
                .anyMatch(value -> value.contains("Joueur0") || value.contains("FLUTE_PLAYER"))));
        assertTrue(accepted.stream().filter(event -> event.key().contains("charm")
                || event.key().contains("flute")).allMatch(event -> event.recipient() != null));
        assertTrue(game.nightClues(id(5)).stream().noneMatch(clue -> Set.of("flute-charmed", "charmed-members")
                .contains(clue.event().key())));
    }

    @Test void charmKeepsTheVictimsPowerAndDoesNotSpreadToItsLover() {
        GameSession game = game(Map.of(1, RoleId.FLUTE_PLAYER, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 4, RoleId.CUPID));
        turn(game, NightTurn.CUPID);
        assertTrue(act(game, 4, ActionType.CUPID, id(3), id(5)));
        turn(game, NightTurn.FLUTE_PLAYER);
        assertTrue(act(game, 1, ActionType.CHARM, id(3)));
        assertTrue(player(game, 3).charmed());
        assertFalse(player(game, 5).charmed());
        turn(game, 2, NightTurn.SEER);
        assertTrue(act(game, 3, ActionType.INSPECT, id(2)));
        assertEquals(RoleId.SEER, player(game, 3).powerRole());
    }

    @Test void flutePlayerWinsWhenEveryOtherSurvivorHasBeenCharmed() {
        GameSession game = game(6, Map.of(1, RoleId.FLUTE_PLAYER, 2, RoleId.WEREWOLF));
        turn(game, NightTurn.FLUTE_PLAYER);
        assertTrue(act(game, 1, ActionType.CHARM, id(2), id(3)));
        turn(game, 2, NightTurn.FLUTE_PLAYER);
        assertTrue(act(game, 1, ActionType.CHARM, id(4), id(5)));
        assertNull(game.result());
        turn(game, 3, NightTurn.FLUTE_PLAYER);
        assertTrue(act(game, 1, ActionType.CHARM, id(6)));
        phase(game, GamePhase.GAME_END);
        assertEquals(GameResult.Outcome.FLUTE_PLAYER, game.result().outcome());
        assertEquals(Set.of(id(1)), game.result().winners());
    }

    @Test void flutePlayerAlsoWinsWhenTheLastUncharmedOtherPlayerDies() {
        GameSession game = game(6, Map.of(1, RoleId.FLUTE_PLAYER, 2, RoleId.WEREWOLF));
        turn(game, NightTurn.FLUTE_PLAYER);
        assertTrue(act(game, 1, ActionType.CHARM, id(2), id(3)));
        turn(game, 2, NightTurn.PACK);
        attack(game, 6);
        turn(game, NightTurn.FLUTE_PLAYER);
        assertTrue(player(game, 6).alive());
        assertTrue(act(game, 1, ActionType.CHARM, id(4), id(5)));
        phase(game, GamePhase.GAME_END);
        assertFalse(player(game, 6).alive());
        assertEquals(GameResult.Outcome.FLUTE_PLAYER, game.result().outcome());
        assertEquals(Set.of(id(1)), game.result().winners());
    }

    @Test void infectionTurnsTheFlutePlayerAndSectarianIntoOrdinaryWolvesWithoutTheirSoloPowers() {
        for (RoleId role : List.of(RoleId.FLUTE_PLAYER, RoleId.ABOMINABLE_SECTARIAN)) {
            GameSession game = game(Map.of(1, role, 2, RoleId.INFECTED_WOLF, 8, RoleId.WEREWOLF));
            int originalGroup = player(game, 1).sectarianGroup();
            attack(game, 1);
            turn(game, NightTurn.INFECTED_WOLF);
            assertTrue(act(game, 2, ActionType.INFECT));
            assertEquals(RoleId.WEREWOLF, player(game, 1).role());
            assertEquals(RoleId.WEREWOLF, player(game, 1).powerRole());
            assertTrue(player(game, 1).infected());
            assertTrue(player(game, 1).wolfAligned());
            assertEquals(originalGroup, player(game, 1).sectarianGroup());
            turn(game, 2, NightTurn.PACK);
            assertTrue(game.availableActions(id(1)).contains(ActionType.PACK_VOTE));
            assertFalse(game.availableActions(id(1)).contains(ActionType.CHARM));
            assertNull(game.result());
        }
    }

    @Test void judgeSignalsPrivatelyWithoutATargetDuringTheVoteAndSpendsItsOnlyCharge() {
        GameSession game = game(Map.of(1, RoleId.STUTTERING_JUDGE, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        assertFalse(act(game, 1, ActionType.SECOND_VOTE));
        phase(game, GamePhase.DAY_VOTE);
        assertTrue(game.availableActions(id(1)).containsAll(Set.of(ActionType.VOTE, ActionType.SECOND_VOTE)));
        assertTrue(game.eligibleTargets(id(1), ActionType.SECOND_VOTE).isEmpty());
        assertFalse(act(game, 3, ActionType.SECOND_VOTE));
        assertFalse(act(game, 1, ActionType.SECOND_VOTE, id(3)));
        game.drainEvents();
        ActionToken token = game.token();
        assertTrue(game.submit(id(1), ActionType.SECOND_VOTE, List.of(), token));
        assertFalse(player(game, 1).judgePowerAvailable());
        assertFalse(game.submit(id(1), ActionType.SECOND_VOTE, List.of(), token));
        assertTrue(game.availableActions(id(1)).contains(ActionType.VOTE));
        List<GameEvent> ready = events(game.drainEvents(), "judge-ready");
        assertEquals(1, ready.size());
        assertEquals(id(1), ready.getFirst().recipient());
    }

    @Test void judgeOpensASecondVoteWithANewTokenAndNoNewDiscussion() {
        GameSession game = game(Map.of(1, RoleId.STUTTERING_JUDGE, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        phase(game, GamePhase.DAY_VOTE);
        assertTrue(act(game, 1, ActionType.SECOND_VOTE));
        ActionToken firstVote = game.token();
        int night = game.night();
        voteFor(game, 3);
        game.drainEvents();
        until(game, current -> !firstVote.equals(current.token()));
        assertEquals(GamePhase.DAY_VOTE, game.phase());
        assertEquals(night, game.night());
        assertFalse(player(game, 3).alive());
        assertFalse(game.submit(id(1), ActionType.VOTE, List.of(id(4)), firstVote));
        assertFalse(act(game, 1, ActionType.SECOND_VOTE));
        List<GameEvent> second = game.drainEvents();
        assertEquals(1, events(second, "judge-second-vote").size());
        assertTrue(second.stream().noneMatch(event -> "DAY_DISCUSSION".equals(event.values().get("phase"))));
        voteFor(game, 4);
        until(game, current -> current.night() == night + 1);
        assertFalse(player(game, 4).alive());
        assertTrue(events(game.drainEvents(), "judge-second-vote").isEmpty());
    }

    @Test void judgesSecondVoteWaitsForTheServantsDecisionAndActualVerdict() {
        GameSession game = game(Map.of(1, RoleId.STUTTERING_JUDGE, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 4, RoleId.DEVOTED_SERVANT, 8, RoleId.WEREWOLF));
        phase(game, GamePhase.DAY_VOTE);
        assertTrue(act(game, 1, ActionType.SECOND_VOTE));
        voteFor(game, 3);
        game.drainEvents();
        phase(game, GamePhase.SERVANT_CHOICE);
        assertTrue(player(game, 3).alive());
        assertTrue(events(game.drainEvents(), "judge-second-vote").isEmpty());
        assertTrue(act(game, 4, ActionType.SERVE));
        assertFalse(player(game, 3).alive());
        assertEquals(RoleId.SEER, player(game, 4).role());
        assertEquals(GamePhase.DAY_VOTE, game.phase());
        assertEquals(1, events(game.drainEvents(), "judge-second-vote").size());
    }

    @Test void judgesSecondVoteWaitsForTheHuntersReaction() {
        GameSession game = game(Map.of(1, RoleId.STUTTERING_JUDGE, 2, RoleId.WEREWOLF,
                3, RoleId.HUNTER, 8, RoleId.WEREWOLF));
        phase(game, GamePhase.DAY_VOTE);
        assertTrue(act(game, 1, ActionType.SECOND_VOTE));
        voteFor(game, 3);
        game.drainEvents();
        phase(game, GamePhase.DEATH_RESOLUTION);
        assertTrue(game.availableActions(id(3)).contains(ActionType.SHOOT));
        assertTrue(events(game.drainEvents(), "judge-second-vote").isEmpty());
        assertTrue(act(game, 3, ActionType.SHOOT, id(4)));
        assertFalse(player(game, 4).alive());
        assertEquals(GamePhase.DAY_VOTE, game.phase());
        List<GameEvent> result = game.drainEvents();
        int secondVote = java.util.stream.IntStream.range(0, result.size())
                .filter(index -> result.get(index).key().equals("judge-second-vote")).findFirst().orElseThrow();
        int finalDeath = java.util.stream.IntStream.range(0, result.size())
                .filter(index -> result.get(index).key().equals("death")
                        && id(4).toString().equals(result.get(index).values().get("uuid")))
                .findFirst().orElseThrow();
        assertTrue(finalDeath < secondVote);
    }

    @Test void judgesSecondVoteStillRunsAfterTheIdiotsPardonAndExcludesItsBallot() {
        GameSession game = game(Map.of(1, RoleId.STUTTERING_JUDGE, 2, RoleId.WEREWOLF,
                3, RoleId.IDIOT, 8, RoleId.WEREWOLF));
        phase(game, GamePhase.DAY_VOTE);
        assertTrue(act(game, 1, ActionType.SECOND_VOTE));
        ActionToken firstVote = game.token();
        voteFor(game, 3);
        until(game, current -> !firstVote.equals(current.token()));
        assertEquals(GamePhase.DAY_VOTE, game.phase());
        assertTrue(player(game, 3).alive());
        assertTrue(player(game, 3).idiotRevealed());
        assertTrue(game.availableActions(id(3)).isEmpty());
        assertFalse(act(game, 3, ActionType.VOTE, id(2)));
    }

    @Test void victoryAfterTheFirstVerdictCancelsTheJudgesSecondVote() {
        GameSession game = game(6, Map.of(1, RoleId.STUTTERING_JUDGE, 2, RoleId.WEREWOLF));
        phase(game, GamePhase.DAY_VOTE);
        assertTrue(act(game, 1, ActionType.SECOND_VOTE));
        voteFor(game, 2);
        game.drainEvents();
        phase(game, GamePhase.GAME_END);
        assertEquals(GameResult.Outcome.VILLAGE, game.result().outcome());
        assertTrue(events(game.drainEvents(), "judge-second-vote").isEmpty());
    }

    @Test void angelStartsWithAPublicDiscussionAndVoteBeforeTheFirstNight() {
        GameSession game = game(Map.of(1, RoleId.ANGEL, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        game.drainEvents();
        phase(game, GamePhase.DAY_DISCUSSION);
        assertEquals(0, game.night());
        assertTrue(game.participants().values().stream().allMatch(Participant::alive));
        phase(game, GamePhase.DAY_VOTE);
        assertEquals(0, game.night());
        assertTrue(game.drainEvents().stream().noneMatch(event ->
                "NIGHT_TRANSITION".equals(event.values().get("phase"))
                        || "NIGHT_ACTIONS".equals(event.values().get("phase"))));
    }

    @Test void angelWinsIfCondemnedByTheOpeningVote() {
        GameSession game = game(Map.of(1, RoleId.ANGEL, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        voteFor(game, 1);
        phase(game, GamePhase.GAME_END);
        assertEquals(0, game.night());
        assertEquals(GameResult.Outcome.ANGEL, game.result().outcome());
        assertEquals(Set.of(id(1)), game.result().winners());
    }

    @Test void angelWinsIfKilledByThePackDuringTheFirstCycle() {
        GameSession game = game(Map.of(1, RoleId.ANGEL, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        voteFor(game, 3);
        attack(game, 1);
        phase(game, GamePhase.GAME_END);
        assertEquals(1, game.night());
        assertEquals(GameResult.Outcome.ANGEL, game.result().outcome());
        assertEquals(Set.of(id(1)), game.result().winners());
    }

    @Test void angelWinsIfPoisonedDuringTheFirstCycle() {
        GameSession game = game(Map.of(1, RoleId.ANGEL, 2, RoleId.WEREWOLF,
                4, RoleId.WITCH, 8, RoleId.WEREWOLF));
        voteFor(game, 3);
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, 4, ActionType.POISON, id(1)));
        phase(game, GamePhase.GAME_END);
        assertEquals(GameResult.Outcome.ANGEL, game.result().outcome());
        assertEquals(Set.of(id(1)), game.result().winners());
    }

    @Test void survivingTheFirstCycleTurnsTheAngelIntoAVillagerAndEndsItsSoloWindow() {
        GameSession game = game(Map.of(1, RoleId.ANGEL, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        voteFor(game, 3);
        phase(game, GamePhase.DAWN);
        assertEquals(1, game.night());
        assertTrue(player(game, 1).alive());
        assertEquals(RoleId.VILLAGER, player(game, 1).role());
        assertEquals(RoleId.ANGEL, player(game, 1).initialRole());
        assertEquals(Camp.VILLAGE, player(game, 1).activeCamp());
        turn(game, 2, NightTurn.PACK);
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 1).alive());
        assertNull(game.result());
    }

    @Test void sectarianGroupsArePublicBalancedAndStableAcrossTheNight() {
        GameSession game = game(Map.of(1, RoleId.ABOMINABLE_SECTARIAN, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        Map<UUID, Integer> before = game.participants().values().stream().collect(Collectors.toMap(
                Participant::id, Participant::sectarianGroup));
        assertEquals(Set.of(1, 2), Set.copyOf(before.values()));
        assertEquals(5, before.values().stream().filter(group -> group == 1).count());
        assertEquals(5, before.values().stream().filter(group -> group == 2).count());
        List<GameEvent> groups = events(game.drainEvents(), "sectarian-group");
        assertEquals(2, groups.size());
        assertTrue(groups.stream().allMatch(event -> event.recipient() == null));
        assertEquals(Set.of("1", "2"), groups.stream().map(event -> event.values().get("group")).collect(Collectors.toSet()));
        phase(game, GamePhase.DAWN);
        assertEquals(before, game.participants().values().stream().collect(Collectors.toMap(
                Participant::id, Participant::sectarianGroup)));
        assertNull(game.result());
    }

    @Test void servantAcquiringTheSectariansCardKeepsTheGroupAttachedToItsOwnPerson() {
        GameSession game = game(Map.of(1, RoleId.ABOMINABLE_SECTARIAN, 2, RoleId.DEVOTED_SERVANT,
                3, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        Map<UUID, Integer> groups = game.participants().values().stream().collect(Collectors.toMap(
                Participant::id, Participant::sectarianGroup));
        voteFor(game, 1);
        phase(game, GamePhase.SERVANT_CHOICE);
        assertTrue(act(game, 2, ActionType.SERVE));
        assertEquals(RoleId.ABOMINABLE_SECTARIAN, player(game, 2).role());
        assertEquals(groups, game.participants().values().stream().collect(Collectors.toMap(
                Participant::id, Participant::sectarianGroup)));
    }

    @Test void sectarianWinsOnlyAfterEveryMemberOfTheOtherGroupHasActuallyDied() {
        GameSession game = game(6, Map.of(1, RoleId.ABOMINABLE_SECTARIAN, 2, RoleId.WEREWOLF));
        int group = player(game, 1).sectarianGroup();
        List<UUID> opponents = game.participants().values().stream()
                .filter(participant -> participant.sectarianGroup() != group).map(Participant::id).toList();
        assertFalse(opponents.isEmpty());
        for (int index = 0; index < opponents.size(); index++) {
            UUID opponent = opponents.get(index);
            assertNull(game.result());
            voteFor(game, opponent);
            until(game, current -> !current.participants().get(opponent).alive());
            if (index < opponents.size() - 1) assertNull(game.result());
        }
        phase(game, GamePhase.GAME_END);
        assertEquals(GameResult.Outcome.ABOMINABLE_SECTARIAN, game.result().outcome());
        assertEquals(Set.of(id(1)), game.result().winners());
        assertTrue(game.alive().stream().allMatch(participant -> participant.sectarianGroup() == group));
    }
}
