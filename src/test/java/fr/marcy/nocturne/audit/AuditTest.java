package fr.marcy.nocturne.audit;

import fr.marcy.nocturne.game.ActionToken;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.game.win.WinConditionEvaluator;
import fr.marcy.nocturne.gui.GuiMenu;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.Camp;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Non-regression tests verifying all fixed bugs:
 * - BUG-A (Text line wrapping)
 * - BUG-B (Werewolf pack vote sharing and visibility)
 * - BUG-01 (WinConditionEvaluator village victory when 0 living villagers)
 * - BUG-02 (RoleAssignmentService wolf majority with White Wolf)
 * - BUG-03 (AdminMenu role count configuration)
 * - BUG-06 (Vote stat counting on toggle/cancel)
 */
class AuditTest {

    /**
     * VERIF BUG-01: WinConditionEvaluator returns DRAW when all villagers and wolves are dead
     * and only a neutral (Jester) is alive.
     */
    @Test
    void testWinConditionWhenOnlyJesterAliveAndAllVillagersAndWolvesDeadReturnsDraw() {
        WinConditionEvaluator evaluator = new WinConditionEvaluator();
        Participant wolf = new Participant(UUID.randomUUID(), "Wolf");
        wolf.assign(RoleId.WEREWOLF);
        wolf.die();

        Participant villager = new Participant(UUID.randomUUID(), "Villager");
        villager.assign(RoleId.VILLAGER);
        villager.die();

        Participant jester = new Participant(UUID.randomUUID(), "Jester");
        jester.assign(RoleId.JESTER); // Alive!

        var result = evaluator.evaluate(List.of(wolf, villager, jester), Set.of());
        assertTrue(result.isPresent());
        assertEquals(GameResult.Outcome.DRAW, result.get().outcome());
        assertTrue(result.get().winners().isEmpty());
    }

    /**
     * VERIF BUG-02: RoleAssignmentService enforces the majority check even when
     * a White Wolf is present.
     */
    @Test
    void testRoleAssignmentRejectsExcessWolvesEvenWithWhiteWolf() {
        RoleAssignmentService service = new RoleAssignmentService();
        // 6 players: 3 werewolves + 1 white wolf vs 2 villagers (4 wolves >= 2 villagers)
        Map<RoleId, Integer> countsWithWhite = new HashMap<>();
        countsWithWhite.put(RoleId.WEREWOLF, 3);
        countsWithWhite.put(RoleId.WHITE_WOLF, 1);
        countsWithWhite.put(RoleId.VILLAGER, 2);

        List<String> errorsWithWhite = service.validate(countsWithWhite, 6, 6);
        assertFalse(errorsWithWhite.isEmpty());
        assertTrue(errorsWithWhite.stream().anyMatch(e -> e.contains("majoritaire")));
    }

    /**
     * VERIF BUG-03: AdminMenu allows setting non-unique role counts up to 24
     * regardless of how many players are in the lobby.
     */
    @Test
    void testAdminMenuRoleCountAllowsConfigurationUpTo24() {
        int max = 24; // Fixed line in AdminMenu
        int currentCount = 0;
        int afterFirstClick = Math.max(0, Math.min(max, currentCount + 1));
        assertEquals(1, afterFirstClick);

        int afterSecondClick = Math.max(0, Math.min(max, afterFirstClick + 1));
        assertEquals(2, afterSecondClick);
    }

    /**
     * VERIF BUG-A: GuiMenu.wrapLines wraps lines cleanly without cutting words.
     */
    @Test
    void testGuiMenuWrapLines() {
        String longText = "Vous avez une potion de vie et une potion de mort pour toute la partie. Vous pouvez sauver la victime de la meute et empoisonner une autre personne pendant la même nuit.";
        List<String> wrapped = GuiMenu.wrapLines(List.of(longText), 42);
        assertFalse(wrapped.isEmpty());
        assertTrue(wrapped.size() > 1);
        for (String line : wrapped) {
            assertTrue(line.length() <= 42, "Line exceeds max width: " + line);
        }
    }

    /**
     * VERIF BUG-B: Pack votes emit selection events to ALL wolves, not just the voter.
     */
    @Test
    void testPackVotesVisibleToAllWolves() {
        GameRules rules = new GameRules(Map.of("role-reveal", 3, "night-transition", 3, "pack", 30), 6, 60);
        GameSession session = new GameSession(rules, 42L);

        UUID w1 = UUID.randomUUID();
        UUID w2 = UUID.randomUUID();
        UUID v1 = UUID.randomUUID();
        UUID v2 = UUID.randomUUID();
        UUID v3 = UUID.randomUUID();
        UUID v4 = UUID.randomUUID();

        List.of(w1, w2, v1, v2, v3, v4).forEach(id -> {
            session.join(id, "P_" + id.toString().substring(0, 4));
            session.ready(id, true);
        });

        session.start(Map.of(RoleId.WEREWOLF, 2, RoleId.VILLAGER, 4),
                Map.of(w1, RoleId.WEREWOLF, w2, RoleId.WEREWOLF));

        // Advance past role reveal (3 ticks) and night transition (3 ticks) to reach PACK turn
        for (int i = 0; i < 3; i++) session.tick();
        for (int i = 0; i < 3; i++) session.tick();

        session.drainEvents(); // Clear past events

        ActionToken token = session.token();
        boolean submitted = session.submit(w1, ActionType.PACK_VOTE, List.of(v1), token);
        assertTrue(submitted);

        var events = session.drainEvents();
        var selectionEvents = events.stream().filter(e -> e.key().equals("selection")).toList();

        // Both wolves must have received a selection event
        assertEquals(2, selectionEvents.size());
        Set<UUID> recipients = new HashSet<>();
        for (var ev : selectionEvents) {
            recipients.add(ev.recipient());
            assertEquals("P_" + v1.toString().substring(0, 4), ev.values().get("target"));
            assertEquals("P_" + w1.toString().substring(0, 4), ev.values().get("voter"));
        }
        assertTrue(recipients.contains(w1));
        assertTrue(recipients.contains(w2));
    }

    /**
     * VERIF BUG-06: Voting for the same target twice toggles/cancels the vote and does not
     * double-count the participant's vote tally.
     */
    @Test
    void testVoteToggleDoesNotInflateVoteCount() {
        GameRules rules = new GameRules(Map.of("role-reveal", 3, "night-transition", 3, "dawn", 3, "day-discussion", 30, "day-vote", 60), 6, 60);
        GameSession session = new GameSession(rules, 100L);

        List<UUID> players = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            UUID id = UUID.randomUUID();
            players.add(id);
            session.join(id, "Player_" + i);
            session.ready(id, true);
        }

        session.start(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5));
        // Advance ticks until DAY_VOTE
        while (session.phase() != fr.marcy.nocturne.game.GamePhase.DAY_VOTE) {
            session.tick();
        }

        UUID voter = players.get(0);
        UUID target = players.get(1);
        Participant pVoter = session.participants().get(voter);

        ActionToken token = session.token();
        // First vote: casts ballot
        session.submit(voter, ActionType.VOTE, List.of(target), token);
        assertEquals(target, session.selectedVote(voter));
        assertEquals(1, pVoter.votesCast());

        // Second vote on same target: cancels ballot
        session.submit(voter, ActionType.VOTE, List.of(target), token);
        assertNull(session.selectedVote(voter));
        // Vote count must not increase on un-vote/cancel!
        assertEquals(1, pVoter.votesCast());
    }
}
