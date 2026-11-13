package fr.marcy.nocturne.game;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable session rules: later admin edits cannot change an active game.
 */
public record GameRules(Map<String, Integer> timers, int minimumPlayers, int reconnectGraceSeconds, boolean accelerated) {
    public static final String ACCELERATED_TEST_PROPERTY = "nocturne.acceleratedTest";

    private static final Map<String, Integer> DEFAULTS = Map.ofEntries(
            Map.entry("role-reveal", 12), Map.entry("night-transition", 8), Map.entry("cupid", 15),
            Map.entry("guard", 15), Map.entry("seer", 15), Map.entry("pack", 30),
            Map.entry("white-wolf", 15), Map.entry("witch", 20), Map.entry("raven", 15),
            Map.entry("dawn", 8), Map.entry("mayor-election", 45), Map.entry("day-discussion", 120),
            Map.entry("day-vote", 75), Map.entry("tie-break", 20), Map.entry("shoot", 15),
            Map.entry("successor", 15), Map.entry("game-end", 20));

    public GameRules {
        if (minimumPlayers < 6 || minimumPlayers > 24) {
            throw new IllegalArgumentException("Le minimum doit être compris entre 6 et 24.");
        }
        if (reconnectGraceSeconds < 5 || reconnectGraceSeconds > 600) {
            throw new IllegalArgumentException("Le délai de reconnexion doit être compris entre 5 et 600 secondes.");
        }
        boolean isFast = accelerated || Boolean.getBoolean(ACCELERATED_TEST_PROPERTY);
        Map<String, Integer> merged = new LinkedHashMap<>(DEFAULTS);
        for (var entry : timers.entrySet()) {
            if (!DEFAULTS.containsKey(entry.getKey())) {
                throw new IllegalArgumentException("Durée inconnue : " + entry.getKey());
            }
            int n = entry.getValue();
            if (!isFast) {
                int min = 5, max = 60;
                switch (entry.getKey()) {
                    case "day-discussion" -> { min = 30; max = 300; }
                    case "day-vote", "mayor-election" -> { min = 20; max = 180; }
                    case "role-reveal", "night-transition", "dawn", "game-end" -> { min = 3; max = 30; }
                    default -> { }
                }
                if (n < min || n > max) {
                    throw new IllegalArgumentException("Durée invalide pour " + entry.getKey() + " : " + min + " à " + max + " secondes.");
                }
            } else {
                if (n < 1 || n > 600) {
                    throw new IllegalArgumentException("Durée accélérée invalide pour " + entry.getKey() + " : 1 à 600 secondes.");
                }
            }
            merged.put(entry.getKey(), n);
        }
        timers = Map.copyOf(merged);
        accelerated = isFast;
    }

    public GameRules(Map<String, Integer> timers, int minimumPlayers, int reconnectGraceSeconds) {
        this(timers, minimumPlayers, reconnectGraceSeconds, false);
    }

    public static GameRules defaults() {
        return new GameRules(Map.of(), 6, 60, false);
    }

    public static GameRules acceleratedDefaults() {
        Map<String, Integer> fast = new LinkedHashMap<>();
        for (String key : DEFAULTS.keySet()) {
            int duration = switch (key) {
                case "role-reveal", "night-transition", "dawn", "game-end" -> 1;
                case "day-discussion" -> 2;
                case "mayor-election", "day-vote", "tie-break" -> 2;
                default -> 2;
            };
            fast.put(key, duration);
        }
        return new GameRules(fast, 6, 5, true);
    }

    public int duration(String key) {
        return timers.get(key);
    }
}
