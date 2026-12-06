package fr.marcy.nocturne.game;

import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GameStartProblemsTest {
    private GameSession lobby(int size, GameRules rules) {
        var session = new GameSession(rules, 781);
        for (int i = 0; i < size; i++) {
            var id = new UUID(0, i + 1);
            session.join(id, "Joueur" + i);
            session.ready(id, true);
        }
        session.drainEvents();
        return session;
    }

    @Test void previewDoesNotStartTheGameAssignRolesOrInvalidateActions() {
        var session = lobby(6, GameRules.defaults());
        var counts = new RoleAssignmentService().preset(6);
        var token = session.token();
        assertTrue(session.startProblems(counts).isEmpty());
        assertTrue(session.startProblems(counts).isEmpty());
        assertEquals(GamePhase.LOBBY, session.phase());
        assertEquals(token, session.token());
        assertTrue(session.participants().values().stream().allMatch(p -> p.ready() && p.role() == null));
        assertTrue(session.drainEvents().isEmpty());
        session.start(counts);
        assertEquals(GamePhase.ROLE_REVEAL, session.phase());
        assertTrue(session.participants().values().stream().allMatch(p -> p.role() != null));
    }

    @Test void anEmptyLobbyExplainsTheMissingParticipantsWithoutEnteringIt() {
        var session = new GameSession(GameRules.defaults(), 781);
        var problems = session.startProblems(new RoleAssignmentService().preset(6));
        assertTrue(problems.stream().anyMatch(reason -> reason.contains("entre 6 et 24 participants, 0")));
        assertEquals(GamePhase.IDLE, session.phase());
        assertTrue(session.participants().isEmpty());
    }

    @Test void singularRosterAndCompositionWarningsAgreeInFrench() {
        var counts = new RoleAssignmentService().preset(6);
        var normal = lobby(1, GameRules.defaults()).startProblems(counts);
        assertTrue(normal.stream().anyMatch(reason -> reason.contains("1 seul est présent.")));
        assertTrue(normal.stream().anyMatch(reason -> reason.contains("1 participant est présent, mais 6 rôles")));
        var development = lobby(1, new GameRules(Map.of(), 6, 60, false, true)).startProblems(counts);
        assertTrue(development.stream().noneMatch(reason -> reason.contains("1 sont présents")));
        assertTrue(development.stream().anyMatch(reason -> reason.contains("entre 6 et 24 participants, 1 seul est présent.")));
    }

    @Test void previewAndLaunchRejectTheSameNotReadyOrDisconnectedRoster() {
        var counts = new RoleAssignmentService().preset(6);
        for (boolean connected : List.of(false, true)) {
            var session = lobby(6, GameRules.defaults());
            var player = session.participants().values().iterator().next();
            player.connected(connected);
            player.ready(!connected);
            var problems = session.startProblems(counts);
            assertEquals(List.of("Tous les participants doivent être connectés et prêts."), problems);
            var failure = assertThrows(IllegalArgumentException.class, () -> session.start(counts));
            assertEquals(String.join("\n", problems), failure.getMessage());
            assertEquals(GamePhase.LOBBY, session.phase());
            assertNull(player.role());
        }
    }

    @Test void previewKeepsTheConfiguredMinimumInDevelopmentAndRejectsLockedRoles() {
        var dev = lobby(5, new GameRules(Map.of(), 6, 60, false, true));
        var counts = Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 4);
        var problems = dev.startProblems(counts);
        assertEquals(1, problems.size());
        assertTrue(problems.getFirst().contains("entre 6 et 24 participants"));
        assertEquals(String.join("\n", problems),
                assertThrows(IllegalArgumentException.class, () -> dev.start(counts)).getMessage());

        var official = lobby(6, GameRules.defaults().withRuleProfile(RuleProfile.THIERCELIEUX));
        var locked = Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 4, RoleId.LITTLE_GIRL, 1);
        var lockedProblems = official.startProblems(locked);
        assertTrue(lockedProblems.stream().anyMatch(reason -> reason.contains("Petite Fille") && reason.contains("pas encore disponible")));
        assertEquals(String.join("\n", lockedProblems),
                assertThrows(IllegalArgumentException.class, () -> official.start(locked)).getMessage());
    }

    @Test void previewUsesOfficialReserveRulesInsteadOfComparingCardsToParticipants() {
        var session = lobby(6, GameRules.defaults().withRuleProfile(RuleProfile.THIERCELIEUX));
        var withReserve = Map.of(RoleId.WEREWOLF, 1, RoleId.THIEF, 1, RoleId.VILLAGER, 6);
        assertTrue(session.startProblems(withReserve).isEmpty());
        var withoutReserve = Map.of(RoleId.WEREWOLF, 1, RoleId.THIEF, 1, RoleId.VILLAGER, 4);
        var problems = session.startProblems(withoutReserve);
        assertTrue(problems.stream().anyMatch(reason -> reason.contains("8 cartes") && reason.contains("2 en réserve")));
        session.start(withReserve);
        assertEquals(GamePhase.ROLE_REVEAL, session.phase());
    }
}
