package fr.marcy.nocturne.game;

import java.util.List;

/** Server-owned choices; IDs are accepted only while present in the actor's current offer. */
public record VariantChoice(String id, String title, List<String> lore) {
    public VariantChoice { lore = List.copyOf(lore); }
    public VariantChoice(String id, String title, String detail) { this(id, title, List.of(detail)); }
}
