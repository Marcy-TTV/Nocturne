package fr.marcy.nocturne.presentation;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PanoramaMessagesTest {
    private YamlConfiguration defaults() throws Exception {
        try (var reader = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream("/messages_fr.yml")), StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        }
    }

    @Test void shippedCaptionsFitWithoutEllipsis() throws Exception {
        var config = defaults();
        for (String suffix : List.of("landmark-subtitle", "moon.subtitle", "cathedral.subtitle", "crypt.subtitle",
                "rampart.subtitle", "mill.subtitle", "council.subtitle", "market.subtitle", "stands.subtitle")) {
            String key = "panorama." + suffix;
            var caption = MiniMessage.miniMessage().deserialize(Objects.requireNonNull(config.getString(key)));
            assertTrue(TextLayout.width(caption) <= TextLayout.SUBTITLE, key);
            var plain = PlainTextComponentSerializer.plainText();
            assertEquals(plain.serialize(caption), plain.serialize(TextLayout.singleLine(caption, TextLayout.SUBTITLE)), key);
        }
    }

    @Test void existingDefaultsUpgradeButCustomTranslationsRemain() throws Exception {
        var config = new YamlConfiguration();
        config.set("panorama.mill.subtitle", "<gray>Le chemin des champs mène au village.</gray>");
        config.set("panorama.market.subtitle", "<gold>Mon marché.</gold>");
        var defaults = defaults();
        config.setDefaults(defaults);
        PanoramaMessages.upgrade(config, defaults);
        assertEquals(defaults.getString("panorama.mill.subtitle"), config.getString("panorama.mill.subtitle"));
        assertEquals("<gold>Mon marché.</gold>", config.getString("panorama.market.subtitle"));
        PanoramaMessages.upgrade(config, defaults);
        assertEquals(defaults.getString("panorama.mill.subtitle"), config.getString("panorama.mill.subtitle"));
    }
}
