package fr.marcy.nocturne.config;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutionException;

/** YAML is touched on the server thread; immutable serialized snapshots are written in order. */
public final class ConfigService implements AutoCloseable {
    private final JavaPlugin plugin;
    private final Map<String, YamlConfiguration> files = new LinkedHashMap<>();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Nocturne-configuration");
        thread.setDaemon(true);
        return thread;
    });
    private boolean closed;

    public ConfigService(JavaPlugin plugin) { this.plugin = plugin; }

    ConfigService(YamlConfiguration configYaml, YamlConfiguration rolesYaml) {
        this(configYaml, rolesYaml, new YamlConfiguration());
    }

    ConfigService(YamlConfiguration configYaml, YamlConfiguration rolesYaml, YamlConfiguration statsYaml) {
        this.plugin = null;
        files.put("config.yml", configYaml == null ? new YamlConfiguration() : configYaml);
        files.put("roles.yml", rolesYaml == null ? new YamlConfiguration() : rolesYaml);
        files.put("stats.yml", statsYaml == null ? new YamlConfiguration() : statsYaml);
        files.put("arenas.yml", new YamlConfiguration());
        files.put("player_state.yml", new YamlConfiguration());
    }

    public void load() {
        plugin.getDataFolder().mkdirs();
        for (String name : new String[]{"config.yml", "roles.yml", "arenas.yml", "stats.yml", "player_state.yml"}) {
            Path path = plugin.getDataFolder().toPath().resolve(name);
            if (!Files.exists(path)) plugin.saveResource(name, false);
            YamlConfiguration yaml = name.equals("player_state.yml")
                    ? loadPlayerState(path) : YamlConfiguration.loadConfiguration(path.toFile());
            files.put(name, yaml);
        }
        validate();
    }

    static YamlConfiguration loadPlayerState(Path path) {
        var yaml = new YamlConfiguration();
        try {
            // The Bukkit convenience loader returns an empty configuration after a read or parse failure.
            yaml.load(path.toFile());
        } catch (IOException | InvalidConfigurationException error) {
            throw new IllegalStateException("Impossible de lire player_state.yml ; réparez la sauvegarde avant de redémarrer Nocturne.", error);
        }
        var players = yaml.getConfigurationSection("players");
        if (players == null || players.getKeys(false).stream().anyMatch(key -> !players.isConfigurationSection(key))) {
            throw new IllegalStateException("Structure invalide dans player_state.yml ; réparez la sauvegarde avant de redémarrer Nocturne.");
        }
        return yaml;
    }

    private void validate() {
        clamp("minimum-players", 6, 24, 6);
        clamp("maximum-players", 6, 24, 24);
        clamp("reconnect-grace-seconds", 5, 600, 60);
        clamp("effects-intensity", 0, 3, 1);
        clamp("soundtrack-volume", 0, 100, 75);
        validateTimers();
        String url = config().getString("resource-pack.url", "");
        String sha1 = config().getString("resource-pack.sha1", "");
        if (config().getBoolean("resource-pack.enabled") && (!url.startsWith("https://") || !sha1.matches("[a-fA-F0-9]{40}"))) {
            config().set("resource-pack.enabled", false);
            plugin.getLogger().warning("Pack désactivé : URL HTTPS et empreinte SHA-1 de 40 caractères obligatoires.");
        }
        for (String key : roleCounts().keySet()) {
            int amount = roles().getInt("roles." + key);
            if (amount < 0 || amount > 24) {
                roles().set("roles." + key, Math.max(0, Math.min(24, amount)));
                plugin.getLogger().warning("Quantité de rôle corrigée : " + key);
            }
        }
    }

    private void clamp(String key, int min, int max, int fallback) {
        Object raw = config().get(key);
        int value = config().getInt(key, fallback);
        if (raw != null && !(raw instanceof Number)) {
            config().set(key, fallback);
            plugin.getLogger().warning("Paramètre non numérique remplacé par " + fallback + " : " + key);
            return;
        }
        if (value < min || value > max) {
            config().set(key, Math.max(min, Math.min(max, value)));
            plugin.getLogger().warning("Paramètre hors limites corrigé : " + key);
        }
    }

    private void validateTimers() {
        Map<String, Integer> defaults = GameRules.defaults().timers();
        var section = config().getConfigurationSection("timers");
        if (section == null) {
            config().createSection("timers", defaults);
            plugin.getLogger().warning("Durées absentes ou invalides : valeurs par défaut chargées.");
            return;
        }
        if (acceleratedRequested() && !config().contains("accelerated-timers")) {
            Map<String, Integer> legacy = legacyAcceleratedTimers(config());
            if (!legacy.isEmpty()) config().createSection("accelerated-timers", legacy);
        }
        for (String key : java.util.Set.copyOf(section.getKeys(false))) {
            if (!defaults.containsKey(key)) {
                plugin.getLogger().warning("Durée inconnue ignorée : timers." + key);
                section.set(key, null);
            }
        }
        defaults.forEach((key, fallback) -> {
            int min = 5, max = 60;
            switch (key) {
                case "day-discussion" -> { min = 30; max = 300; }
                case "day-vote", "mayor-election" -> { min = 20; max = 180; }
                case "role-reveal", "night-transition", "dawn", "game-end" -> { min = 3; max = 30; }
                default -> { }
            }
            Object raw = section.get(key);
            if (!(raw instanceof Number number) || !Double.isFinite(number.doubleValue())
                    || number.doubleValue() != Math.rint(number.doubleValue())) {
                if (raw != null) plugin.getLogger().warning("Durée non entière remplacée par " + fallback + " s : timers." + key);
                section.set(key, fallback);
            } else {
                int value = number.intValue();
                int corrected = Math.max(min, Math.min(max, value));
                if (value != corrected) plugin.getLogger().warning("Durée hors limites corrigée (" + min + " à " + max + " s) : timers." + key);
                section.set(key, corrected);
            }
        });
    }

    public YamlConfiguration config() { return files.get("config.yml"); }
    public YamlConfiguration roles() { return files.get("roles.yml"); }
    public YamlConfiguration arenas() { return files.get("arenas.yml"); }
    public YamlConfiguration stats() { return files.get("stats.yml"); }
    public YamlConfiguration playerState() { return files.get("player_state.yml"); }
    public boolean bool(String key, boolean fallback) {
        YamlConfiguration cfg = config();
        return cfg == null ? fallback : cfg.getBoolean(key, fallback);
    }
    public int integer(String key, int fallback) {
        YamlConfiguration cfg = config();
        return cfg == null ? fallback : cfg.getInt(key, fallback);
    }
    public void set(String key, Object value) { config().set(key, value); }

    public boolean autoJoinServer() { return bool("dedicated-auto-join", true); }

    public boolean connectedBotsEnabled() {
        return Boolean.getBoolean("nocturne.localOfflineBots")
                || bool("connected-bots.enabled", false)
                || bool("allowOfflineBotsOnMainServer", false);
    }

    public GameRules rules() {
        Map<String, Integer> timers = new LinkedHashMap<>();
        var section = config().getConfigurationSection("timers");
        if (section != null) for (String key : section.getKeys(false)) timers.put(key, section.getInt(key));
        GameRules rules = new GameRules(timers, integer("minimum-players", 6), integer("reconnect-grace-seconds", 60),
                false, false, bool("night-tactics", false), bool("tribunal", false), bool("council-events", false));
        return bool("express-pace", false) ? rules.withExpressPace() : rules;
    }

    /** Called only by the connected-test launcher, after validating its roster. */
    public GameRules connectedTestRules() {
        GameRules normal = rules();
        if (!acceleratedRequested()) return normal;
        var section = config().getConfigurationSection("accelerated-timers");
        Set<String> explicitKeys = section == null ? Set.of() : Set.copyOf(section.getKeys(false));
        return acceleratedRules(config(), normal).withConnectedBotMinimums(explicitKeys);
    }

    private boolean acceleratedRequested() {
        return Boolean.getBoolean(GameRules.ACCELERATED_TEST_PROPERTY) || bool("accelerated-test", false);
    }

    /** Preserve an older short timer section before enforcing normal bounds on it. */
    static Map<String, Integer> legacyAcceleratedTimers(YamlConfiguration yaml) {
        var section = yaml.getConfigurationSection("timers");
        if (section == null) return Map.of();
        Map<String, Integer> timers = new LinkedHashMap<>();
        for (String key : GameRules.defaults().timers().keySet()) {
            Object value = section.get(key);
            if (value instanceof Number number && number.doubleValue() == Math.rint(number.doubleValue())
                    && number.doubleValue() >= 1 && number.doubleValue() <= 600) timers.put(key, number.intValue());
        }
        try {
            new GameRules(timers, 6, 60);
            return Map.of();
        } catch (IllegalArgumentException outsideNormalBounds) {
            return timers;
        }
    }

    static GameRules acceleratedRules(YamlConfiguration yaml, GameRules normal) {
        var section = yaml.getConfigurationSection("accelerated-timers");
        Map<String, Integer> overrides = new LinkedHashMap<>();
        if (section != null) for (String key : section.getKeys(false)) {
            Object raw = section.get(key);
            if (!(raw instanceof Number number) || !Double.isFinite(number.doubleValue())
                    || number.doubleValue() != Math.rint(number.doubleValue())
                    || number.doubleValue() < 1 || number.doubleValue() > 600) {
                throw new IllegalArgumentException("Durée de test invalide : accelerated-timers." + key + " (1 à 600 s).");
            }
            overrides.put(key, number.intValue());
        }
        return new GameRules(overrides, normal.minimumPlayers(), normal.reconnectGraceSeconds(),
                true, normal.devMode(), normal.nightTactics(), normal.tribunal(), normal.councilEvents());
    }

    public Map<RoleId, Integer> presetRoles(int size) {
        var assignment = new RoleAssignmentService();
        YamlConfiguration rolesYaml = roles();
        if (rolesYaml == null) return assignment.preset(size);
        var presetsSection = rolesYaml.getConfigurationSection("presets");
        if (presetsSection == null) return assignment.preset(size);
        Map<Integer, Map<RoleId, Integer>> tiers = new LinkedHashMap<>();
        for (String tierKey : presetsSection.getKeys(false)) {
            int tierSize;
            try {
                tierSize = Integer.parseInt(tierKey.trim());
            } catch (NumberFormatException ignored) {
                continue;
            }
            var tierSection = presetsSection.getConfigurationSection(tierKey);
            if (tierSection == null) continue;
            Map<RoleId, Integer> counts = new EnumMap<>(RoleId.class);
            boolean valid = true;
            for (String roleKey : tierSection.getKeys(false)) {
                Object raw = tierSection.get(roleKey);
                if (!(raw instanceof Number number) || !Double.isFinite(number.doubleValue())
                        || number.doubleValue() != Math.rint(number.doubleValue())
                        || number.intValue() < 0) {
                    valid = false;
                    break;
                }
                try {
                    RoleId role = RoleId.valueOf(roleKey.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
                    counts.put(role, number.intValue());
                } catch (IllegalArgumentException unknownRole) {
                    valid = false;
                    break;
                }
            }
            if (valid && !counts.isEmpty()) {
                tiers.put(tierSize, Collections.unmodifiableMap(counts));
            }
        }
        if (tiers.isEmpty()) return assignment.preset(size);
        try {
            return assignment.preset(size, tiers);
        } catch (RuntimeException fallback) {
            return assignment.preset(size);
        }
    }

    public Map<String, Integer> roleCounts() {
        Map<String, Integer> result = new LinkedHashMap<>();
        var section = roles().getConfigurationSection("roles");
        if (section != null) for (String key : section.getKeys(false)) result.put(key, section.getInt(key));
        return Collections.unmodifiableMap(result);
    }

    public void setRoleCount(String key, int value) {
        if (!key.matches("[A-Za-z_]+")) throw new IllegalArgumentException("Identifiant de rôle invalide");
        roles().set("roles." + key, Math.max(0, Math.min(24, value)));
    }

    public void saveConfig() { save("config.yml"); }
    public void saveRoles() { save("roles.yml"); }
    public void saveArenas() { save("arenas.yml"); }
    public void saveStats() { save("stats.yml"); }
    public void savePlayerState() { save("player_state.yml"); }

    /** A join/leave durability barrier: inventory mutations must follow successful completion. */
    public void savePlayerStateNow() {
        if (closed) throw new IllegalStateException("Le stockage des états des joueurs est fermé.");
        if (plugin == null) return;
        String snapshot = playerState().saveToString();
        Path destination = plugin.getDataFolder().toPath().resolve("player_state.yml");
        try {
            writer.submit(() -> { atomicWrite(destination, snapshot); return null; }).get();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Sauvegarde de l’inventaire interrompue.", error);
        } catch (ExecutionException error) {
            throw new IllegalStateException("Impossible de sauvegarder l’état d’origine du joueur.", error.getCause());
        }
    }

    private void save(String name) {
        if (closed || plugin == null) return;
        String snapshot = files.get(name).saveToString();
        Path destination = plugin.getDataFolder().toPath().resolve(name);
        writer.submit(() -> {
            try { atomicWrite(destination, snapshot); }
            catch (IOException error) { plugin.getLogger().severe("Enregistrement impossible de " + name + " : " + error.getMessage()); }
        });
    }

    public static void atomicWrite(Path destination, String data) throws IOException {
        Files.createDirectories(destination.getParent());
        Path temporary = Files.createTempFile(destination.getParent(), destination.getFileName().toString(), ".tmp");
        try {
            Files.writeString(temporary, data, StandardCharsets.UTF_8);
            try { Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ignored) { Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temporary); }
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        writer.shutdown();
        try {
            if (!writer.awaitTermination(10, TimeUnit.SECONDS) && plugin != null) {
                plugin.getLogger().warning("Des enregistrements sont encore en cours à l'arrêt.");
            }
        } catch (InterruptedException error) { Thread.currentThread().interrupt(); }
    }
}
