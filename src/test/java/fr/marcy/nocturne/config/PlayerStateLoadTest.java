package fr.marcy.nocturne.config;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class PlayerStateLoadTest {
    @TempDir Path directory;

    @Test void atomicRecoveryWriteReplacesTheWholeUtf8FileAndLeavesNoTemporary() throws Exception {
        Path path = directory.resolve("nested/player_state.yml");
        String original = "players: {}\n# état d’origine\n";
        ConfigService.atomicWrite(path, "ancienne capture".repeat(1000));
        ConfigService.atomicWrite(path, original);
        assertEquals(original, Files.readString(path));
        try (var entries = Files.list(path.getParent())) {
            assertEquals(java.util.List.of(path), entries.toList());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "players:\n  first: [unterminated", "players: []", "players:\n  first: corrupt"})
    void invalidRecoveryFileRemainsUntouched(String content) throws Exception {
        Path path = directory.resolve("player_state.yml");
        Files.writeString(path, content);

        assertThrows(IllegalStateException.class, () -> ConfigService.loadPlayerState(path));
        assertEquals(content, Files.readString(path));
    }

    @Test void loadsBundledEmptyAndExistingRecoveryFiles() throws Exception {
        var empty = ConfigService.loadPlayerState(Path.of("src/main/resources/player_state.yml"));
        assertTrue(empty.getConfigurationSection("players").getKeys(false).isEmpty());

        Path path = directory.resolve("player_state.yml");
        Files.writeString(path, """
                players:
                  00000000-0000-0000-0000-000000000001:
                    location:
                      world: maison
                """);
        var existing = ConfigService.loadPlayerState(path);
        assertEquals("maison", existing.getString("players.00000000-0000-0000-0000-000000000001.location.world"));
    }
}
