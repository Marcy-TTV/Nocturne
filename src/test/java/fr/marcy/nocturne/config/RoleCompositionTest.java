package fr.marcy.nocturne.config;

import fr.marcy.nocturne.role.RoleId;
import java.nio.file.Path;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoleCompositionTest {
    @Test
    void namedCompositionsSurviveYamlReloadWithoutChangingNumberedPresets(@TempDir Path folder) throws Exception {
        var roles = yaml("""
                roles: { VILLAGER: 4, WEREWOLF: 1, WITCH: 1 }
                presets:
                  '6': { VILLAGER: 3, WEREWOLF: 1, SEER: 1, GUARD: 1 }
                """);
        Path disk = folder.resolve("roles.yml");
        try (var service = new ConfigService(new YamlConfiguration(), roles)) {
            var snapshot = service.compositionSnapshot();
            service.setRoleCount("WITCH", 0);
            service.setRoleCount("VILLAGER", 5);
            var saved = service.saveRoleComposition("  Veillée d’Été  ", snapshot);
            assertEquals("Veillée d’Été", saved.name());
            assertEquals(saved, service.saveRoleComposition("VEILLÉE D’ÉTÉ", snapshot));
            assertEquals(0, service.roleCounts().get("WITCH"));
            ConfigService.atomicWrite(disk, roles.saveToString());
        }
        var reloaded = new YamlConfiguration();
        reloaded.load(disk.toFile());
        try (var service = new ConfigService(new YamlConfiguration(), reloaded)) {
            var saved = service.roleCompositions().getFirst();
            assertEquals("Veillée d’Été", saved.name());
            assertEquals(6, saved.size());
            service.applyRoleComposition(saved);
            assertEquals(1, service.roleCounts().get("WITCH"));
            assertEquals(4, service.roleCounts().get("VILLAGER"));
            assertEquals(1, service.presetRoles(6).get(RoleId.GUARD));
            service.removeRoleComposition(saved);
            assertTrue(service.roleCompositions().isEmpty());
            assertEquals(1, service.roleCounts().get("WITCH"));
        }
    }

    @Test
    void invalidNamesCorruptCompositionsAndStaleSelectionsCannotChangeTheDistribution() throws Exception {
        var roles = yaml("""
                roles: { VILLAGER: 5, WEREWOLF: 1 }
                named-compositions:
                  abîmée:
                    name: Abîmée
                    roles: { VILLAGER: 5.5, WEREWOLF: 1 }
                """);
        try (var service = new ConfigService(new YamlConfiguration(), roles)) {
            var snapshot = service.compositionSnapshot();
            assertTrue(service.roleCompositions().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> service.saveRoleComposition("a.b", snapshot));
            assertThrows(IllegalArgumentException.class, () -> service.saveRoleComposition("Rôles en double",
                    Map.of(RoleId.VILLAGER, 3, RoleId.WEREWOLF, 1, RoleId.SEER, 2)));
            var displayed = service.saveRoleComposition("Les brumes", snapshot);
            var newCounts = Map.of(RoleId.VILLAGER, 4, RoleId.WEREWOLF, 1, RoleId.SEER, 1);
            assertThrows(IllegalArgumentException.class, () -> service.saveRoleComposition("LES BRUMES", newCounts));
            service.removeRoleComposition(displayed);
            service.saveRoleComposition("Les brumes", newCounts);
            assertThrows(IllegalArgumentException.class, () -> service.applyRoleComposition(displayed));
            assertThrows(IllegalArgumentException.class, () -> service.removeRoleComposition(displayed));
            assertEquals(snapshot, service.compositionSnapshot());
            assertFalse(service.roleCompositions().isEmpty());
        }
    }

    private static YamlConfiguration yaml(String input) throws Exception {
        var result = new YamlConfiguration();
        result.loadFromString(input);
        return result;
    }
}
