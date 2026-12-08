package fr.marcy.nocturne.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ResourcePackDistributionTest {
    @Test
    void bundledDefaultRequestsThePublicOptionalPackAndMatchesTheBundledZip() throws Exception {
        var config = new YamlConfiguration();
        config.loadFromString(Files.readString(Path.of("src/main/resources/config.yml")));

        assertTrue(config.getBoolean("resource-pack.enabled"));
        assertFalse(config.getBoolean("resource-pack.required"));
        assertTrue(config.getString("resource-pack.url", "").startsWith(
                "https://github.com/Marcy-TTV/Nocturne/releases/download/v1.0.0/"));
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
                    "The remote offer and the pack embedded in this build must identify the same bytes");
        }
    }
}
