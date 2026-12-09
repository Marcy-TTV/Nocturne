package fr.marcy.nocturne.game;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable session rules: later admin edits cannot change an active game.
 */
public record GameRules(
        Map<String, Integer> timers,
        int minimumPlayers,
        int reconnectGraceSeconds,
        boolean accelerated,
        boolean devMode,
        boolean nightTactics,
        boolean tribunal,
        boolean councilEvents,
        RuleProfile ruleProfile,
        boolean villageModule,
        boolean nocturneVariants) {
    public static final String ACCELERATED_TEST_PROPERTY = "nocturne.acceleratedTest";

    private static final Map<String, Integer> DEFAULTS = Map.ofEntries(
            Map.entry("role-reveal", 12), Map.entry("night-transition", 8), Map.entry("cupid", 15),
            Map.entry("thief", 20), Map.entry("comedian", 20), Map.entry("wolf-dog", 15),
            Map.entry("wild-child", 20), Map.entry("infected-wolf", 15), Map.entry("servant", 15),
            Map.entry("colossus", 15), Map.entry("savant-monkey", 20), Map.entry("powerful-wolf-mother", 15),
            Map.entry("gypsy", 25), Map.entry("guard", 15), Map.entry("seer", 15), Map.entry("fox", 15), Map.entry("pack", 30),
            Map.entry("big-bad-wolf", 15), Map.entry("white-wolf", 15), Map.entry("witch", 20),
            Map.entry("flute-player", 20), Map.entry("raven", 15),
            Map.entry("village-verdict", 15), Map.entry("baker", 3), Map.entry("pyromaniac", 15),
            Map.entry("dawn", 8), Map.entry("mayor-election", 45), Map.entry("day-discussion", 120),
            Map.entry("day-vote", 75), Map.entry("tie-break", 20), Map.entry("shoot", 15),
            Map.entry("successor", 15), Map.entry("scapegoat", 25), Map.entry("game-end", 20));

    private static final Map<String, Integer> CONNECTED_BOT_MINIMUMS = Map.ofEntries(
            Map.entry("role-reveal", 2),
            Map.entry("night-transition", 2),
            Map.entry("dawn", 2),
            Map.entry("game-end", 2),
            Map.entry("day-discussion", 3),
            Map.entry("thief", 5),
            Map.entry("comedian", 5),
            Map.entry("wolf-dog", 4),
            Map.entry("wild-child", 5),
            Map.entry("infected-wolf", 4),
            Map.entry("servant", 4),
            Map.entry("colossus", 4),
            Map.entry("savant-monkey", 5),
            Map.entry("powerful-wolf-mother", 4),
            Map.entry("gypsy", 6), Map.entry("guard", 4),
            Map.entry("seer", 4),
            Map.entry("fox", 4),
            Map.entry("big-bad-wolf", 4),
            Map.entry("white-wolf", 4),
            Map.entry("flute-player", 5),
            Map.entry("raven", 4),
            Map.entry("tie-break", 4),
            Map.entry("shoot", 4),
            Map.entry("successor", 4),
            Map.entry("scapegoat", 5),
            Map.entry("cupid", 5),
            Map.entry("pack", 5),
            Map.entry("witch", 6),
            Map.entry("mayor-election", 6),
            Map.entry("day-vote", 6));

    public GameRules {
        Objects.requireNonNull(timers, "timers");
        Objects.requireNonNull(ruleProfile, "ruleProfile");
        villageModule = villageModule && ruleProfile == RuleProfile.THIERCELIEUX;
        nocturneVariants = nocturneVariants && ruleProfile == RuleProfile.THIERCELIEUX;
        int minAllowed = devMode ? 3 : 6;
        if (minimumPlayers < minAllowed || minimumPlayers > 24) {
            throw new IllegalArgumentException("Le minimum doit être compris entre " + minAllowed + " et 24.");
        }
        if (reconnectGraceSeconds < 5 || reconnectGraceSeconds > 600) {
            throw new IllegalArgumentException("Le délai de reconnexion doit être compris entre 5 et 600 secondes.");
        }
        Map<String, Integer> merged = new LinkedHashMap<>(accelerated ? fastTimers() : DEFAULTS);
        for (var entry : timers.entrySet()) {
            if (!DEFAULTS.containsKey(entry.getKey())) {
                throw new IllegalArgumentException("Durée inconnue : " + entry.getKey());
            }
            int n = entry.getValue();
            if (!accelerated) {
                int min = 5, max = 60;
                switch (entry.getKey()) {
                    case "baker" -> { min = 1; max = 5; }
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
    }

    public GameRules(Map<String, Integer> timers, int minimumPlayers, int reconnectGraceSeconds,
                     boolean accelerated, boolean devMode, boolean nightTactics, boolean tribunal,
                     boolean councilEvents, RuleProfile ruleProfile, boolean villageModule) {
        this(timers, minimumPlayers, reconnectGraceSeconds, accelerated, devMode, nightTactics,
                tribunal, councilEvents, ruleProfile, villageModule, false);
    }

    public GameRules withNocturneVariants(boolean enabled) {
        return new GameRules(timers, minimumPlayers, reconnectGraceSeconds, accelerated, devMode,
                nightTactics, tribunal, councilEvents, ruleProfile, villageModule, enabled);
    }

    public GameRules(Map<String, Integer> timers, int minimumPlayers, int reconnectGraceSeconds,
                     boolean accelerated, boolean devMode, boolean nightTactics, boolean tribunal,
                     boolean councilEvents, RuleProfile ruleProfile) {
        this(timers, minimumPlayers, reconnectGraceSeconds, accelerated, devMode, nightTactics, tribunal,
                councilEvents, ruleProfile, false);
    }

    public GameRules(Map<String, Integer> timers, int minimumPlayers, int reconnectGraceSeconds,
                     boolean accelerated, boolean devMode, boolean nightTactics, boolean tribunal, boolean councilEvents) {
        this(timers, minimumPlayers, reconnectGraceSeconds, accelerated, devMode, nightTactics, tribunal,
                councilEvents, RuleProfile.CLASSIC);
    }

    public GameRules withRuleProfile(RuleProfile profile) {
        return new GameRules(timers, minimumPlayers, reconnectGraceSeconds, accelerated, devMode, nightTactics,
                tribunal, councilEvents, profile, villageModule, nocturneVariants);
    }

    public GameRules withVillageModule(boolean enabled) {
        return new GameRules(timers, minimumPlayers, reconnectGraceSeconds, accelerated, devMode, nightTactics,
                tribunal, councilEvents, ruleProfile, enabled, nocturneVariants);
    }

    public GameRules(Map<String, Integer> timers, int minimumPlayers, int reconnectGraceSeconds, boolean accelerated, boolean devMode) {
        this(timers, minimumPlayers, reconnectGraceSeconds, accelerated, devMode, false);
    }

    public GameRules(Map<String, Integer> timers, int minimumPlayers, int reconnectGraceSeconds,
                     boolean accelerated, boolean devMode, boolean nightTactics) {
        this(timers, minimumPlayers, reconnectGraceSeconds, accelerated, devMode, nightTactics, false);
    }

    public GameRules(Map<String, Integer> timers, int minimumPlayers, int reconnectGraceSeconds,
                     boolean accelerated, boolean devMode, boolean nightTactics, boolean tribunal) {
        this(timers, minimumPlayers, reconnectGraceSeconds, accelerated, devMode, nightTactics, tribunal, false);
    }

    public GameRules withExpressPace() {
        Map<String, Integer> tempo = new LinkedHashMap<>(timers);
        Map.ofEntries(Map.entry("role-reveal", 8), Map.entry("night-transition", 4),
                Map.entry("dawn", 4), Map.entry("day-discussion", 42), Map.entry("mayor-election", 22),
                Map.entry("day-vote", 28), Map.entry("pack", 16), Map.entry("witch", 12),
                Map.entry("tie-break", 12), Map.entry("game-end", 10))
                .forEach((phase, limit) -> tempo.computeIfPresent(phase, (key, original) -> Math.min(original, limit)));
        return new GameRules(tempo, minimumPlayers, reconnectGraceSeconds, accelerated, devMode, nightTactics,
                tribunal, councilEvents, ruleProfile, villageModule, nocturneVariants);
    }

    public int nominationSeconds() {
        return accelerated ? Math.min(duration("day-vote"), 10) : Math.clamp(duration("day-vote") / 3, 12, 25);
    }

    public int defenseSeconds() {
        int voting = duration("day-vote");
        return accelerated ? Math.clamp(voting / 4, 1, 3) : Math.clamp(voting / 3, 8, 16);
    }

    public GameRules(Map<String, Integer> timers, int minimumPlayers, int reconnectGraceSeconds, boolean accelerated) {
        this(timers, minimumPlayers, reconnectGraceSeconds, accelerated, false);
    }

    public GameRules(Map<String, Integer> timers, int minimumPlayers, int reconnectGraceSeconds) {
        this(timers, minimumPlayers, reconnectGraceSeconds, false, false);
    }

    public static GameRules defaults() {
        return new GameRules(Map.of(), 6, 60, false, false);
    }

    public static GameRules acceleratedDefaults() {
        return new GameRules(Map.of(), 6, 5, true, false);
    }

    public static GameRules devRules(Map<String, Integer> timers, int minimumPlayers, int reconnectGraceSeconds, boolean accelerated) {
        return new GameRules(timers, minimumPlayers, reconnectGraceSeconds, accelerated, true);
    }

    public GameRules withConnectedBotMinimums(Set<String> explicitOverrides) {
        if (!accelerated) {
            return this;
        }
        Set<String> preserved = explicitOverrides == null ? Set.of() : explicitOverrides;
        Map<String, Integer> adjusted = new LinkedHashMap<>(timers);
        for (var entry : CONNECTED_BOT_MINIMUMS.entrySet()) {
            String key = entry.getKey();
            if (!preserved.contains(key)) {
                int floor = entry.getValue();
                if (adjusted.getOrDefault(key, 0) < floor) {
                    adjusted.put(key, floor);
                }
            }
        }
        return new GameRules(adjusted, minimumPlayers, reconnectGraceSeconds, true, devMode, nightTactics,
                tribunal, councilEvents, ruleProfile, villageModule, nocturneVariants);
    }

    private static Map<String, Integer> fastTimers() {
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
        return fast;
    }

    public int duration(String key) {
        return timers.get(key);
    }
}
