package fr.marcy.nocturne.simulation.preset;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.role.RoleId;
import org.bukkit.configuration.ConfigurationSection;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** The same configuration snapshot is stored in presets and in replayable reports. */
public final class PresetYaml {
    private PresetYaml() {}

    public static void write(ConfigurationSection section, SimulationPreset preset) {
        section.set("name", preset.name());
        section.set("participants", preset.participants());
        section.set("human", preset.human());
        section.set("speed", preset.speed());
        section.set("runs", preset.runs());
        section.set("seed", preset.seed());
        section.set("behavior", preset.behavior().name());
        section.set("composition", preset.composition().name());
        section.set("interactive", preset.interactive());
        section.set("stop-on-error", preset.stopOnError());
        section.set("profile", preset.profile().name());
        var roles = section.createSection("roles");
        preset.roles().forEach((role, amount) -> roles.set(role.name(), amount));
        var rules = section.createSection("rules");
        rules.set("minimum-players", preset.rules().minimumPlayers());
        rules.set("reconnect-grace-seconds", preset.rules().reconnectGraceSeconds());
        rules.set("accelerated", preset.rules().accelerated());
        rules.set("dev-mode", preset.rules().devMode());
        rules.set("rule-profile", preset.rules().ruleProfile().name());
        if (preset.rules().nocturneVariants()) rules.set("nocturne-variants", true);
        if (preset.rules().villageModule()) rules.set("village-module", true);
        if (preset.rules().nightTactics()) rules.set("night-tactics", true);
        if (preset.rules().tribunal()) rules.set("tribunal", true);
        if (preset.rules().councilEvents()) rules.set("council-events", true);
        rules.createSection("timers", preset.rules().timers());
    }

    public static SimulationPreset read(ConfigurationSection section) {
        var roleSection = requiredSection(section, "roles");
        var roles = new EnumMap<RoleId, Integer>(RoleId.class);
        for (String key : roleSection.getKeys(false)) roles.put(RoleId.valueOf(key), integer(roleSection, key));
        var ruleSection = requiredSection(section, "rules");
        var timerSection = requiredSection(ruleSection, "timers");
        Map<String, Integer> timers = new LinkedHashMap<>();
        for (String key : timerSection.getKeys(false)) timers.put(key, integer(timerSection, key));
        int minimum = integer(ruleSection, "minimum-players");
        int grace = integer(ruleSection, "reconnect-grace-seconds");
        boolean devMode = ruleSection.contains("dev-mode") ? bool(ruleSection, "dev-mode") : minimum < 6;
        boolean nightTactics = ruleSection.contains("night-tactics") && bool(ruleSection, "night-tactics");
        boolean tribunal = ruleSection.contains("tribunal") && bool(ruleSection, "tribunal");
        boolean councilEvents = ruleSection.contains("council-events") && bool(ruleSection, "council-events");
        RuleProfile ruleProfile = ruleSection.contains("rule-profile")
                ? RuleProfile.parse(string(ruleSection, "rule-profile")) : RuleProfile.CLASSIC;
        boolean villageModule = ruleSection.contains("village-module") && bool(ruleSection, "village-module");
        boolean variants = ruleSection.contains("nocturne-variants") && bool(ruleSection, "nocturne-variants");
        GameRules rules;
        if (ruleSection.contains("accelerated")) {
            rules = new GameRules(timers, minimum, grace, bool(ruleSection, "accelerated"), devMode, nightTactics,
                    tribunal, councilEvents, ruleProfile, villageModule, variants);
        } else {
            try {
                rules = new GameRules(timers, minimum, grace, false, devMode, nightTactics, tribunal, councilEvents,
                        ruleProfile, villageModule, variants);
            } catch (IllegalArgumentException normalRulesError) {
                rules = new GameRules(timers, minimum, grace, true, devMode, nightTactics, tribunal, councilEvents,
                        ruleProfile, villageModule, variants);
            }
        }
        return SimulationPreset.builder()
                .name(string(section, "name"))
                .participants(integer(section, "participants"))
                .human(bool(section, "human"))
                .rules(rules)
                .speed(integer(section, "speed"))
                .runs(integer(section, "runs"))
                .seed(section.contains("seed") ? longValue(section, "seed") : null)
                .behavior(SimulationPreset.BotBehavior.valueOf(string(section, "behavior")))
                .composition(SimulationPreset.Composition.valueOf(string(section, "composition")))
                .roles(roles)
                .interactive(bool(section, "interactive"))
                .stopOnError(bool(section, "stop-on-error"))
                .profile(SimulationPreset.Profile.valueOf(string(section, "profile")))
                .build();
    }

    private static ConfigurationSection requiredSection(ConfigurationSection section, String key) {
        var value = section.getConfigurationSection(key);
        if (value == null) throw invalid(key);
        return value;
    }

    private static String string(ConfigurationSection section, String key) {
        if (section.get(key) instanceof String value) return value;
        throw invalid(key);
    }

    private static boolean bool(ConfigurationSection section, String key) {
        if (section.get(key) instanceof Boolean value) return value;
        throw invalid(key);
    }

    private static int integer(ConfigurationSection section, String key) {
        long value = longValue(section, key);
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) throw invalid(key);
        return (int) value;
    }

    private static long longValue(ConfigurationSection section, String key) {
        return switch (section.get(key)) {
            case Byte value -> value.longValue();
            case Short value -> value.longValue();
            case Integer value -> value.longValue();
            case Long value -> value;
            case null, default -> throw invalid(key);
        };
    }

    private static IllegalArgumentException invalid(String key) {
        return new IllegalArgumentException("Paramètre de simulation invalide ou manquant : " + key);
    }
}
