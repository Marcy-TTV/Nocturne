package fr.marcy.nocturne.config;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutionException;
import java.util.regex.Pattern;

/** YAML is touched on the server thread; immutable serialized snapshots are written in order. */
public final class ConfigService implements AutoCloseable {
    public static final int MAX_COMPOSITION_NAME_LENGTH = 32;
    private static final String NAMED_COMPOSITIONS = "named-compositions";
    private static final String THIERCELIEUX = "thiercelieux";
    private static final Pattern COMPOSITION_NAME = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N} _'’-]*");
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

    void validate() {
        ruleProfile();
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
        String distributionPath = roleDistributionPath(ruleProfile());
        for (String key : roleCounts().keySet()) {
            int amount = roles().getInt(distributionPath + "." + key);
            if (amount < 0 || amount > 24) {
                roles().set(distributionPath + "." + key, Math.max(0, Math.min(24, amount)));
                if (plugin != null) plugin.getLogger().warning("Quantité de rôle corrigée : " + key);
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
                case "baker" -> { min = 1; max = 5; }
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

    public RuleProfile ruleProfile() { return readRuleProfile(config()); }

    public boolean villageModule() {
        return ruleProfile() == RuleProfile.THIERCELIEUX && bool("village-module", false);
    }

    public boolean nocturneVariants() {
        return ruleProfile() == RuleProfile.THIERCELIEUX && bool("nocturne-variants", false);
    }

    private RoleRegistry roleRegistry(RuleProfile profile) {
        return roleRegistry(profile, bool("village-module", false), bool("nocturne-variants", false));
    }

    private static RoleRegistry roleRegistry(RuleProfile profile, boolean villageModule, boolean nocturneVariants) {
        return new RoleRegistry(profile, villageModule, nocturneVariants);
    }

    /** Changes the next lobby only; callers refresh it after validating their setup. */
    public void setRuleProfile(RuleProfile profile) {
        config().set("rule-profile", Objects.requireNonNull(profile, "profile").name());
    }

    private static RuleProfile readRuleProfile(ConfigurationSection section) {
        Object raw = section.get("rule-profile");
        if (raw != null && !(raw instanceof String)) {
            throw new IllegalArgumentException("rule-profile doit être CLASSIC ou THIERCELIEUX.");
        }
        return RuleProfile.parse((String) raw);
    }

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
                false, false, bool("night-tactics", false), bool("tribunal", false), bool("council-events", false),
                ruleProfile(), villageModule(), nocturneVariants());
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
                true, normal.devMode(), normal.nightTactics(), normal.tribunal(), normal.councilEvents(),
                normal.ruleProfile(), normal.villageModule(), normal.nocturneVariants());
    }

    public Map<RoleId, Integer> presetRoles(int size) {
        RuleProfile profile = ruleProfile();
        var assignment = new RoleAssignmentService(roleRegistry(profile));
        YamlConfiguration rolesYaml = roles();
        if (rolesYaml == null) return assignment.preset(size);
        var presetsSection = rolesYaml.getConfigurationSection(profile == RuleProfile.CLASSIC ? "presets" : "thiercelieux.presets");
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
        RuleProfile profile = ruleProfile();
        var section = roles().getConfigurationSection(roleDistributionPath(profile));
        Map<String, Integer> result = new LinkedHashMap<>();
        if (section == null) presetRoles(8).forEach((role, count) -> result.put(role.name(), count));
        else for (var role : roleRegistry(profile).all()) result.put(role.id().name(), section.getInt(role.id().name(), 0));
        return Collections.unmodifiableMap(result);
    }

    public void setRoleCount(String key, int value) {
        if (!key.matches("[A-Za-z_]+")) throw new IllegalArgumentException("Identifiant de rôle invalide");
        RoleId role;
        try { role = RoleId.valueOf(key.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException invalid) { throw new IllegalArgumentException("Identifiant de rôle invalide."); }
        RuleProfile profile = ruleProfile();
        var registry = roleRegistry(profile);
        if (!registry.supports(role)) {
            throw new IllegalArgumentException("Ce rôle n'est pas disponible dans le profil " + profile.displayName() + ".");
        }
        if (!registry.playable(role)) {
            throw new IllegalArgumentException("Ce rôle n'est pas encore disponible pour une partie.");
        }
        String path = roleDistributionPath(profile);
        if (roles().getConfigurationSection(path) == null) {
            roles().createSection(path, yamlRoleCounts(presetRoles(8)));
        }
        roles().set(path + "." + role.name(), Math.max(0, Math.min(24, value)));
    }

    public record RoleComposition(String name, Map<RoleId, Integer> counts, RuleProfile ruleProfile,
                                  boolean villageModule, boolean nocturneVariants) {
        public RoleComposition {
            counts = Map.copyOf(counts);
            Objects.requireNonNull(ruleProfile, "ruleProfile");
            villageModule = villageModule && ruleProfile == RuleProfile.THIERCELIEUX;
            nocturneVariants = nocturneVariants && ruleProfile == RuleProfile.THIERCELIEUX;
        }
        public RoleComposition(String name, Map<RoleId, Integer> counts, RuleProfile ruleProfile) {
            this(name, counts, ruleProfile, false, false);
        }
        public RoleComposition(String name, Map<RoleId, Integer> counts) {
            this(name, counts, RuleProfile.CLASSIC, false, false);
        }
        public int size() { return counts.values().stream().mapToInt(Integer::intValue).sum(); }
    }

    public Map<RoleId, Integer> compositionSnapshot() {
        RuleProfile profile = ruleProfile();
        var section = roles().getConfigurationSection(roleDistributionPath(profile));
        Map<RoleId, Integer> counts = section == null ? presetRoles(8) : readCompositionCounts(section);
        return validatedComposition(counts, profile);
    }

    public List<RoleComposition> roleCompositions() {
        RuleProfile profile = ruleProfile();
        String compositionPath = namedCompositionsPath(profile);
        var section = roles().getConfigurationSection(compositionPath);
        if (section == null) return List.of();
        var result = new ArrayList<RoleComposition>();
        for (String key : section.getKeys(false)) {
            // A damaged entry must not prevent access to the other compositions.
            try { result.add(readComposition(key, profile)); }
            catch (IllegalArgumentException ignored) { }
        }
        result.sort(Comparator.comparing(RoleComposition::name, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(result);
    }

    public RoleComposition saveRoleComposition(String name, Map<RoleId, Integer> snapshot) {
        return saveRoleComposition(name, snapshot, ruleProfile());
    }

    public RoleComposition saveRoleComposition(String name, Map<RoleId, Integer> snapshot, RuleProfile profile) {
        if (Objects.requireNonNull(profile, "profile") != ruleProfile()) {
            throw new IllegalArgumentException("Le profil a changé. Rouvrez la composition avant de l'enregistrer.");
        }
        String normalized = compositionName(name);
        boolean village = profile == RuleProfile.THIERCELIEUX && bool("village-module", false);
        boolean variants = profile == RuleProfile.THIERCELIEUX && bool("nocturne-variants", false);
        Map<RoleId, Integer> counts = validatedComposition(snapshot, profile, village, variants);
        String key = normalized.toLowerCase(Locale.ROOT);
        String path = namedCompositionsPath(profile) + "." + key;
        if (roles().isSet(path)) {
            var existing = readComposition(key, profile);
            if (!existing.counts().equals(counts) || existing.ruleProfile() != profile
                    || existing.villageModule() != village || existing.nocturneVariants() != variants) {
                throw new IllegalArgumentException("Une autre composition porte déjà ce nom. Choisissez un nom différent.");
            }
            saveRoles();
            return existing;
        }
        Map<String, Object> stored = new LinkedHashMap<>();
        stored.put("name", normalized);
        stored.put("roles", yamlRoleCounts(counts));
        if (profile == RuleProfile.THIERCELIEUX) {
            stored.put("village-module", village);
            stored.put("nocturne-variants", variants);
        }
        roles().createSection(path, stored);
        saveRoles();
        return new RoleComposition(normalized, counts, profile, village, variants);
    }

    public void applyRoleComposition(RoleComposition displayed) {
        var current = requireUnchangedComposition(displayed);
        String distributionPath = roleDistributionPath(current.ruleProfile());
        roles().createSection(distributionPath, yamlRoleCounts(current.counts()));
        config().set("rule-profile", current.ruleProfile().name());
        config().set("village-module", current.ruleProfile() == RuleProfile.THIERCELIEUX && current.villageModule());
        config().set("nocturne-variants", current.ruleProfile() == RuleProfile.THIERCELIEUX && current.nocturneVariants());
        saveConfig();
        saveRoles();
    }

    public void removeRoleComposition(RoleComposition displayed) {
        var current = requireUnchangedComposition(displayed);
        roles().set(namedCompositionsPath(current.ruleProfile()) + "." + current.name().toLowerCase(Locale.ROOT), null);
        saveRoles();
    }

    private RoleComposition requireUnchangedComposition(RoleComposition displayed) {
        var current = readComposition(compositionName(displayed.name()).toLowerCase(Locale.ROOT), displayed.ruleProfile());
        if (!current.equals(displayed)) throw new IllegalArgumentException("Cette composition a changé. Rouvrez la liste.");
        return current;
    }

    private RoleComposition readComposition(String key, RuleProfile profile) {
        var section = roles().getConfigurationSection(namedCompositionsPath(profile) + "." + key);
        if (section == null) throw new IllegalArgumentException("Cette composition est absente ou illisible.");
        String name = compositionName(section.getString("name", ""));
        if (!name.toLowerCase(Locale.ROOT).equals(key)) throw new IllegalArgumentException("Le nom de cette composition est incohérent.");
        Map<RoleId, Integer> counts = readCompositionCounts(section.getConfigurationSection("roles"));
        boolean village = profile == RuleProfile.THIERCELIEUX
                && (section.contains("village-module")
                    ? section.getBoolean("village-module")
                    : containsAny(counts, RoleId.RAVEN, RoleId.PYROMANIAC));
        boolean variants = profile == RuleProfile.THIERCELIEUX
                && (section.contains("nocturne-variants")
                    ? section.getBoolean("nocturne-variants")
                    : containsAny(counts, RoleId.GYPSY));
        return new RoleComposition(name, validatedComposition(counts, profile, village, variants), profile, village, variants);
    }

    private static boolean containsAny(Map<RoleId, Integer> counts, RoleId... roles) {
        for (RoleId role : roles) if (counts.getOrDefault(role, 0) > 0) return true;
        return false;
    }

    private static String roleDistributionPath(RuleProfile profile) {
        return profile == RuleProfile.CLASSIC ? "roles" : THIERCELIEUX + ".roles";
    }

    private static String namedCompositionsPath(RuleProfile profile) {
        return profile == RuleProfile.CLASSIC ? NAMED_COMPOSITIONS : THIERCELIEUX + "." + NAMED_COMPOSITIONS;
    }

    private static String compositionName(String name) {
        String normalized = Normalizer.normalize(name.strip(), Normalizer.Form.NFC);
        if (normalized.length() > MAX_COMPOSITION_NAME_LENGTH || !COMPOSITION_NAME.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Choisissez un nom de 1 à 32 caractères avec des lettres, chiffres, espaces, tirets ou apostrophes.");
        }
        return normalized;
    }

    private static Map<RoleId, Integer> readCompositionCounts(ConfigurationSection section) {
        if (section == null) throw new IllegalArgumentException("La distribution des rôles est absente.");
        var result = new EnumMap<RoleId, Integer>(RoleId.class);
        for (String key : section.getKeys(false)) {
            RoleId role;
            try { role = RoleId.valueOf(key.strip().toUpperCase(Locale.ROOT).replace('-', '_')); }
            catch (IllegalArgumentException error) { throw new IllegalArgumentException("La distribution contient un rôle inconnu."); }
            Object raw = section.get(key);
            if (!(raw instanceof Number number) || number.doubleValue() < 0 || number.doubleValue() > 24
                    || number.doubleValue() != Math.rint(number.doubleValue())) {
                throw new IllegalArgumentException("Quantité invalide pour " + role.name() + ".");
            }
            if (result.putIfAbsent(role, number.intValue()) != null) {
                throw new IllegalArgumentException("La distribution contient deux entrées pour un même rôle.");
            }
        }
        return result;
    }

    private Map<RoleId, Integer> validatedComposition(Map<RoleId, Integer> counts, RuleProfile profile) {
        return validatedComposition(counts, profile, profile == RuleProfile.THIERCELIEUX && bool("village-module", false),
                profile == RuleProfile.THIERCELIEUX && bool("nocturne-variants", false));
    }

    private Map<RoleId, Integer> validatedComposition(Map<RoleId, Integer> counts, RuleProfile profile,
                                                        boolean villageModule, boolean nocturneVariants) {
        long total = counts.values().stream().filter(Objects::nonNull).mapToLong(Integer::intValue).sum();
        if (total < 6 || total > 24) throw new IllegalArgumentException("Une composition doit compter de 6 à 24 rôles.");
        var registry = roleRegistry(profile, villageModule, nocturneVariants);
        var errors = new RoleAssignmentService(registry).validate(counts, (int) total, 6);
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join("\n", errors));
        var canonical = new EnumMap<RoleId, Integer>(RoleId.class);
        for (var role : registry.all()) canonical.put(role.id(), counts.getOrDefault(role.id(), 0));
        return Collections.unmodifiableMap(canonical);
    }

    private static Map<String, Integer> yamlRoleCounts(Map<RoleId, Integer> counts) {
        var yaml = new LinkedHashMap<String, Integer>();
        for (RoleId role : RoleId.values()) if (counts.containsKey(role)) yaml.put(role.name(), counts.get(role));
        return yaml;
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
            // Complete the file contents before publishing a recovery snapshot.
            // The synchronous player-state barrier must not stop at an OS buffer.
            try (var channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                var bytes = ByteBuffer.wrap(data.getBytes(StandardCharsets.UTF_8));
                while (bytes.hasRemaining()) channel.write(bytes);
                channel.force(true);
            }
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
