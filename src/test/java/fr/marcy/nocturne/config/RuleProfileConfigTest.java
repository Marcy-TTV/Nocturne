package fr.marcy.nocturne.config;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.role.RoleId;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RuleProfileConfigTest {
    @Test
    void missingProfileDefaultsToClassicAndMalformedProfilesFailClearly() throws Exception {
        var config = new YamlConfiguration();
        try (var service = new ConfigService(config, new YamlConfiguration())) {
            assertEquals(RuleProfile.CLASSIC, service.ruleProfile());
            assertEquals(RuleProfile.CLASSIC, service.rules().ruleProfile());
            config.set("rule-profile", " thiercelieux ");
            assertEquals(RuleProfile.THIERCELIEUX, service.rules().ruleProfile());
            config.set("rule-profile", "custom");
            assertThrows(IllegalArgumentException.class, service::rules);
            config.set("rule-profile", 42);
            assertThrows(IllegalArgumentException.class, service::ruleProfile);
            config.set("rule-profile", "");
            assertThrows(IllegalArgumentException.class, service::ruleProfile);
        }
    }

    @Test
    void configurationChangesCannotModifyExistingRulesOrLoseProfileInTestCopies() throws Exception {
        var config = yaml("rule-profile: THIERCELIEUX\nexpress-pace: true\ntimers: { fox: 23 }\naccelerated-timers: { scapegoat: 9, fox: 7 }");
        try (var service = new ConfigService(config, new YamlConfiguration())) {
            GameRules captured = service.rules();
            assertEquals(RuleProfile.THIERCELIEUX, captured.ruleProfile());
            assertEquals(23, captured.duration("fox"));
            var fast = ConfigService.acceleratedRules(config, captured);
            assertEquals(RuleProfile.THIERCELIEUX, fast.ruleProfile());
            assertEquals(9, fast.duration("scapegoat"));
            assertEquals(7, fast.duration("fox"));
            config.set("timers.fox", 34);
            assertEquals(23, captured.duration("fox"));
            service.setRuleProfile(RuleProfile.CLASSIC);
            assertEquals(RuleProfile.CLASSIC, service.rules().ruleProfile());
            assertEquals(RuleProfile.THIERCELIEUX, captured.ruleProfile());
        }
    }

    @Test
    void legacyCompositionsKeepClassicAndAreNotRewrittenByListing() throws Exception {
        var roles = yaml("""
                named-compositions:
                  ancienne:
                    name: Ancienne
                    roles: { VILLAGER: 5, WEREWOLF: 1 }
                """);
        String before = roles.saveToString();
        try (var service = new ConfigService(yaml("rule-profile: CLASSIC"), roles)) {
            var composition = service.roleCompositions().getFirst();
            assertEquals(RuleProfile.CLASSIC, composition.ruleProfile());
            assertEquals(before, roles.saveToString());
            service.setRuleProfile(RuleProfile.THIERCELIEUX);
            assertTrue(service.roleCompositions().isEmpty());
            service.setRuleProfile(RuleProfile.CLASSIC);
            service.applyRoleComposition(composition);
            assertEquals(RuleProfile.CLASSIC, service.ruleProfile());
            assertEquals(5, service.roleCounts().get("VILLAGER"));
            assertFalse(roles.isSet("named-compositions.ancienne.rule-profile"));
        }
    }

    @Test
    void officialCompositionRetainsItsProfileAcrossReloadAndRejectsStaleSelections() throws Exception {
        var config = yaml("rule-profile: THIERCELIEUX");
        var roles = yaml("thiercelieux: { roles: { VILLAGER: 3, WEREWOLF: 1, ELDER: 1, IDIOT: 1 } }");
        ConfigService.RoleComposition saved;
        try (var service = new ConfigService(config, roles)) {
            saved = service.saveRoleComposition("Veillée", service.compositionSnapshot());
            assertEquals(RuleProfile.THIERCELIEUX, saved.ruleProfile());
            assertNull(roles.get("named-compositions.veillée"));
            assertEquals("Veillée", roles.getString("thiercelieux.named-compositions.veillée.name"));
        }
        var reloaded = yaml(roles.saveToString());
        try (var service = new ConfigService(yaml("rule-profile: THIERCELIEUX"), reloaded)) {
            assertEquals(saved, service.roleCompositions().getFirst());
            service.applyRoleComposition(saved);
            assertEquals(RuleProfile.THIERCELIEUX, service.ruleProfile());
            assertEquals(1, service.compositionSnapshot().get(RoleId.ELDER));
            reloaded.set("thiercelieux.named-compositions.veillée.name", "Renommée");
            assertThrows(IllegalArgumentException.class, () -> service.applyRoleComposition(saved));
        }
    }

    @Test
    void profileSwitchesKeepIndependentDistributionsAndAllowSameCompositionName() throws Exception {
        var config = yaml("rule-profile: CLASSIC");
        var roles = yaml("""
                roles: { VILLAGER: 5, WEREWOLF: 1 }
                thiercelieux:
                  roles: { VILLAGER: 3, WEREWOLF: 1, ELDER: 1, IDIOT: 1 }
                """);
        try (var service = new ConfigService(config, roles)) {
            var classicSnapshot = service.compositionSnapshot();
            service.setRoleCount("VILLAGER", 4);
            service.setRoleCount("SEER", 1);
            var classicNamed = service.saveRoleComposition("Murmures", service.compositionSnapshot());
            assertEquals(RuleProfile.CLASSIC, classicNamed.ruleProfile());
            assertEquals(4, roles.getInt("roles.VILLAGER"));
            assertEquals(1, roles.getInt("roles.SEER"));

            service.setRuleProfile(RuleProfile.THIERCELIEUX);
            assertEquals(3, service.roleCounts().get("VILLAGER"));
            assertEquals(1, service.roleCounts().get("ELDER"));
            assertEquals(1, service.compositionSnapshot().get(RoleId.IDIOT));
            service.setRoleCount("VILLAGER", 4);
            var officialNamed = service.saveRoleComposition("Murmures", service.compositionSnapshot());
            assertEquals(RuleProfile.THIERCELIEUX, officialNamed.ruleProfile());
            assertEquals(1, service.roleCompositions().size());
            assertEquals("Murmures", roles.getString("thiercelieux.named-compositions.murmures.name"));

            service.setRuleProfile(RuleProfile.CLASSIC);
            assertEquals(4, service.roleCounts().get("VILLAGER"));
            assertEquals(1, service.roleCounts().get("SEER"));
            assertFalse(service.roleCounts().containsKey("ELDER"));
            assertThrows(IllegalArgumentException.class, () -> service.setRoleCount("ELDER", 2));
            assertEquals(classicSnapshot.get(RoleId.WEREWOLF), service.compositionSnapshot().get(RoleId.WEREWOLF));
            assertEquals(1, service.roleCompositions().size());
            assertEquals(RuleProfile.CLASSIC, service.roleCompositions().getFirst().ruleProfile());

            service.removeRoleComposition(classicNamed);
            assertNull(roles.getConfigurationSection("named-compositions.murmures"));
            assertEquals("Murmures", roles.getString("thiercelieux.named-compositions.murmures.name"));
        }
    }

    @Test
    void firstEditInUnconfiguredProfileSeedsOnlyItsOwnDefaultDistribution() throws Exception {
        var config = yaml("rule-profile: THIERCELIEUX");
        var roles = yaml("roles: { VILLAGER: 5, WEREWOLF: 1 }");
        try (var service = new ConfigService(config, roles)) {
            var before = service.roleCounts();
            assertEquals(8, before.values().stream().mapToInt(Integer::intValue).sum());
            assertFalse(roles.isSet("thiercelieux.roles"));
            service.setRoleCount("ELDER", 1);
            assertEquals(before.size(), service.roleCounts().size());
            assertEquals(1, service.roleCounts().get("ELDER"));
            service.setRoleCount("VILLAGER", before.get("VILLAGER") - 1);
            assertEquals(8, service.compositionSnapshot().values().stream().mapToInt(Integer::intValue).sum());
            assertEquals(5, roles.getInt("roles.VILLAGER"));
            assertEquals(1, roles.getInt("roles.WEREWOLF"));
            assertTrue(roles.isSet("thiercelieux.roles.VILLAGER"));
        }
    }

    @Test
    void classicPresetsDoNotBecomeOfficialPresetsImplicitly() throws Exception {
        var roles = yaml("""
                presets:
                  '6': { VILLAGER: 5, WEREWOLF: 1 }
                thiercelieux:
                  presets:
                    '6': { VILLAGER: 3, WEREWOLF: 1, ELDER: 1, IDIOT: 1 }
                """);
        try (var service = new ConfigService(new YamlConfiguration(), roles)) {
            assertEquals(5, service.presetRoles(6).get(RoleId.VILLAGER));
            service.setRuleProfile(RuleProfile.THIERCELIEUX);
            assertEquals(1, service.presetRoles(6).get(RoleId.ELDER));
            assertEquals(1, service.presetRoles(6).get(RoleId.IDIOT));
            service.setRuleProfile(RuleProfile.CLASSIC);
            assertEquals(0, service.presetRoles(6).getOrDefault(RoleId.ELDER, 0));
        }
    }

    @Test
    void savePromptCannotSilentlyReinterpretSnapshotAfterProfileChange() throws Exception {
        var roles = yaml("roles: { VILLAGER: 5, WEREWOLF: 1 }");
        try (var service = new ConfigService(new YamlConfiguration(), roles)) {
            var snapshot = service.compositionSnapshot();
            var profile = service.ruleProfile();
            service.setRuleProfile(RuleProfile.THIERCELIEUX);
            assertThrows(IllegalArgumentException.class, () -> service.saveRoleComposition("Ancienne", snapshot, profile));
            assertTrue(service.roleCompositions().isEmpty());
        }
    }

    private static YamlConfiguration yaml(String input) throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString(input);
        return yaml;
    }
}
