package fr.marcy.nocturne.simulation.preset;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.RuleProfile;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VillagePresetYamlTest {
    @Test
    void normalAndAcceleratedPresetsRoundTripTheirExactProfileModuleAndTimers() throws Exception {
        for (boolean accelerated : new boolean[]{false, true}) {
            var rules = new GameRules(Map.of("baker", 4), 8, 90, accelerated, false, true, true, true,
                    RuleProfile.THIERCELIEUX, true);
            var preset = SimulationPreset.builder().name("Village").participants(8).rules(rules).seed(42L).build();
            var yaml = new YamlConfiguration();
            PresetYaml.write(yaml, preset);
            assertEquals("THIERCELIEUX", yaml.getString("rules.rule-profile"));
            assertTrue(yaml.getBoolean("rules.village-module"));
            var reloaded = new YamlConfiguration();
            reloaded.loadFromString(yaml.saveToString());
            assertEquals(preset, PresetYaml.read(reloaded));
        }
    }

    @Test
    void legacyPresetsWithoutProfileOrModuleRemainClassic() {
        var yaml = saved(GameRules.defaults());
        yaml.set("rules.rule-profile", null);
        yaml.set("rules.village-module", null);
        yaml.set("rules.accelerated", null);
        var loaded = PresetYaml.read(yaml).rules();
        assertEquals(RuleProfile.CLASSIC, loaded.ruleProfile());
        assertFalse(loaded.villageModule());
        assertFalse(loaded.accelerated());
    }

    @Test
    void legacyAcceleratedDetectionRetainsTheExplicitProfileAndModule() {
        var yaml = saved(GameRules.acceleratedDefaults().withRuleProfile(RuleProfile.THIERCELIEUX).withVillageModule(true));
        yaml.set("rules.accelerated", null);
        var loaded = PresetYaml.read(yaml).rules();
        assertTrue(loaded.accelerated());
        assertTrue(loaded.villageModule());
        assertEquals(RuleProfile.THIERCELIEUX, loaded.ruleProfile());
        assertEquals(2, loaded.duration("pyromaniac"));
    }

    @Test
    void officialPresetsWithoutModuleRemainOptOutAndClassicCannotEnableIt() {
        var yaml = saved(GameRules.defaults().withRuleProfile(RuleProfile.THIERCELIEUX));
        assertFalse(PresetYaml.read(yaml).rules().villageModule());
        yaml.set("rules.rule-profile", "CLASSIC");
        yaml.set("rules.village-module", true);
        var loaded = PresetYaml.read(yaml).rules();
        assertEquals(RuleProfile.CLASSIC, loaded.ruleProfile());
        assertFalse(loaded.villageModule());
    }

    @Test
    void malformedModuleAndProfileValuesCannotChangeTheSnapshot() {
        for (Object value : new Object[]{"true", 1}) {
            var yaml = saved(GameRules.defaults());
            yaml.set("rules.village-module", value);
            assertThrows(IllegalArgumentException.class, () -> PresetYaml.read(yaml));
        }
        for (Object value : new Object[]{true, 1, "unknown"}) {
            var yaml = saved(GameRules.defaults());
            yaml.set("rules.rule-profile", value);
            assertThrows(IllegalArgumentException.class, () -> PresetYaml.read(yaml));
        }
    }

    private static YamlConfiguration saved(GameRules rules) {
        var yaml = new YamlConfiguration();
        PresetYaml.write(yaml, SimulationPreset.builder().rules(rules).build());
        return yaml;
    }
}
