package fr.marcy.nocturne.presentation;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class FinaleMessagesTest {
    @Test
    void solitaryFinalesHaveReadableNamedTitlesWithinTheExistingCinematicLayout() throws java.io.IOException {
        YamlConfiguration messages;
        try (var reader = new InputStreamReader(Objects.requireNonNull(
                getClass().getResourceAsStream("/messages_fr.yml")), StandardCharsets.UTF_8)) {
            messages = YamlConfiguration.loadConfiguration(reader);
        }
        var expected = Map.of("angel", "L’ANGE", "flute-player", "LE JOUEUR DE FLÛTE",
                "abominable-sectarian", "L’ABOMINABLE SECTAIRE");
        for (var entry : expected.entrySet()) {
            String title = messages.getString("end." + entry.getKey());
            assertNotNull(title, entry.getKey());
            Component rendered = MiniMessage.miniMessage().deserialize(title);
            assertEquals(entry.getValue(), PlainTextComponentSerializer.plainText().serialize(rendered));
            var pages = TitleSequence.pages(rendered, Component.empty());
            assertFalse(pages.isEmpty());
            assertTrue(pages.stream().allMatch(page -> TextLayout.width(page.title()) <= TextLayout.TITLE));
        }
    }
}
