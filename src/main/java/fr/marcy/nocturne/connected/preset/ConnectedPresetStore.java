package fr.marcy.nocturne.connected.preset;

import fr.marcy.nocturne.config.ConfigService;
import fr.marcy.nocturne.connected.preset.ConnectedPreset.BotSlot;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** Stores test configurations without modifying the normal roles or the engine diagnostic presets. */
public final class ConnectedPresetStore {
    private static final List<ConnectedPreset> DEFAULTS = templates();
    private final Path path;
    private final Logger logger;
    private Map<String, ConnectedPreset> entries = new LinkedHashMap<>();
    private boolean readOnly;

    public ConnectedPresetStore(Path dataDirectory, Logger logger) {
        this.path = dataDirectory.resolve("connected-bot-presets.yml");
        this.logger = logger;
        load();
    }

    private static List<ConnectedPreset> templates() {
        Map<RoleId, Integer> interactions = new EnumMap<>(new RoleAssignmentService().preset(12));
        interactions.merge(RoleId.VILLAGER, -1, Integer::sum);
        interactions.put(RoleId.RAVEN, 1);
        var controlled = ConnectedPreset.balanced("Partie contrôlée", 1, 11);
        var slots = new ArrayList<>(controlled.bots());
        slots.set(0, new BotSlot("", null, false));
        return List.of(
                ConnectedPreset.balanced("Partie classique", 1, 11),
                ConnectedPreset.balanced("Partie personnalisée", 1, 11).withRoles(new RoleAssignmentService().preset(12)),
                ConnectedPreset.balanced("Test d’un rôle", 1, 11).withHostRole(RoleId.SEER),
                ConnectedPreset.balanced("Test des interactions", 1, 11).withRoles(interactions),
                controlled.withBots(slots),
                ConnectedPreset.balanced("Bots autonomes", 0, 12));
    }

    public List<ConnectedPreset> defaults() { return DEFAULTS; }
    public List<ConnectedPreset> custom() { return List.copyOf(entries.values()); }

    public void save(ConnectedPreset preset, String previousName) {
        ensureWritable();
        var errors = preset.validationErrors(6);
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join("\n", errors));
        String name = key(preset.name());
        String previous = previousName == null ? null : key(previousName);
        if (previous != null && !entries.containsKey(previous)) throw new IllegalArgumentException("Ce preset a été supprimé.");
        if (reserved(name) || (entries.containsKey(name) && !name.equals(previous))) {
            throw new IllegalArgumentException("Ce nom est déjà utilisé.");
        }
        var updated = new LinkedHashMap<>(entries);
        if (previous != null) updated.remove(previous);
        updated.put(name, preset);
        commit(updated);
    }

    public void delete(String name) {
        ensureWritable();
        var updated = new LinkedHashMap<>(entries);
        if (updated.remove(key(name)) == null) throw new IllegalArgumentException("Ce preset a déjà été supprimé.");
        commit(updated);
    }

    private static String key(String name) { return name.toLowerCase(Locale.ROOT); }
    private static boolean reserved(String name) { return DEFAULTS.stream().anyMatch(preset -> key(preset.name()).equals(name)); }

    private void ensureWritable() {
        if (readOnly) throw new IllegalStateException("Le fichier des presets est illisible. Il a été conservé.");
    }

    private void commit(Map<String, ConnectedPreset> updated) {
        var yaml = new YamlConfiguration();
        var presets = yaml.createSection("presets");
        int number = 0;
        for (ConnectedPreset preset : updated.values()) write(presets.createSection("preset-" + ++number), preset);
        try {
            ConfigService.atomicWrite(path, yaml.saveToString());
        } catch (IOException error) {
            logger.log(Level.SEVERE, "Sauvegarde des presets de partie avec bots impossible.", error);
            throw new IllegalStateException("Impossible d’enregistrer le preset.", error);
        }
        entries = updated;
    }

    private void load() {
        if (Files.notExists(path)) return;
        var yaml = new YamlConfiguration();
        try {
            yaml.load(path.toFile());
            ConfigurationSection root = section(yaml, "presets");
            var loaded = new LinkedHashMap<String, ConnectedPreset>();
            for (String index : root.getKeys(false)) {
                var preset = read(section(root, index));
                var errors = preset.validationErrors(6);
                if (!errors.isEmpty()) throw new IllegalArgumentException(preset.name() + " · " + String.join(" ", errors));
                String name = key(preset.name());
                if (reserved(name) || loaded.putIfAbsent(name, preset) != null) throw new IllegalArgumentException("Nom de preset en double : " + preset.name());
            }
            entries = loaded;
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException error) {
            readOnly = true;
            logger.log(Level.SEVERE, "Lecture des presets de partie avec bots impossible. Fichier conservé.", error);
        }
    }

    private static void write(ConfigurationSection yaml, ConnectedPreset preset) {
        yaml.set("name", preset.name());
        yaml.set("humans", preset.humans());
        yaml.set("behavior", preset.behavior().name());
        yaml.set("seed", preset.seed());
        yaml.set("host-role", preset.hostRole() == null ? null : preset.hostRole().name());
        var bots = yaml.createSection("bots");
        int number = 0;
        for (BotSlot bot : preset.bots()) {
            var slot = bots.createSection("bot-" + ++number);
            slot.set("account", bot.account());
            slot.set("role", bot.role() == null ? null : bot.role().name());
            slot.set("automatic", bot.automatic());
        }
        var counts = yaml.createSection("roles");
        preset.roles().forEach((role, count) -> counts.set(role.name(), count));
        var humans = yaml.createSection("human-roles");
        preset.humanRoles().forEach((account, role) -> humans.set(account, role.name()));
    }

    private static ConnectedPreset read(ConfigurationSection yaml) {
        var bots = new ArrayList<BotSlot>();
        var slots = section(yaml, "bots");
        for (String id : slots.getKeys(false)) {
            var bot = section(slots, id);
            if (!bot.isBoolean("automatic")) throw new IllegalArgumentException("Mode du bot invalide : " + id);
            bots.add(new BotSlot(string(bot, "account"), optionalRole(bot, "role"), bot.getBoolean("automatic")));
        }
        var counts = new EnumMap<RoleId, Integer>(RoleId.class);
        var roles = section(yaml, "roles");
        for (String role : roles.getKeys(false)) counts.put(RoleId.valueOf(role), integer(roles, role));
        var humans = new LinkedHashMap<String, RoleId>();
        var humanRoles = section(yaml, "human-roles");
        for (String account : humanRoles.getKeys(false)) humans.put(account, RoleId.valueOf(string(humanRoles, account)));
        Object value = yaml.get("seed");
        Long seed = null;
        if (value != null) {
            if (!(value instanceof Long || value instanceof Integer)) throw new IllegalArgumentException("Seed invalide.");
            seed = ((Number) value).longValue();
        }
        return new ConnectedPreset(string(yaml, "name"), integer(yaml, "humans"), bots, counts, optionalRole(yaml, "host-role"),
                humans, BotBehavior.valueOf(string(yaml, "behavior")), seed);
    }

    private static ConfigurationSection section(ConfigurationSection parent, String name) {
        var section = parent.getConfigurationSection(name);
        if (section == null) throw new IllegalArgumentException("Section requise : " + name);
        return section;
    }

    private static String string(ConfigurationSection section, String name) {
        if (!section.isString(name)) throw new IllegalArgumentException("Texte requis : " + name);
        return section.getString(name);
    }

    private static int integer(ConfigurationSection section, String name) {
        if (!section.isInt(name)) throw new IllegalArgumentException("Entier requis : " + name);
        return section.getInt(name);
    }

    private static RoleId optionalRole(ConfigurationSection section, String name) {
        return section.contains(name) ? RoleId.valueOf(string(section, name)) : null;
    }
}
