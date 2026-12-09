package fr.marcy.nocturne.simulation.preset;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

/** A detached draft or saved preset. A run validates the draft before starting the engine. */
public record SimulationPreset(String name, int participants, boolean human, GameRules rules,
                               int speed, int runs, Long seed, BotBehavior behavior,
                               Composition composition, Map<RoleId, Integer> roles,
                               boolean interactive, boolean stopOnError, Profile profile) {
    public static final int MAX_SPEED = 100;
    public static final int MAX_RUNS = 100;

    public enum BotBehavior { RANDOM, STANDARD, STRATEGIC, SCRIPTED }
    public enum Composition { BALANCED, RANDOM, CUSTOM }
    public enum Profile { GAME, ROLES, VICTORY, EXTREME }

    public SimulationPreset {
        name = checkedName(name);
        Objects.requireNonNull(rules, "rules");
        Objects.requireNonNull(behavior, "behavior");
        Objects.requireNonNull(composition, "composition");
        Objects.requireNonNull(profile, "profile");
        EnumMap<RoleId, Integer> copy = new EnumMap<>(RoleId.class);
        copy.putAll(Objects.requireNonNull(roles, "roles"));
        copy.forEach((role, amount) -> Objects.requireNonNull(amount, role.name()));
        roles = Collections.unmodifiableMap(copy);
    }

    private RoleRegistry registry() {
        return new RoleRegistry(rules.ruleProfile(), rules.villageModule(), rules.nocturneVariants());
    }

    public int bots() { return participants - (human ? 1 : 0); }

    public Map<RoleId, Integer> roleCounts(long actualSeed) {
        var assignment = new RoleAssignmentService(registry());
        return switch (composition) {
            case CUSTOM -> roles;
            case BALANCED -> assignment.preset(participants);
            case RANDOM -> randomComposition(assignment, actualSeed);
        };
    }

    private Map<RoleId, Integer> randomComposition(RoleAssignmentService assignment, long actualSeed) {
        int wolves = assignment.preset(participants).get(RoleId.WEREWOLF);
        var random = new Random(actualSeed);
        // This historical validation tool keeps its Classic deck and seeded shuffle.
        var eligible = new ArrayList<>(new RoleRegistry().all().stream().map(role -> role.id()).toList());
        eligible.remove(RoleId.VILLAGER);
        eligible.remove(RoleId.WEREWOLF);
        Collections.shuffle(eligible, random);
        var result = new EnumMap<RoleId, Integer>(RoleId.class);
        result.put(RoleId.WEREWOLF, wolves);
        int available = participants - wolves;
        for (RoleId role : eligible) {
            if (available <= 1) break;
            if (random.nextBoolean()) {
                result.put(role, 1);
                available--;
            }
        }
        result.put(RoleId.VILLAGER, available);
        return Collections.unmodifiableMap(result);
    }

    public List<String> validationErrors() {
        List<String> errors = new ArrayList<>();
        if (participants < 6 || participants > 24) {
            errors.add("Le nombre de participants doit être compris entre 6 et 24.");
        } else {
            var assignment = new RoleAssignmentService(registry());
            errors.addAll(assignment.validate(roleCounts(seed == null ? 0L : seed), participants, rules.minimumPlayers()));
        }
        if (speed < 1 || speed > MAX_SPEED) errors.add("La vitesse doit être comprise entre ×1 et ×" + MAX_SPEED + ".");
        if (runs < 1 || runs > MAX_RUNS) errors.add("Le nombre de parties doit être compris entre 1 et " + MAX_RUNS + ".");
        if (human && profile != Profile.GAME) errors.add("Les suites de scénarios s'exécutent sans joueur humain.");
        return List.copyOf(errors);
    }

    public SimulationPreset withName(String newName) { return toBuilder().name(newName).build(); }

    public static String checkedName(String name) {
        if (name == null) throw new IllegalArgumentException("Le nom du preset est obligatoire.");
        String normalized = Normalizer.normalize(name.strip(), Normalizer.Form.NFC);
        if (!normalized.matches("[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N} '_’\\-]{0,35}")) {
            throw new IllegalArgumentException("Utilise de 1 à 36 caractères : lettres, chiffres, espaces, tirets ou apostrophes.");
        }
        return normalized;
    }

    static String nameKey(String name) { return checkedName(name).toLowerCase(Locale.ROOT); }

    public static GameRules minimalRules() {
        Map<String, Integer> timers = new LinkedHashMap<>();
        for (String phase : GameRules.defaults().timers().keySet()) {
            int seconds = switch (phase) {
                case "role-reveal", "night-transition", "dawn", "game-end" -> 3;
                case "day-discussion" -> 30;
                case "mayor-election", "day-vote" -> 20;
                default -> 5;
            };
            timers.put(phase, seconds);
        }
        return new GameRules(timers, 6, 60);
    }

    public static Builder builder() { return new Builder(); }
    public Builder toBuilder() { return new Builder(this); }

    public static final class Builder {
        private String name = "Mon preset";
        private int participants = 8;
        private boolean human;
        private GameRules rules = GameRules.defaults();
        private int speed = 1;
        private int runs = 1;
        private Long seed;
        private BotBehavior behavior = BotBehavior.STANDARD;
        private Composition composition = Composition.BALANCED;
        private Map<RoleId, Integer> roles = Map.of();
        private boolean interactive;
        private boolean stopOnError = true;
        private Profile profile = Profile.GAME;

        private Builder() {}

        private Builder(SimulationPreset preset) {
            name = preset.name();
            participants = preset.participants();
            human = preset.human();
            rules = preset.rules();
            speed = preset.speed();
            runs = preset.runs();
            seed = preset.seed();
            behavior = preset.behavior();
            composition = preset.composition();
            roles = preset.roles();
            interactive = preset.interactive();
            stopOnError = preset.stopOnError();
            profile = preset.profile();
        }

        public Builder name(String value) { name = value; return this; }
        public Builder participants(int value) { participants = value; return this; }
        public Builder human(boolean value) { human = value; return this; }
        public Builder rules(GameRules value) { rules = value; return this; }
        public Builder speed(int value) { speed = value; return this; }
        public Builder runs(int value) { runs = value; return this; }
        public Builder seed(Long value) { seed = value; return this; }
        public Builder behavior(BotBehavior value) { behavior = value; return this; }
        public Builder composition(Composition value) { composition = value; return this; }
        public Builder roles(Map<RoleId, Integer> value) { roles = value; return this; }
        public Builder interactive(boolean value) { interactive = value; return this; }
        public Builder stopOnError(boolean value) { stopOnError = value; return this; }
        public Builder profile(Profile value) { profile = value; return this; }

        public SimulationPreset build() {
            return new SimulationPreset(name, participants, human, rules, speed, runs, seed, behavior,
                    composition, roles, interactive, stopOnError, profile);
        }
    }
}
