package fr.marcy.nocturne.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.zip.ZipInputStream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ResourcePackDistributionTest {
    @Test
    void bundledDefaultKeepsTheCorrectedPackLocalUntilItsPublicAssetExists() throws Exception {
        var config = new YamlConfiguration();
        config.loadFromString(Files.readString(Path.of("src/main/resources/config.yml")));

        assertFalse(config.getBoolean("resource-pack.enabled"));
        assertTrue(config.getBoolean("resource-pack.local-test"));
        assertFalse(config.getBoolean("resource-pack.required"));
        assertEquals("", config.getString("resource-pack.url", ""));
        String configuredSha1 = config.getString("resource-pack.sha1", "");
        assertTrue(configuredSha1.matches("[a-f0-9]{40}"));

        try (var stream = getClass().getClassLoader()
                .getResourceAsStream("pack/Nocturne-resource-pack.zip")) {
            assertNotNull(stream, "The distributable ZIP must be embedded in the plugin JAR");
            byte[] archive = stream.readAllBytes();
            assertTrue(archive.length > 0);
            assertEquals("PK", new String(archive, 0, 2, java.nio.charset.StandardCharsets.US_ASCII));
            String bundledSha1 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(archive));
            assertEquals(configuredSha1, bundledSha1,
                    "The configured local pack digest must identify the embedded corrected bytes");
            try (var zip = new ZipInputStream(new java.io.ByteArrayInputStream(archive))) {
                var entries = new java.util.HashSet<String>();
                for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) entries.add(entry.getName());
                assertTrue(entries.contains("assets/nocturne/items/gypsy.json"));
                assertTrue(entries.contains("assets/nocturne/models/item/gypsy.json"));
                assertTrue(entries.contains("assets/nocturne/textures/item/gypsy.png"));
            }
        }
    }
}
