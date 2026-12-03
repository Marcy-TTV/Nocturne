package fr.marcy.nocturne.presentation;

import java.util.List;
import java.util.Objects;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TextLayoutTest {
    private static String plain(Component text) {
        return PlainTextComponentSerializer.plainText().serialize(text);
    }

    @Test void measuresAccentsBoldAndNarrowGlyphsRatherThanCharacterCounts() {
        assertEquals(TextLayout.width(Component.text("été")), TextLayout.width(Component.text("e\u0301te\u0301")));
        assertTrue(TextLayout.width(Component.text("iiiiiiii")) < TextLayout.width(Component.text("WWWWWWWW")));
        assertTrue(TextLayout.width(Component.text("Étoile").decorate(TextDecoration.BOLD)) > TextLayout.width(Component.text("Étoile")));
    }

    @Test void wrapsLongStyledMessagesWithoutDroppingNamesOrClickEvents() {
        String name = "Marcy_Très_Long";
        Component message = MiniMessage.miniMessage().deserialize("<gold><bold><name></bold> protège le village. " +
                "À l’aube, les habitants ouvrent leur Journal.</gold>", Placeholder.unparsed("name", name))
                .clickEvent(ClickEvent.runCommand("/nocturne test"))
                .hoverEvent(HoverEvent.showText(Component.text("Ouvrir le laboratoire")));
        var lines = TextLayout.wrap(message, 110);
        assertTrue(lines.size() > 2);
        assertTrue(lines.stream().allMatch(line -> TextLayout.width(line) <= 110));
        assertEquals(plain(message), String.join(" ", lines.stream().map(TextLayoutTest::plain).toList()));
        assertTrue(lines.stream().flatMap(line -> line.children().stream()).allMatch(child ->
                NamedTextColor.GOLD.equals(child.color()) && message.clickEvent().equals(child.clickEvent())
                        && message.hoverEvent().equals(child.hoverEvent())));
        assertEquals(TextDecoration.State.TRUE, lines.getFirst().children().getFirst().decoration(TextDecoration.BOLD));
    }

    @Test void splitsAnUnbreakableWordWithoutDamagingUnicode() {
        String word = "É🦊".repeat(150);
        var lines = TextLayout.wrap(Component.text(word), TextLayout.CHAT);
        assertEquals(word, String.join("", lines.stream().map(TextLayoutTest::plain).toList()));
        assertTrue(lines.stream().allMatch(line -> TextLayout.width(line) <= TextLayout.CHAT));
    }

    @Test void roleAndOpeningAnnouncementsFitAndAreDequeuedInOrder() {
        YamlConfiguration config;
        try (var reader = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream("/messages_fr.yml")),
                StandardCharsets.UTF_8)) {
            config = YamlConfiguration.loadConfiguration(reader);
        } catch (java.io.IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
        var existingFile = new YamlConfiguration();
        existingFile.setDefaults(config);
        assertEquals(config.getString("role.hint"), existingFile.getString("role.hint"));
        var mini = MiniMessage.miniMessage();
        String role = config.getString("roles.WHITE_WOLF.name");
        var roleName = mini.deserialize(config.getString("role.title"), Placeholder.unparsed("role", role));
        assertTrue(TextLayout.width(roleName) > TextLayout.TITLE);
        var opening = TitleSequence.pages(mini.deserialize(config.getString("role.label")), roleName);
        var night = TitleSequence.pages(mini.deserialize(config.getString("night.title"), Placeholder.unparsed("night", "1")),
                mini.deserialize(config.getString("night.subtitle")));
        assertEquals(1, opening.size());
        assertTrue(night.size() <= 3);
        for (var page : java.util.stream.Stream.concat(opening.stream(), night.stream()).toList()) {
            assertTrue(TextLayout.width(page.title()) <= TextLayout.TITLE);
            assertTrue(TextLayout.width(page.subtitle()) <= TextLayout.SUBTITLE);
        }
        var sequence = new TitleSequence();
        assertTrue(sequence.enqueue(opening));
        assertEquals(opening.getFirst(), sequence.next());
        assertTrue(sequence.enqueue(night));
        var tooLong = TitleSequence.pages(Component.text("Annonce"), Component.text("Récit ".repeat(300)));
        assertFalse(sequence.enqueue(tooLong));
        for (var page : night) assertEquals(page, sequence.next());
        assertNull(sequence.next());
        var description = config.getString("roles.WHITE_WOLF.description");
        var full = mini.deserialize(config.getString("role.assigned"), Placeholder.unparsed("role", role),
                Placeholder.unparsed("description", description));
        assertEquals("Votre rôle : " + role + ". " + description,
                String.join(" ", TextLayout.wrap(full, TextLayout.CHAT).stream().map(TextLayoutTest::plain).toList()));
    }

    @Test void preservesShortComponentsAndExplicitLineBreaks() {
        Component link = Component.text("  Journal  ", NamedTextColor.GOLD).clickEvent(ClickEvent.runCommand("/nocturne test"));
        assertEquals(List.of(link), TextLayout.wrap(link, TextLayout.CHAT));
        var lines = TextLayout.wrap(Component.text("Aube\r\n\r\nNuit\n"), TextLayout.CHAT);
        assertEquals(List.of("Aube", "", "Nuit", ""), lines.stream().map(TextLayoutTest::plain).toList());
    }

    @Test void cinematicsFitAnAcceleratedPhaseAndRemainBriefInNormalPlay() {
        var accelerated = TitleSequence.cinematicTimes(1);
        assertEquals(1000, accelerated.fadeIn().plus(accelerated.stay()).plus(accelerated.fadeOut()).toMillis());
        var normal = TitleSequence.cinematicTimes(20);
        assertEquals(3200, normal.fadeIn().plus(normal.stay()).plus(normal.fadeOut()).toMillis());
        assertFalse(TitleSequence.cinematicTimes(0).stay().isNegative());
    }
}
