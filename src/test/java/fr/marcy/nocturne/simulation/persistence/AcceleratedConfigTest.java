package fr.marcy.nocturne.config;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.persistence.StatsService;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AcceleratedConfigTest {
    @Test void preservesLegacyShortOverridesBeforeNormalTimersAreClamped() throws Exception {
        var config = new YamlConfiguration();
        config.loadFromString("timers: {day-discussion: 3, pack: 7, unknown: 2}");
        assertEquals(Map.of("day-discussion", 3, "pack", 7), ConfigService.legacyAcceleratedTimers(config));
        config.set("timers.day-discussion", 30);
        assertTrue(ConfigService.legacyAcceleratedTimers(config).isEmpty());
    }

    @Test void readsSeparateYamlOverridesAndPreservesLobbyAndReconnectSettings() throws Exception {
        var config = new YamlConfiguration();
        config.loadFromString("timers: {day-discussion: 120}\naccelerated-timers: {day-discussion: 3, pack: 7}");
        var normal = new GameRules(Map.of("pack", 31), 9, 54);
        var fast = ConfigService.acceleratedRules(config, normal);
        assertTrue(fast.accelerated());
        assertEquals(3, fast.duration("day-discussion"));
        assertEquals(7, fast.duration("pack"));
        assertEquals(1, fast.duration("dawn"));
        assertEquals(9, fast.minimumPlayers());
        assertEquals(54, fast.reconnectGraceSeconds());
        assertEquals(31, normal.duration("pack"));
        assertFalse(normal.accelerated());
        config.set("accelerated-timers.pack", 1.5);
        assertThrows(IllegalArgumentException.class, () -> ConfigService.acceleratedRules(config, normal));
    }

    @Test void connectedBotsDisabledByDefaultAndEnabledViaConfigOrJvmProperty() throws Exception {
        String previous = System.getProperty("nocturne.localOfflineBots");
        System.clearProperty("nocturne.localOfflineBots");
        try {
            var defaultConfig = new YamlConfiguration();
            defaultConfig.loadFromString(Files.readString(Path.of("src/main/resources/config.yml"), StandardCharsets.UTF_8));
            try (var service = new ConfigService(defaultConfig, new YamlConfiguration())) {
                assertFalse(service.connectedBotsEnabled(), "BotBridge doit être désactivé par défaut en production");
                assertTrue(service.autoJoinServer(), "dedicated-auto-join doit être actif par défaut");

                defaultConfig.set("dedicated-auto-join", false);
                assertFalse(service.autoJoinServer());

                defaultConfig.set("connected-bots.enabled", true);
                assertTrue(service.connectedBotsEnabled());

                defaultConfig.set("connected-bots.enabled", false);
                defaultConfig.set("allowOfflineBotsOnMainServer", true);
                assertTrue(service.connectedBotsEnabled());

                defaultConfig.set("allowOfflineBotsOnMainServer", false);
                assertFalse(service.connectedBotsEnabled());

                System.setProperty("nocturne.localOfflineBots", "true");
                assertTrue(service.connectedBotsEnabled(), "La propriété JVM nocturne.localOfflineBots doit activer le pont local");
            }
        } finally {
            if (previous == null) System.clearProperty("nocturne.localOfflineBots");
            else System.setProperty("nocturne.localOfflineBots", previous);
        }
    }

    @Test void presetRolesReadsYamlTiersAndCompletesIntermediateCountsWithVillagers() throws Exception {
        var rolesYaml = new YamlConfiguration();
        rolesYaml.loadFromString("""
                presets:
                  '6': { VILLAGER: 3, WEREWOLF: 1, SEER: 1, WITCH: 1 }
                  '8': { VILLAGER: 3, WEREWOLF: 2, SEER: 1, WITCH: 1, HUNTER: 1 }
                """);
        try (var service = new ConfigService(new YamlConfiguration(), rolesYaml)) {
            Map<RoleId, Integer> eight = service.presetRoles(8);
            assertEquals(3, eight.get(RoleId.VILLAGER));
            assertEquals(2, eight.get(RoleId.WEREWOLF));
            assertEquals(1, eight.get(RoleId.HUNTER));
            assertEquals(0, eight.getOrDefault(RoleId.GUARD, 0));

            Map<RoleId, Integer> ten = service.presetRoles(10);
            assertEquals(5, ten.get(RoleId.VILLAGER));
            assertEquals(2, ten.get(RoleId.WEREWOLF));
            assertEquals(1, ten.get(RoleId.HUNTER));
            assertEquals(10, ten.values().stream().mapToInt(Integer::intValue).sum());
        }

        var bundledRoles = new YamlConfiguration();
        bundledRoles.loadFromString(Files.readString(Path.of("src/main/resources/roles.yml"), StandardCharsets.UTF_8));
        try (var bundledService = new ConfigService(new YamlConfiguration(), bundledRoles);
             var emptyService = new ConfigService(new YamlConfiguration(), new YamlConfiguration())) {
            for (int size : new int[]{6, 8, 12, 16, 20, 24}) {
                assertEquals(size, bundledService.presetRoles(size).values().stream().mapToInt(Integer::intValue).sum());
                assertEquals(bundledService.presetRoles(size), emptyService.presetRoles(size));
            }
        }
    }

    @Test void connectedTestRulesAppliesSafeBotMinimumsWithoutOverwritingExplicitKeys() throws Exception {
        String previous = System.getProperty(GameRules.ACCELERATED_TEST_PROPERTY);
        System.clearProperty(GameRules.ACCELERATED_TEST_PROPERTY);
        try {
            var config = new YamlConfiguration();
            config.loadFromString("""
                    minimum-players: 6
                    reconnect-grace-seconds: 45
                    accelerated-test: true
                    accelerated-timers:
                      pack: 3
                    """);
            try (var service = new ConfigService(config, new YamlConfiguration())) {
                GameRules rules = service.connectedTestRules();
                assertTrue(rules.accelerated());
                assertEquals(3, rules.duration("pack"));
                assertTrue(rules.duration("witch") >= 6);
                assertTrue(rules.duration("cupid") >= 5);
                assertTrue(rules.duration("dawn") >= 2);
                assertEquals(45, rules.reconnectGraceSeconds());
            }
        } finally {
            if (previous == null) System.clearProperty(GameRules.ACCELERATED_TEST_PROPERTY);
            else System.setProperty(GameRules.ACCELERATED_TEST_PROPERTY, previous);
        }
    }

    @Test void statsListAllMergesLobbyAndOfflineEntriesInDescendingOrder() throws Exception {
        UUID aliceId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID zoeId = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID anonId = UUID.fromString("abcdef12-0000-0000-0000-000000000003");
        UUID bobId = UUID.fromString("00000000-0000-0000-0000-000000000004");

        var statsYaml = new YamlConfiguration();
        statsYaml.loadFromString("""
                players:
                  %s:
                    last-name: AncienNom
                    played: 6
                    wins: 4
                    village-wins: 3
                    wolf-wins: 1
                    individual-wins: 0
                    votes: 14
                  %s:
                    last-name: Zoe
                    played: 5
                    wins: 4
                    village-wins: 2
                    wolf-wins: 1
                    individual-wins: 1
                    votes: 11
                  %s:
                    played: 2
                    wins: 1
                    votes: 3
                """.formatted(aliceId, zoeId, anonId));

        try (var configService = new ConfigService(new YamlConfiguration(), new YamlConfiguration(), statsYaml)) {
            var stats = new StatsService(null, configService);
            List<StatsService.PlayerStats> list = stats.listAll(List.of(
                    new Participant(aliceId, "Alice"),
                    new Participant(bobId, "Bob")));

            assertEquals(4, list.size());
            assertEquals("Alice", list.get(0).name());
            assertTrue(list.get(0).onlineInLobby());
            assertEquals(4L, list.get(0).wins());
            assertEquals(6L, list.get(0).played());

            assertEquals("Zoe", list.get(1).name());
            assertFalse(list.get(1).onlineInLobby());
            assertEquals(4L, list.get(1).wins());
            assertEquals(5L, list.get(1).played());

            assertEquals("abcdef12", list.get(2).name());
            assertFalse(list.get(2).onlineInLobby());
            assertEquals(1L, list.get(2).wins());

            assertEquals("Bob", list.get(3).name());
            assertTrue(list.get(3).onlineInLobby());
            assertEquals(0L, list.get(3).played());
        }
    }

    @Test void pluginManifestExposesNocturneJoinAndLeaveToRegularPlayers() throws Exception {
        var pluginYaml = new YamlConfiguration();
        pluginYaml.loadFromString(Files.readString(Path.of("src/main/resources/plugin.yml"), StandardCharsets.UTF_8));
        var commandSection = pluginYaml.getConfigurationSection("commands.nocturne");
        assertNotNull(commandSection);
        assertNull(commandSection.get("permission"), "La commande racine /nocturne ne doit pas bloquer join/leave côté Brigadier");
        assertEquals("/nocturne <join|leave|journal|admin|test>", commandSection.getString("usage"));
    }
}
