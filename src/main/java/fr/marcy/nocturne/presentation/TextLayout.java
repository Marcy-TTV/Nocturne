package fr.marcy.nocturne.presentation;

import java.text.BreakIterator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/** Conservative estimates in default-font pixels, before Minecraft scales each surface. */
public final class TextLayout {
    public static final int TITLE = 88;
    public static final int SUBTITLE = 146;
    public static final int CHAT = 230;
    public static final int INVENTORY = 164;
    public static final int ITEM_NAME = 196;
    public static final int LORE = 196;
    public static final int STATUS = 172;

    private TextLayout() {}

    private record Part(Component component, int width, boolean space, boolean newline) {}

    public static int width(Component text) {
        return parts(text).stream().mapToInt(Part::width).sum();
    }

    public static Component singleLine(Component text, int limit) {
        var lines = wrap(text, limit);
        if (lines.size() == 1 && width(lines.getFirst()) <= limit) return lines.getFirst();
        var ellipsis = Component.text("…");
        int room = limit - width(ellipsis);
        if (room < 1) return Component.empty();
        var first = wrap(text, room).getFirst();
        return width(first) <= room ? first.append(ellipsis) : ellipsis;
    }

    public static List<Component> wrap(Component text, int limit) {
        if (limit < 1) throw new IllegalArgumentException("La largeur doit être positive.");
        var parts = parts(text);
        if (parts.stream().noneMatch(Part::newline) && parts.stream().mapToInt(Part::width).sum() <= limit) {
            return List.of(text);
        }
        List<Component> lines = new ArrayList<>();
        List<Part> line = new ArrayList<>();
        List<Part> spaces = new ArrayList<>();
        int used = 0;
        for (int i = 0; i < parts.size();) {
            Part part = parts.get(i);
            if (part.newline()) {
                lines.add(join(line));
                line.clear();
                spaces.clear();
                used = 0;
                i++;
            } else if (part.space()) {
                spaces.add(part);
                i++;
            } else {
                int end = i;
                int word = 0;
                while (end < parts.size() && !parts.get(end).space() && !parts.get(end).newline()) word += parts.get(end++).width();
                int gap = line.isEmpty() ? 0 : spaces.stream().mapToInt(Part::width).sum();
                if (!line.isEmpty() && used + gap + word > limit) {
                    lines.add(join(line));
                    line.clear();
                    used = 0;
                } else if (!line.isEmpty()) {
                    line.addAll(spaces);
                    used += gap;
                }
                spaces.clear();
                while (i < end) {
                    Part glyph = parts.get(i++);
                    if (!line.isEmpty() && used + glyph.width() > limit) {
                        lines.add(join(line));
                        line.clear();
                        used = 0;
                    }
                    line.add(glyph);
                    used += glyph.width();
                }
            }
        }
        if (!line.isEmpty() || lines.isEmpty() || parts.getLast().newline()) lines.add(join(line));
        return List.copyOf(lines);
    }

    private static Component join(List<Part> line) {
        var result = Component.text();
        // Consolidate consecutive glyphs with the same style to keep network payloads small.
        StringBuilder run = new StringBuilder();
        Style style = null;
        for (var part : line) {
            if (part.component() instanceof TextComponent text) {
                if (style != null && !style.equals(text.style())) {
                    result.append(Component.text(run.toString(), style));
                    run.setLength(0);
                }
                style = text.style();
                run.append(text.content());
            } else {
                if (style != null) result.append(Component.text(run.toString(), style));
                run.setLength(0);
                style = null;
                result.append(part.component());
            }
        }
        if (style != null) result.append(Component.text(run.toString(), style));
        return result.build();
    }

    private static List<Part> parts(Component text) {
        List<Part> parts = new ArrayList<>();
        collect(text, Style.empty(), parts);
        return parts;
    }

    private static void collect(Component component, Style parent, List<Part> parts) {
        Style style = component.style().merge(parent, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        if (component instanceof TextComponent text) {
            String content = text.content();
            var breaks = BreakIterator.getCharacterInstance(Locale.ROOT);
            breaks.setText(content);
            for (int start = breaks.first(), end = breaks.next(); end != BreakIterator.DONE; start = end, end = breaks.next()) {
                String glyph = content.substring(start, end);
                int cp = glyph.codePointAt(0);
                boolean newline = cp == '\n' || cp == '\r' || cp == 0x85 || cp == 0x2028 || cp == 0x2029;
                boolean space = !newline && Character.isWhitespace(cp);
                parts.add(new Part(Component.text(glyph, style), newline ? 0 : glyphWidth(glyph, style), space, newline));
            }
        } else {
            // A translation/keybind resolves on the client. Preserve the component instead of flattening it.
            var atomic = component.children(List.of()).style(style);
            String plain = PlainTextComponentSerializer.plainText().serialize(atomic);
            parts.add(new Part(atomic, Math.max(12, glyphWidth(plain, style)), false, false));
        }
        for (Component child : component.children()) collect(child, style, parts);
    }

    private static int glyphWidth(String glyph, Style style) {
        boolean bold = style.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE;
        return Normalizer.normalize(glyph, Normalizer.Form.NFD).codePoints().map(cp -> {
            if (Character.getType(cp) == Character.NON_SPACING_MARK || cp == 0x200D) return 0;
            int width;
            if (cp == ' ') width = 4;
            else if ("!.,:;i|'".indexOf(cp) >= 0) width = 2;
            else if ("l`".indexOf(cp) >= 0) width = 3;
            else if ("I[]t\"(){}*".indexOf(cp) >= 0) width = 4;
            else if ("fk<>".indexOf(cp) >= 0) width = 5;
            else if (cp >= 0x2E80) width = 10;
            else width = 6;
            return width + (bold && cp != ' ' ? 1 : 0);
        }).sum();
    }
}
