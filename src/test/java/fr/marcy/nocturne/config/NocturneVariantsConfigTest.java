package fr.marcy.nocturne.config;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.connected.preset.ConnectedPreset;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.simulation.preset.PresetYaml;
import fr.marcy.nocturne.simulation.preset.SimulationPreset;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class NocturneVariantsConfigTest {
    private static final Map<RoleId, Integer> ROLES = Map.of(RoleId.WEREWOLF, 1, RoleId.GYPSY, 1, RoleId.VILLAGER, 4);

    @Test void optInCapturesRulesWithoutUnlockingLittleGirlAndRestoresSavedCompositions() {
        var yaml = new YamlConfiguration();
        yaml.set("rule-profile", "THIERCELIEUX");
        try (var service = new ConfigService(yaml, new YamlConfiguration())) {
            assertFalse(service.nocturneVariants());
            assertThrows(IllegalArgumentException.class, () -> service.setRoleCount("GYPSY", 1));
            yaml.set("nocturne-variants", true);
            assertDoesNotThrow(() -> service.setRoleCount("GYPSY", 1));
            assertThrows(IllegalArgumentException.class, () -> service.setRoleCount("LITTLE_GIRL", 1));
            var captured = service.rules();
            var saved = service.saveRoleComposition("Esprits", ROLES);
            assertTrue(ConfigService.acceleratedRules(yaml, captured).nocturneVariants());
            yaml.set("nocturne-variants", false);
            assertTrue(captured.nocturneVariants());
            assertFalse(service.rules().nocturneVariants());
            assertEquals(saved, service.roleCompositions().getFirst());
            service.applyRoleComposition(saved);
            assertTrue(service.nocturneVariants());
            for (Object invalid : new Object[]{"true", 1}) {
                yaml.set("nocturne-variants", invalid);
                assertFalse(service.nocturneVariants());
            }
            yaml.set("nocturne-variants", true);
            yaml.set("rule-profile", "CLASSIC");
            assertFalse(service.nocturneVariants());
        }
    }

    @Test void legacyCompositionWithoutModuleFieldsRemainsReadable() throws Exception {
        var yaml = new YamlConfiguration();
        yaml.set("rule-profile", "THIERCELIEUX");
        yaml.set("village-module", false);
        yaml.set("nocturne-variants", false);
        var roles = new YamlConfiguration();
        roles.loadFromString("thiercelieux:\n  named-compositions:\n    ancienne:\n      name: Ancienne\n      roles: { VILLAGER: 4, WEREWOLF: 1, GYPSY: 1 }\n");
        try (var service = new ConfigService(yaml, roles)) {
            var saved = service.roleCompositions().getFirst();
            assertTrue(saved.nocturneVariants());
            service.applyRoleComposition(saved);
            assertTrue(service.nocturneVariants());
            assertEquals(1, service.roleCounts().get("GYPSY"));
        }
    }

    @Test void savedAndConnectedPresetsValidateAgainstCapturedVariantRules() throws Exception {
        var rules = GameRules.defaults().withRuleProfile(RuleProfile.THIERCELIEUX).withNocturneVariants(true);
        var preset = SimulationPreset.builder().name("Esprits").participants(6).rules(rules)
                .composition(SimulationPreset.Composition.CUSTOM).roles(ROLES).build();
        assertTrue(preset.validationErrors().isEmpty(), preset.validationErrors().toString());
        var yaml = new YamlConfiguration();
        PresetYaml.write(yaml, preset);
        var reloaded = new YamlConfiguration();
        reloaded.loadFromString(yaml.saveToString());
        assertEquals(preset, PresetYaml.read(reloaded));
        var connected = ConnectedPreset.balanced("Esprits", 0, 6).withRoles(ROLES);
        assertTrue(connected.validationErrors(rules).isEmpty());
        assertFalse(connected.validationErrors(rules.withNocturneVariants(false)).isEmpty());
        yaml.set("rules.nocturne-variants", null);
        assertFalse(PresetYaml.read(yaml).rules().nocturneVariants());
        assertFalse(PresetYaml.read(yaml).validationErrors().isEmpty());
        for (Object invalid : new Object[]{"true", 1}) {
            yaml.set("rules.nocturne-variants", invalid);
            assertThrows(IllegalArgumentException.class, () -> PresetYaml.read(yaml));
        }
    }
}
