package fr.marcy.nocturne.config;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoleTransformationConfigTest {
    private static final Map<String, Integer> DEFAULTS = Map.of(
            "thief", 20, "comedian", 20, "wolf-dog", 15,
            "wild-child", 20, "infected-wolf", 15, "servant", 15);

    @Test
    void bundledNewRoleDeadlinesMatchRulesWithoutChangingTheDefaultProfile() throws Exception {
        var config = bundled("config.yml");
        try (var service = new ConfigService(config, new YamlConfiguration())) {
            var rules = service.rules();
            assertEquals(RuleProfile.CLASSIC, rules.ruleProfile());
            DEFAULTS.forEach((key, duration) -> {
                assertEquals(duration, config.getInt("timers." + key), key);
                assertEquals(duration, rules.duration(key), key);
                assertEquals(duration, GameRules.defaults().duration(key), key);
            });
        }
    }

    @Test
    void transformationDeadlinesAreBoundedAndCapturedPerSession() throws Exception {
        var config = new YamlConfiguration();
        config.set("rule-profile", "THIERCELIEUX");
        for (String key : DEFAULTS.keySet()) config.set("timers." + key, 42);
        try (var service = new ConfigService(config, new YamlConfiguration())) {
            var captured = service.rules();
            DEFAULTS.keySet().forEach(key -> {
                assertEquals(42, captured.duration(key), key);
                config.set("timers." + key, 17);
                assertEquals(42, captured.duration(key), key);
                assertEquals(17, service.rules().duration(key), key);
                assertEquals(5, new GameRules(Map.of(key, 5), 6, 60).duration(key), key);
                assertEquals(60, new GameRules(Map.of(key, 60), 6, 60).duration(key), key);
                assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of(key, 4), 6, 60), key);
                assertThrows(IllegalArgumentException.class, () -> new GameRules(Map.of(key, 61), 6, 60), key);
            });
            assertEquals(RuleProfile.THIERCELIEUX, captured.withExpressPace().ruleProfile());
            assertThrows(UnsupportedOperationException.class, () -> captured.timers().put("thief", 1));
        }
    }

    @Test
    void connectedRecipesKeepExplicitFastOverridesAndRejectUnboundedWindows() throws Exception {
        var fast = GameRules.acceleratedDefaults().withRuleProfile(RuleProfile.THIERCELIEUX);
        var raised = fast.withConnectedBotMinimums(Set.of());
        var floors = Map.of("thief", 5, "comedian", 5, "wolf-dog", 4,
                "wild-child", 5, "infected-wolf", 4, "servant", 4);
        var config = new YamlConfiguration();
        for (String key : DEFAULTS.keySet()) config.set("accelerated-timers." + key, 1);
        var explicit = ConfigService.acceleratedRules(config, GameRules.defaults()
                .withRuleProfile(RuleProfile.THIERCELIEUX)).withConnectedBotMinimums(DEFAULTS.keySet());
        for (String key : DEFAULTS.keySet()) {
            assertEquals(2, fast.duration(key), key);
            assertEquals(floors.get(key), raised.duration(key), key);
            assertEquals(1, explicit.duration(key), key);
            for (Object invalid : new Object[]{0, 601, 1.5, "15"}) {
                var malformed = new YamlConfiguration();
                malformed.set("accelerated-timers." + key, invalid);
                assertThrows(IllegalArgumentException.class,
                        () -> ConfigService.acceleratedRules(malformed, GameRules.defaults()), key);
            }
        }
        assertEquals(RuleProfile.THIERCELIEUX, explicit.ruleProfile());
    }

    @Test
    void transformationMessagesExposeOnlyTheirExplicitEventParameters() throws Exception {
        var messages = bundled("messages_fr.yml");
        var parameters = new LinkedHashMap<String, Set<String>>();
        parameters.put("thief-reserve", Set.of("cards"));
        parameters.put("thief-role", Set.of("role"));
        parameters.put("comedian-reserve", Set.of("cards"));
        parameters.put("comedian-reserve-public", Set.of("cards"));
        parameters.put("comedian-power", Set.of("role"));
        parameters.put("wolf-dog-camp", Set.of("camp"));
        parameters.put("wild-child-model", Set.of("player"));
        parameters.put("wild-child-joined", Set.of());
        parameters.put("infection-used", Set.of());
        parameters.put("infected", Set.of());
        parameters.put("servant-turn", Set.of("player", "seconds"));
        parameters.put("servant-role", Set.of("role"));
        parameters.put("servant-used", Set.of("player"));
        parameters.put("choice-paused", Set.of());
        parameters.put("mandatory-choice-paused", Set.of("player", "choice"));
        var placeholders = Set.of("cards", "role", "camp", "player", "seconds", "choice", "target", "members");
        parameters.forEach((key, expected) -> {
            String message = messages.getString("events." + key);
            assertNotNull(message, key);
            assertFalse(message.isBlank(), key);
            for (String placeholder : placeholders) {
                assertEquals(expected.contains(placeholder), message.contains("<" + placeholder + ">"), key + ": " + placeholder);
            }
        });
    }

    @Test
    void configuredTransformationCardsMatchTheirCatalogueDescriptions() throws Exception {
        var messages = bundled("messages_fr.yml");
        var registry = new RoleRegistry(RuleProfile.THIERCELIEUX);
        var classic = new RoleRegistry(RuleProfile.CLASSIC);
        for (RoleId role : new RoleId[]{RoleId.THIEF, RoleId.COMEDIAN, RoleId.WOLF_DOG,
                RoleId.WILD_CHILD, RoleId.INFECTED_WOLF, RoleId.DEVOTED_SERVANT}) {
            assertTrue(registry.playable(role), role.name());
            assertFalse(classic.playable(role), role.name());
            assertEquals(registry.get(role).frenchName(), messages.getString("roles." + role + ".name"));
            assertEquals(registry.get(role).description(), messages.getString("roles." + role + ".description"));
        }
    }

    private static YamlConfiguration bundled(String name) throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(Path.of("src/main/resources", name)));
        return yaml;
    }
}
