package fr.marcy.nocturne.game;

import fr.marcy.nocturne.role.RoleAssignmentService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GameRulesTest {

    @Test
    void normalDefaultsRetainOriginalTimers() {
        GameRules rules = GameRules.defaults();
        assertFalse(rules.accelerated(), "Le mode accéléré doit être désactivé par défaut.");
        assertEquals(12, rules.duration("role-reveal"));
        assertEquals(8, rules.duration("night-transition"));
        assertEquals(15, rules.duration("cupid"));
        assertEquals(15, rules.duration("guard"));
        assertEquals(15, rules.duration("seer"));
        assertEquals(30, rules.duration("pack"));
        assertEquals(15, rules.duration("white-wolf"));
        assertEquals(20, rules.duration("witch"));
        assertEquals(15, rules.duration("raven"));
        assertEquals(8, rules.duration("dawn"));
        assertEquals(45, rules.duration("mayor-election"));
        assertEquals(120, rules.duration("day-discussion"));
        assertEquals(75, rules.duration("day-vote"));
        assertEquals(20, rules.duration("tie-break"));
        assertEquals(15, rules.duration("shoot"));
        assertEquals(15, rules.duration("successor"));
        assertEquals(20, rules.duration("game-end"));
    }

    @Test
    void normalValidationRejectsShortTimers() {
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("day-discussion", 29), 6, 60, false));
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("day-discussion", 1), 6, 60, false));
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("day-vote", 19), 6, 60, false));
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("mayor-election", 19), 6, 60, false));
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("role-reveal", 2), 6, 60, false));
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("night-transition", 2), 6, 60, false));
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("dawn", 2), 6, 60, false));
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("game-end", 2), 6, 60, false));
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("pack", 4), 6, 60, false));
    }

    @Test
    void acceleratedDefaultsUseShortTimersAndFlagsAccelerated() {
        GameRules rules = GameRules.acceleratedDefaults();
        assertTrue(rules.accelerated(), "GameRules.acceleratedDefaults() doit être accéléré.");
        assertTrue(rules.duration("role-reveal") <= 2);
        assertTrue(rules.duration("night-transition") <= 2);
        assertTrue(rules.duration("dawn") <= 2);
        assertTrue(rules.duration("game-end") <= 2);
        assertTrue(rules.duration("day-discussion") <= 2);
        assertTrue(rules.duration("day-vote") <= 2);
        assertTrue(rules.duration("mayor-election") <= 2);
        assertTrue(rules.duration("pack") <= 2);
    }

    @Test
    void acceleratedModeAcceptsShortTimers() {
        GameRules fast = new GameRules(Map.of(
                "role-reveal", 1,
                "night-transition", 1,
                "day-discussion", 1,
                "day-vote", 1,
                "pack", 1
        ), 6, 5, true);
        assertTrue(fast.accelerated());
        assertEquals(1, fast.duration("day-discussion"));
        assertEquals(1, fast.duration("day-vote"));
        assertEquals(1, fast.duration("role-reveal"));
    }

    @Test
    void normalModeShortenCollectiveRetainsEightSeconds() {
        GameRules normal = GameRules.defaults();
        GameSession session = new GameSession(normal, 42L);
        for (int i = 1; i <= 6; i++) {
            UUID id = new UUID(0, i);
            session.join(id, "P" + i);
            session.ready(id, true);
        }
        session.start(new RoleAssignmentService().preset(6));
        assertEquals(GamePhase.ROLE_REVEAL, session.phase());
        assertEquals(12, session.remainingSeconds());
    }

    @Test
    void acceleratedModeImmediatelyAdvancesWhenVotesComplete() {
        GameRules fast = GameRules.acceleratedDefaults();
        GameSession session = new GameSession(fast, 42L);
        for (int i = 1; i <= 6; i++) {
            UUID id = new UUID(0, i);
            session.join(id, "Bot" + i);
            session.ready(id, true);
        }
        session.start(new RoleAssignmentService().preset(6));
        assertTrue(session.rules().accelerated());
        assertEquals(GamePhase.ROLE_REVEAL, session.phase());
        assertEquals(1, session.remainingSeconds());
        // Tick 1s -> timeout -> beginNight -> NIGHT_TRANSITION (1s)
        session.tick();
        assertEquals(GamePhase.NIGHT_TRANSITION, session.phase());
        assertEquals(1, session.remainingSeconds());
        // Tick 1s -> timeout -> enters first night turn
        session.tick();
        assertEquals(GamePhase.NIGHT_ACTIONS, session.phase());
    }
}
