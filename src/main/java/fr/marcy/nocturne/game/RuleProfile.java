package fr.marcy.nocturne.game;

import java.util.Locale;

/** Selected before attribution; legacy sessions and compositions remain Classic. */
public enum RuleProfile {
    CLASSIC("Classique V9.1"),
    THIERCELIEUX("Thiercelieux");

    private final String displayName;

    RuleProfile(String displayName) { this.displayName = displayName; }

    public String displayName() { return displayName; }

    public static RuleProfile parse(String value) {
        if (value == null) return CLASSIC;
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Profil de règles inconnu : choisissez CLASSIC ou THIERCELIEUX.");
        }
    }
}
