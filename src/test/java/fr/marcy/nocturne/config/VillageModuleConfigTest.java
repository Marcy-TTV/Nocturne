package fr.marcy.nocturne.config;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.role.RoleId;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VillageModuleConfigTest {
    private static final Map<RoleId, Integer> VILLAGE_COMPOSITION = Map.of(
            RoleId.WEREWOLF, 1, RoleId.VILLAGER, 3, RoleId.RAVEN, 1, RoleId.PYROMANIAC, 1);

    @Test
    void bundledConfigurationKeepsVillageOptInAndDeclaresTheThreeDeadlines() throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(Path.of("src/main/resources/config.yml")));
        try (var service = new ConfigService(yaml, new YamlConfiguration())) {
            assertFalse(yaml.getBoolean("village-module"));
            assertFalse(service.villageModule());
            assertFalse(service.rules().villageModule());
            for (var entry : Map.of("village-verdict", 15, "baker", 3, "pyromaniac", 15).entrySet()) {
                assertEquals(entry.getValue(), yaml.getInt("timers." + entry.getKey()));
                assertEquals(entry.getValue(), service.rules().duration(entry.getKey()));
            }
        }
    }

    @Test
    void oldConfigurationsAndClassicIgnoreTheVillageFlag() {
        var yaml = new YamlConfiguration();
        try (var service = new ConfigService(yaml, new YamlConfiguration())) {
            assertFalse(service.rules().villageModule());
            yaml.set("village-module", true);
            assertFalse(service.villageModule());
            assertFalse(service.rules().villageModule());
            assertThrows(IllegalArgumentException.class, () -> service.setRoleCount("PYROMANIAC", 1));
            assertDoesNotThrow(() -> service.setRoleCount("RAVEN", 1));
        }
    }

    @Test
    void anOfficialLobbyCapturesItsModuleAndDeadlineBeforeLaterConfigEdits() {
        var yaml = officialConfig(true);
        yaml.set("express-pace", true);
        yaml.set("timers.baker", 4);
        try (var service = new ConfigService(yaml, new YamlConfiguration())) {
            var captured = service.rules();
            assertTrue(service.villageModule());
            assertTrue(captured.villageModule());
            yaml.set("village-module", false);
            yaml.set("timers.baker", 2);
            assertTrue(captured.villageModule());
            assertEquals(4, captured.duration("baker"));
            assertFalse(service.rules().villageModule());
            assertEquals(2, service.rules().duration("baker"));
            assertThrows(UnsupportedOperationException.class, () -> captured.timers().put("baker", 1));
        }
    }

    @Test
    void officialRoleEditingAndSnapshotsRequireTheExplicitModule() {
        var yaml = officialConfig(false);
        var roles = new YamlConfiguration();
        roles.createSection("thiercelieux.roles", Map.of("WEREWOLF", 1, "VILLAGER", 3, "RAVEN", 1, "PYROMANIAC", 1));
        try (var service = new ConfigService(yaml, roles)) {
            assertFalse(service.roleCounts().containsKey("PYROMANIAC"));
            assertThrows(IllegalArgumentException.class, service::compositionSnapshot);
            assertThrows(IllegalArgumentException.class, () -> service.setRoleCount("RAVEN", 1));
            assertThrows(IllegalArgumentException.class, () -> service.setRoleCount("PYROMANIAC", 1));
            yaml.set("village-module", true);
            assertDoesNotThrow(() -> service.setRoleCount("RAVEN", 1));
            assertDoesNotThrow(() -> service.setRoleCount("PYROMANIAC", 1));
            assertEquals(1, service.roleCounts().get("PYROMANIAC"));
            var snapshot = service.compositionSnapshot();
            VILLAGE_COMPOSITION.forEach((role, count) -> assertEquals(count, snapshot.get(role)));
            assertThrows(IllegalArgumentException.class, () -> service.setRoleCount("LITTLE_GIRL", 1));
            assertThrows(IllegalArgumentException.class, () -> service.setRoleCount("GYPSY", 1));
        }
    }

    @Test
    void configuredPresetTiersRespectTheSameModuleGate() {
        var yaml = officialConfig(true);
        var roles = new YamlConfiguration();
        roles.createSection("thiercelieux.presets.6", Map.of("WEREWOLF", 1, "VILLAGER", 3, "RAVEN", 1, "PYROMANIAC", 1));
        try (var service = new ConfigService(yaml, roles)) {
            var enabled = service.presetRoles(6);
            VILLAGE_COMPOSITION.forEach((role, count) -> assertEquals(count, enabled.get(role)));
            yaml.set("village-module", false);
            var disabled = service.presetRoles(6);
            assertEquals(0, disabled.getOrDefault(RoleId.PYROMANIAC, 0));
            assertEquals(0, disabled.getOrDefault(RoleId.RAVEN, 0));
            assertEquals(6, disabled.values().stream().mapToInt(Integer::intValue).sum());
        }
    }

    @Test
    void aSavedVillageCompositionCannotBeAppliedAfterTheModuleIsDisabled() {
        var yaml = officialConfig(true);
        var roles = new YamlConfiguration();
        try (var service = new ConfigService(yaml, roles)) {
            var saved = service.saveRoleComposition("Village", VILLAGE_COMPOSITION);
            assertEquals(saved, service.roleCompositions().getFirst());
            yaml.set("village-module", false);
            assertTrue(service.roleCompositions().isEmpty());
            String unchanged = roles.saveToString();
            assertThrows(IllegalArgumentException.class, () -> service.applyRoleComposition(saved));
            assertEquals(unchanged, roles.saveToString());
            yaml.set("village-module", true);
            service.applyRoleComposition(saved);
            assertEquals(1, service.roleCounts().get("PYROMANIAC"));
        }
    }

    @Test
    void acceleratedRulesPreserveTheCapturedModuleAndExplicitShortDeadlines() {
        var yaml = officialConfig(true);
        for (String key : Set.of("village-verdict", "baker", "pyromaniac")) yaml.set("accelerated-timers." + key, 1);
        var normal = GameRules.defaults().withRuleProfile(RuleProfile.THIERCELIEUX).withVillageModule(true);
        var fast = ConfigService.acceleratedRules(yaml, normal).withConnectedBotMinimums(Set.of());
        assertTrue(fast.villageModule());
        assertEquals(RuleProfile.THIERCELIEUX, fast.ruleProfile());
        for (String key : Set.of("village-verdict", "baker", "pyromaniac")) {
            assertEquals(1, fast.duration(key));
            for (Object invalid : new Object[]{0, 601, 1.5, "15"}) {
                var malformed = new YamlConfiguration();
                malformed.set("accelerated-timers." + key, invalid);
                assertThrows(IllegalArgumentException.class, () -> ConfigService.acceleratedRules(malformed, normal));
            }
        }
    }

    @Test
    void textualAndNumericValuesDoNotImplicitlyEnableTheModule() {
        for (Object value : new Object[]{"true", "yes", 1}) {
            var yaml = officialConfig(false);
            yaml.set("village-module", value);
            try (var service = new ConfigService(yaml, new YamlConfiguration())) {
                assertFalse(service.villageModule());
                assertFalse(service.rules().villageModule());
            }
        }
    }

    private static YamlConfiguration officialConfig(boolean module) {
        var yaml = new YamlConfiguration();
        yaml.set("rule-profile", "THIERCELIEUX");
        yaml.set("village-module", module);
        return yaml;
    }
}
