package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class OfficialCoreGameTest {
    private static final RuleProfile PROFILE = RuleProfile.THIERCELIEUX;

    private GameRules rules(Map<String, Integer> timers) {
        return new GameRules(timers, 6, 60, false, false, false, false, false, PROFILE);
    }

    private GameSession lobby(int count, GameRules rules, Map<RoleId, Integer> roles,
                              Map<UUID, RoleId> pinned) {
        GameSession game = new GameSession(rules, 9041);
        for (int i = 0; i < count; i++) {
            UUID player = new UUID(0, i + 1L);
            game.join(player, "Joueur" + i);
            game.ready(player, true);
        }
        game.start(roles, pinned);
        return game;
    }

    private void until(GameSession game, Predicate<GameSession> condition) {
        for (int i = 0; i < 8_000; i++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn());
    }

    private void phase(GameSession game, GamePhase phase) {
        until(game, current -> current.phase() == phase);
    }

    private void turn(GameSession game, NightTurn turn) {
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == turn);
    }

    private boolean act(GameSession game, UUID actor, ActionType type, UUID... targets) {
        return game.submit(actor, type, List.of(targets), game.token());
    }

    private void attack(GameSession game, UUID target) {
        turn(game, NightTurn.PACK);
        for (Participant wolf : game.alive().stream().filter(player -> player.role().isWolf()).toList()) {
            assertTrue(act(game, wolf.id(), ActionType.PACK_VOTE, target));
        }
    }

    private void waitForDayVoteKeepingAlive(GameSession game) {
        for (int i = 0; i < 8_000 && game.phase() != GamePhase.DAY_VOTE; i++) {
            game.tick();
        }
        assertEquals(GamePhase.DAY_VOTE, game.phase());
    }

    private List<UUID> createCaptainWeightedTie(GameSession game) {
        List<UUID> village = game.alive().stream().filter(player -> player.role() == RoleId.VILLAGER)
                .map(Participant::id).toList();
        UUID first = village.getFirst(), second = village.get(1), captain = game.mayor();
        List<UUID> voters = game.alive().stream().map(Participant::id).toList();
        if (captain == null) {
            for (int index = 0; index < voters.size(); index++) {
                UUID candidate = index < voters.size() / 2 ? first : second;
                assertTrue(act(game, voters.get(index), ActionType.VOTE, candidate));
            }
            return List.of(first, second);
        }
        List<UUID> firstGroup = new ArrayList<>();
        firstGroup.add(captain);
        voters.stream().filter(id -> !id.equals(captain)).limit(2).forEach(firstGroup::add);
        List<UUID> secondGroup = voters.stream().filter(id -> !firstGroup.contains(id)).limit(4).toList();
        for (UUID voter : firstGroup) assertTrue(act(game, voter, ActionType.VOTE, first));
        for (UUID voter : secondGroup) assertTrue(act(game, voter, ActionType.VOTE, second));
        UUID abstainer = voters.stream().filter(id -> !firstGroup.contains(id) && !secondGroup.contains(id)).findFirst().orElseThrow();
        game.pass(abstainer, game.token());
        return List.of(first, second);
    }

    private Map<RoleId, Integer> composition(int villagers, int wolves, RoleId special) {
        Map<RoleId, Integer> roles = new EnumMap<>(RoleId.class);
        roles.put(RoleId.VILLAGER, villagers);
        roles.put(RoleId.WEREWOLF, wolves);
        roles.put(special, 1);
        return roles;
    }

    private Map<RoleId, Integer> elderAndSeer() {
        Map<RoleId, Integer> roles = new EnumMap<>(RoleId.class);
        roles.put(RoleId.VILLAGER, 4);
        roles.put(RoleId.WEREWOLF, 2);
        roles.put(RoleId.ELDER, 1);
        roles.put(RoleId.SEER, 1);
        return roles;
    }

    private Map<UUID, RoleId> pins(RoleId first, RoleId second) {
        return Map.of(new UUID(0, 1), first, new UUID(0, 2), second);
    }

    @Test void onePackAttackPerNightIsResistedAndTheNextKillsTheElder() {
        UUID elderId = new UUID(0, 1);
        var game = lobby(8, rules(Map.of()), elderAndSeer(),
                pins(RoleId.ELDER, RoleId.WEREWOLF));
        attack(game, elderId);
        phase(game, GamePhase.DAWN);
        assertTrue(game.participants().get(elderId).alive());
        assertEquals(1, game.participants().get(elderId).resistedWolfAttacks());
        assertTrue(game.drainEvents().stream().noneMatch(event -> event.key().equals("death")
                && elderId.toString().equals(event.values().get("uuid"))));

        attack(game, elderId);
        phase(game, GamePhase.DAWN);
        assertFalse(game.participants().get(elderId).alive());
        assertEquals(1, game.participants().get(elderId).resistedWolfAttacks());
    }

    @Test void elderVerdictRemovesVillagePowersWithoutChangingCampOrClassicRules() {
        UUID elder = new UUID(0, 1);
        var game = lobby(8, rules(Map.of()), elderAndSeer(),
                Map.of(new UUID(0, 1), RoleId.ELDER, new UUID(0, 2), RoleId.WEREWOLF,
                        new UUID(0, 3), RoleId.SEER));
        phase(game, GamePhase.DAY_VOTE);
        for (Participant voter : game.alive()) assertTrue(act(game, voter.id(), ActionType.VOTE, elder));
        until(game, current -> !current.participants().get(elder).alive());
        assertFalse(game.participants().get(elder).alive());
        assertFalse(game.participants().get(new UUID(0, 3)).powersActive());
    }

    @Test void firstIdiotVerdictRevealsAndDisablesVotingThenTheNextKills() {
        UUID idiot = new UUID(0, 1);
        var game = lobby(8, rules(Map.of()), composition(5, 2, RoleId.IDIOT), pins(RoleId.IDIOT, RoleId.WEREWOLF));
        phase(game, GamePhase.DAY_VOTE);
        for (Participant voter : game.alive()) assertTrue(act(game, voter.id(), ActionType.VOTE, idiot));
        until(game, current -> current.phase() == GamePhase.NIGHT_TRANSITION
                || current.phase() == GamePhase.NIGHT_ACTIONS);
        assertTrue(game.participants().get(idiot).alive());
        assertTrue(game.participants().get(idiot).idiotRevealed());
        waitForDayVoteKeepingAlive(game);
        assertFalse(game.availableActions(idiot).contains(ActionType.VOTE));
        for (Participant voter : game.alive()) {
            if (!voter.id().equals(idiot)) assertTrue(act(game, voter.id(), ActionType.VOTE, idiot));
        }
        until(game, current -> !current.participants().get(idiot).alive()
                || current.phase() == GamePhase.GAME_END);
        assertFalse(game.participants().get(idiot).alive());
    }

    @Test void scapegoatPreemptsCaptainAndRestrictsTheNextDayElectorate() {
        UUID scapegoat = new UUID(0, 1);
        var game = lobby(8, rules(Map.of()), composition(5, 2, RoleId.SCAPEGOAT),
                pins(RoleId.SCAPEGOAT, RoleId.WEREWOLF));
        phase(game, GamePhase.MAYOR_ELECTION);
        UUID captain = new UUID(0, 3);
        for (Participant voter : game.alive()) assertTrue(act(game, voter.id(), ActionType.VOTE, captain));
        until(game, current -> current.phase() == GamePhase.DAY_VOTE);
        createCaptainWeightedTie(game);
        for (int i = 0; i < 10 && game.phase() != GamePhase.DEATH_RESOLUTION; i++) game.tick();
        assertEquals(GamePhase.DEATH_RESOLUTION, game.phase());
        assertFalse(game.participants().get(scapegoat).alive());
        assertTrue(game.availableActions(scapegoat).contains(ActionType.ELECTORATE));
        List<UUID> wolves = game.alive().stream().filter(player -> player.role().isWolf())
                .map(Participant::id).toList();
        assertTrue(game.submit(scapegoat, ActionType.ELECTORATE, wolves, game.token()));
        until(game, current -> current.phase() == GamePhase.DAY_VOTE || current.phase() == GamePhase.GAME_END);
        assertTrue(wolves.stream().allMatch(id -> game.availableActions(id).contains(ActionType.VOTE)));
        assertTrue(game.alive().stream().filter(player -> !wolves.contains(player.id()))
                .noneMatch(player -> game.availableActions(player.id()).contains(ActionType.VOTE)));
    }

    @Test void inactiveScapegoatPausesAtItsDeadlineUntilAnOrganizerResumesTheMandatoryChoice() {
        UUID scapegoat = new UUID(0, 1);
        var game = lobby(8, rules(Map.of("scapegoat", 5)), composition(5, 2, RoleId.SCAPEGOAT),
                pins(RoleId.SCAPEGOAT, RoleId.WEREWOLF));
        until(game, current -> current.phase() == GamePhase.DAY_VOTE);
        createCaptainWeightedTie(game);
        until(game, current -> current.phase() == GamePhase.DEATH_RESOLUTION
                && current.availableActions(scapegoat).contains(ActionType.ELECTORATE));
        for (int i = 0; i < 5; i++) game.tick();
        assertEquals(GamePhase.PAUSED, game.phase());
        assertTrue(game.alive().size() > 0);
        assertFalse(game.submit(scapegoat, ActionType.ELECTORATE, List.of(), game.token()));
        assertTrue(game.resume());
        assertEquals(GamePhase.DEATH_RESOLUTION, game.phase());
        assertTrue(game.submit(scapegoat, ActionType.ELECTORATE,
                game.alive().stream().map(Participant::id).toList(), game.token()));
        String expectedElectorate = game.alive().stream().map(Participant::name)
                .collect(java.util.stream.Collectors.joining(", "));
        assertTrue(game.drainEvents().stream().anyMatch(event -> event.key().equals("electorate-chosen")
                && expectedElectorate.equals(event.values().get("players"))));
    }

    @Test void emptyScapegoatElectorateDoesNotElectACaptainWithoutVotes() {
        UUID scapegoat = new UUID(0, 1);
        var game = lobby(8, rules(Map.of()), composition(5, 2, RoleId.SCAPEGOAT),
                pins(RoleId.SCAPEGOAT, RoleId.WEREWOLF));
        attack(game, scapegoat);
        until(game, current -> current.phase() == GamePhase.DEATH_RESOLUTION
                && current.availableActions(scapegoat).contains(ActionType.ELECTORATE));
        assertTrue(game.submit(scapegoat, ActionType.ELECTORATE, List.of(), game.token()));

        phase(game, GamePhase.DAY_DISCUSSION);

        assertNull(game.mayor());
        assertTrue(game.drainEvents().stream().anyMatch(event -> event.key().equals("no-electorate")));
    }

    @Test void captainExcludedByScapegoatCannotBreakTheNextDaysTie() {
        UUID scapegoat = new UUID(0, 1);
        UUID captain = new UUID(0, 3);
        var game = lobby(8, rules(Map.of("day-discussion", 30, "day-vote", 20,
                        "mayor-election", 20, "scapegoat", 5)),
                composition(5, 2, RoleId.SCAPEGOAT), pins(RoleId.SCAPEGOAT, RoleId.WEREWOLF));

        phase(game, GamePhase.MAYOR_ELECTION);
        for (Participant voter : game.alive()) assertTrue(act(game, voter.id(), ActionType.VOTE, captain));
        until(game, current -> current.phase() == GamePhase.DAY_VOTE);
        createCaptainWeightedTie(game);
        until(game, current -> current.phase() == GamePhase.DEATH_RESOLUTION
                && current.availableActions(scapegoat).contains(ActionType.ELECTORATE));
        List<UUID> permitted = game.alive().stream().map(Participant::id)
                .filter(id -> !id.equals(captain)).toList();
        assertTrue(game.submit(scapegoat, ActionType.ELECTORATE, permitted, game.token()));
        until(game, current -> current.phase() == GamePhase.DAY_VOTE && current.night() >= 2);

        List<UUID> voters = game.alive().stream().map(Participant::id)
                .filter(id -> !id.equals(captain)).toList();
        List<UUID> candidates = game.alive().stream().filter(player -> player.role() == RoleId.VILLAGER)
                .map(Participant::id).limit(2).toList();
        assertEquals(6, voters.size());
        assertEquals(2, candidates.size());
        for (int index = 0; index < voters.size(); index++) {
            assertTrue(act(game, voters.get(index), ActionType.VOTE, candidates.get(index % 2)));
        }
        until(game, current -> current.phase() != GamePhase.DAY_VOTE);

        assertNotEquals(GamePhase.TIE_BREAK, game.phase());
        assertEquals(captain, game.mayor());
    }
}
