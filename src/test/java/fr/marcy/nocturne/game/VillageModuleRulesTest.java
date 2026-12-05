package fr.marcy.nocturne.game;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VillageModuleRulesTest {
    @Test
    void historicalConstructorsAndFactoriesKeepTheModuleDisabled() {
        for (GameRules rules : List.of(
                new GameRules(Map.of(), 6, 60),
                new GameRules(Map.of(), 6, 60, false),
                new GameRules(Map.of(), 6, 60, false, false),
                new GameRules(Map.of(), 6, 60, false, false, true),
                new GameRules(Map.of(), 6, 60, false, false, true, true),
                new GameRules(Map.of(), 6, 60, false, false, true, true, true),
                new GameRules(Map.of(), 6, 60, false, false, true, true, true, RuleProfile.THIERCELIEUX),
                GameRules.defaults(), GameRules.acceleratedDefaults(), GameRules.devRules(Map.of(), 3, 60, false))) {
            assertFalse(rules.villageModule());
        }
    }

    @Test
    void activationRequiresTheOfficialProfileAndDoesNotSurviveAReturnToClassic() {
        var classic = GameRules.defaults().withVillageModule(true);
        assertFalse(classic.villageModule());
        assertFalse(classic.withRuleProfile(RuleProfile.THIERCELIEUX).villageModule());
        var official = classic.withRuleProfile(RuleProfile.THIERCELIEUX).withVillageModule(true);
        assertTrue(official.villageModule());
        assertFalse(official.withVillageModule(false).villageModule());
        var backToClassic = official.withRuleProfile(RuleProfile.CLASSIC);
        assertFalse(backToClassic.villageModule());
        assertFalse(backToClassic.withRuleProfile(RuleProfile.THIERCELIEUX).villageModule());
        assertFalse(new GameRules(Map.of(), 6, 60, false, false, false, false, false,
                RuleProfile.CLASSIC, true).villageModule());
    }

    @Test
    void ruleCopiesPreserveTheExplicitModuleAndTheOtherSessionFlags() {
        var rules = new GameRules(Map.of("baker", 4), 8, 95, true, true, true, true, true,
                RuleProfile.THIERCELIEUX, true);
        for (GameRules copy : List.of(rules.withRuleProfile(RuleProfile.THIERCELIEUX),
                rules.withExpressPace(), rules.withConnectedBotMinimums(Set.of()))) {
            assertTrue(copy.villageModule());
            assertEquals(RuleProfile.THIERCELIEUX, copy.ruleProfile());
            assertEquals(8, copy.minimumPlayers());
            assertEquals(95, copy.reconnectGraceSeconds());
            assertTrue(copy.accelerated());
            assertTrue(copy.devMode());
            assertTrue(copy.nightTactics());
            assertTrue(copy.tribunal());
            assertTrue(copy.councilEvents());
            assertEquals(4, copy.duration("baker"));
        }
    }

    @Test
    void villageDeadlinesUseTheirApprovedDefaults() {
        assertEquals(15, GameRules.defaults().duration("village-verdict"));
        assertEquals(3, GameRules.defaults().duration("baker"));
        assertEquals(15, GameRules.defaults().duration("pyromaniac"));
    }

    @Test
    void normalBakerObservationRemainsBriefAndTheTwoChoicesKeepNormalBounds() {
        for (int seconds : new int[]{1, 3, 5}) {
            assertEquals(seconds, new GameRules(Map.of("baker", seconds), 6, 60).duration("baker"));
        }
        for (int seconds : new int[]{0, 6, 60}) {
            assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of("baker", seconds), 6, 60));
        }
        for (String key : List.of("village-verdict", "pyromaniac")) {
            assertEquals(5, new GameRules(Map.of(key, 5), 6, 60).duration(key));
            assertEquals(60, new GameRules(Map.of(key, 60), 6, 60).duration(key));
            assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of(key, 4), 6, 60));
            assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of(key, 61), 6, 60));
        }
    }

    @Test
    void acceleratedVillageDeadlinesRetainTheExistingTestBounds() {
        for (String key : List.of("village-verdict", "baker", "pyromaniac")) {
            assertEquals(1, new GameRules(Map.of(key, 1), 6, 5, true).duration(key));
            assertEquals(600, new GameRules(Map.of(key, 600), 6, 5, true).duration(key));
            assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of(key, 0), 6, 5, true));
            assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of(key, 601), 6, 5, true));
        }
    }
}
