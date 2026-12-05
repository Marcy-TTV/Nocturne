package fr.marcy.nocturne.game;

import fr.marcy.nocturne.role.RoleAssignmentService;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GameRulesTest {
    @Test
    void legacyConstructorsKeepClassicAndCopiesRetainSelectedProfile() {
        assertEquals(RuleProfile.CLASSIC, GameRules.defaults().ruleProfile());
        assertEquals(RuleProfile.CLASSIC, GameRules.acceleratedDefaults().ruleProfile());
        assertEquals(RuleProfile.CLASSIC, GameRules.devRules(Map.of(), 3, 5, true).ruleProfile());
        assertEquals(RuleProfile.CLASSIC, new GameRules(Map.of(), 6, 60, false, false, true, true, true).ruleProfile());

        var classic = GameRules.defaults();
        var official = classic.withRuleProfile(RuleProfile.THIERCELIEUX);
        assertEquals(RuleProfile.CLASSIC, classic.ruleProfile());
        assertEquals(RuleProfile.THIERCELIEUX, official.withExpressPace().ruleProfile());
        assertEquals(classic.timers(), official.timers());
        var fast = GameRules.acceleratedDefaults().withRuleProfile(RuleProfile.THIERCELIEUX);
        assertEquals(RuleProfile.THIERCELIEUX, fast.withConnectedBotMinimums(Set.of()).ruleProfile());
        assertThrows(NullPointerException.class, () -> classic.withRuleProfile(null));
    }

    @Test
    void scapegoatMandatoryChoiceHasBoundedConfigurableDeadline() {
        assertEquals(25, GameRules.defaults().duration("scapegoat"));
        assertEquals(2, GameRules.acceleratedDefaults().duration("scapegoat"));
        assertEquals(42, new GameRules(Map.of("scapegoat", 42), 6, 60).duration("scapegoat"));
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("scapegoat", 0), 6, 60));
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("scapegoat", 61), 6, 60));
    }

    @Test
    void foxChoiceHasBoundedConfigurableDeadlineAndPreservesExplicitRecipeOverrides() {
        assertEquals(15, GameRules.defaults().duration("fox"));
        assertEquals(2, GameRules.acceleratedDefaults().duration("fox"));
        assertEquals(42, new GameRules(Map.of("fox", 42), 6, 60).duration("fox"));
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("fox", 4), 6, 60));
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("fox", 61), 6, 60));
        assertEquals(4, GameRules.acceleratedDefaults().withConnectedBotMinimums(Set.of()).duration("fox"));
        assertEquals(1, new GameRules(Map.of("fox", 1), 6, 5, true)
                .withConnectedBotMinimums(Set.of("fox")).duration("fox"));
    }

    @Test
    void accelerationJvmPropertyCannotAlterOrdinaryRules() {
        String key = GameRules.ACCELERATED_TEST_PROPERTY;
        String previous = System.getProperty(key);
        try {
            System.setProperty(key, "true");
            assertFalse(GameRules.defaults().accelerated());
            assertFalse(new GameRules(Map.of("pack", 29), 6, 60).accelerated());
            assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("pack", 1), 6, 60, false));
        } finally {
            if (previous == null) System.clearProperty(key);
            else System.setProperty(key, previous);
        }
    }

    @Test
    void normalDefaultsRetainOriginalTimers() {
        GameRules rules = GameRules.defaults();
        assertFalse(rules.accelerated(), "Le mode accéléré doit être désactivé par défaut.");
        assertFalse(rules.devMode(), "Le mode développement doit être désactivé par défaut.");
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
        assertFalse(rules.devMode());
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
    void devRulesAllowThreeToTwentyFourPlayersWithoutWeakeningStandardMinimum() {
        assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of(), 5, 60));
        assertThrows(IllegalArgumentException.class, () -> GameRules.devRules(Map.of(), 2, 5, true));
        assertThrows(IllegalArgumentException.class, () -> GameRules.devRules(Map.of(), 25, 5, true));

        GameRules dev = GameRules.devRules(Map.of(), 3, 5, true);
        assertTrue(dev.devMode());
        assertTrue(dev.accelerated());
        assertEquals(3, dev.minimumPlayers());
    }

    @Test
    void withConnectedBotMinimumsRaisesNonOverriddenAcceleratedTimersOnly() {
        GameRules normal = GameRules.defaults();
        assertSame(normal, normal.withConnectedBotMinimums(Set.of()));

        GameRules raised = GameRules.acceleratedDefaults().withConnectedBotMinimums(Set.of());
        assertTrue(raised.accelerated());
        assertEquals(5, raised.duration("cupid"));
        assertEquals(6, raised.duration("witch"));
        assertEquals(5, raised.duration("pack"));
        assertEquals(6, raised.duration("mayor-election"));
        assertEquals(6, raised.duration("day-vote"));
        assertEquals(4, raised.duration("tie-break"));
        assertEquals(4, raised.duration("guard"));
        assertEquals(4, raised.duration("seer"));
        assertEquals(4, raised.duration("white-wolf"));
        assertEquals(4, raised.duration("raven"));
        assertEquals(4, raised.duration("shoot"));
        assertEquals(4, raised.duration("successor"));
        assertEquals(3, raised.duration("day-discussion"));
        assertEquals(2, raised.duration("role-reveal"));
        assertEquals(2, raised.duration("night-transition"));
        assertEquals(2, raised.duration("dawn"));
        assertEquals(2, raised.duration("game-end"));

        GameRules custom = new GameRules(Map.of("dawn", 1, "witch", 10), 6, 5, true)
                .withConnectedBotMinimums(Set.of("dawn"));
        assertEquals(1, custom.duration("dawn"), "Une surcharge explicite doit être préservée.");
        assertEquals(10, custom.duration("witch"), "Une durée déjà supérieure au seuil doit être conservée.");
        assertEquals(5, custom.duration("cupid"));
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
