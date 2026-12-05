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
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CollectorRoleConfigTest {
    private static final Map<String, Integer> DEFAULTS = Map.of(
            "colossus", 15, "savant-monkey", 20, "powerful-wolf-mother", 15);

    @Test
    void bundledCollectorDeadlinesMatchRulesAndKeepClassicAsTheDefaultProfile() throws Exception {
        var config = bundled("config.yml");
        try (var service = new ConfigService(config, new YamlConfiguration())) {
            var rules = service.rules();
            assertEquals(RuleProfile.CLASSIC, rules.ruleProfile());
            DEFAULTS.forEach((key, duration) -> {
                assertEquals(duration, config.getInt("timers." + key), key);
                assertEquals(duration, rules.duration(key), key);
                assertEquals(duration, GameRules.defaults().duration(key), key);
            });
            assertFalse(rules.timers().containsKey("puppet-master"));
        }
    }

    @Test
    void collectorDeadlinesAreBoundedAndCapturedPerSession() throws Exception {
        var config = new YamlConfiguration();
        config.set("rule-profile", "THIERCELIEUX");
        DEFAULTS.keySet().forEach(key -> config.set("timers." + key, 42));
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
            assertThrows(UnsupportedOperationException.class, () -> captured.timers().put("colossus", 1));
        }
    }

    @Test
    void connectedRecipesPreserveExplicitFastDeadlines() {
        var fast = GameRules.acceleratedDefaults().withRuleProfile(RuleProfile.THIERCELIEUX);
        var raised = fast.withConnectedBotMinimums(Set.of());
        var floors = Map.of("colossus", 4, "savant-monkey", 5, "powerful-wolf-mother", 4);
        var config = new YamlConfiguration();
        DEFAULTS.keySet().forEach(key -> config.set("accelerated-timers." + key, 1));
        var explicit = ConfigService.acceleratedRules(config, GameRules.defaults()
                .withRuleProfile(RuleProfile.THIERCELIEUX)).withConnectedBotMinimums(DEFAULTS.keySet());
        for (String key : DEFAULTS.keySet()) {
            assertEquals(2, fast.duration(key), key);
            assertEquals(floors.get(key), raised.duration(key), key);
            assertEquals(1, explicit.duration(key), key);
            assertEquals(600, new GameRules(Map.of(key, 600), 6, 5, true).duration(key), key);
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
    void collectorMessagesDeclareOnlyTheirAuthorizedEventParameters() throws Exception {
        var messages = bundled("messages_fr.yml");
        var parameters = new LinkedHashMap<String, Set<String>>();
        parameters.put("colossus-turn", Set.of("player", "seconds"));
        parameters.put("colossus-choice", Set.of("player"));
        parameters.put("monkey-inspect", Set.of("target", "role"));
        parameters.put("monkey-continue", Set.of());
        parameters.put("monkey-scream", Set.of());
        parameters.put("puppet-revealed", Set.of("player"));
        parameters.put("mother-choice", Set.of("player"));
        parameters.put("mother-targeted", Set.of());
        var placeholder = Pattern.compile("<([a-z][a-z0-9-]*)>");
        parameters.forEach((key, expected) -> {
            String message = messages.getString("events." + key);
            assertNotNull(message, key);
            assertFalse(message.isBlank(), key);
            var actual = placeholder.matcher(message).results()
                    .map(match -> match.group(1)).collect(Collectors.toSet());
            assertEquals(expected, actual, key);
        });
        assertTrue(messages.getString("chat.puppet-silenced").contains("chats de Nocturne"));
    }

    @Test
    void configuredCollectorCardsMatchTheirCatalogueAndRemainUnavailableInClassic() throws Exception {
        var messages = bundled("messages_fr.yml");
        var official = new RoleRegistry(RuleProfile.THIERCELIEUX);
        var classic = new RoleRegistry(RuleProfile.CLASSIC);
        for (RoleId role : new RoleId[]{RoleId.COLOSSUS, RoleId.SAVANT_MONKEY,
                RoleId.PUPPET_MASTER, RoleId.POWERFUL_WOLF_MOTHER}) {
            assertTrue(official.playable(role), role.name());
            assertFalse(classic.playable(role), role.name());
            assertEquals(official.get(role).frenchName(), messages.getString("roles." + role + ".name"));
            assertEquals(official.get(role).description(), messages.getString("roles." + role + ".description"));
        }
    }

    private static YamlConfiguration bundled(String name) throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(Path.of("src/main/resources", name)));
        return yaml;
    }
}
