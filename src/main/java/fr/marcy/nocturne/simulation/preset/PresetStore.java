package fr.marcy.nocturne.simulation.preset;

import fr.marcy.nocturne.config.ConfigService;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import static fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior.SCRIPTED;
import static fr.marcy.nocturne.simulation.preset.SimulationPreset.Profile.EXTREME;
import static fr.marcy.nocturne.simulation.preset.SimulationPreset.Profile.ROLES;
import static fr.marcy.nocturne.simulation.preset.SimulationPreset.Profile.VICTORY;

/** Built-in presets are immutable templates; writes commit a separate custom catalogue. */
public final class PresetStore {
    private static final List<SimulationPreset> DEFAULTS = List.of(
            SimulationPreset.builder().name("Simulation classique").build(),
            SimulationPreset.builder().name("Simulation rapide").rules(SimulationPreset.minimalRules()).speed(40).build(),
            SimulationPreset.builder().name("Test de tous les rôles").participants(20).speed(40).behavior(SCRIPTED).profile(ROLES).build(),
            SimulationPreset.builder().name("Test des conditions de victoire").participants(12).speed(40).behavior(SCRIPTED).profile(VICTORY).build(),
            SimulationPreset.builder().name("Scénarios extrêmes").participants(12).speed(40).behavior(SCRIPTED).profile(EXTREME).build(),
            SimulationPreset.builder().name("Simulation avec joueur humain").human(true).interactive(true).build());

    private final Path path;
    private final Logger logger;
    private Map<String, SimulationPreset> entries = new LinkedHashMap<>();
    private boolean readOnly;

    public PresetStore(Path dataDirectory, Logger logger) {
        this.path = dataDirectory.resolve("simulation-presets.yml");
        this.logger = logger;
        load();
    }

    public List<SimulationPreset> defaults() { return DEFAULTS; }
    public List<SimulationPreset> custom() { return List.copyOf(entries.values()); }

    public void save(SimulationPreset preset, String previousName) {
        ensureWritable();
        List<String> errors = preset.validationErrors();
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join("\n", errors));
        String key = SimulationPreset.nameKey(preset.name());
        String previousKey = previousName == null ? null : SimulationPreset.nameKey(previousName);
        if (previousKey != null && !entries.containsKey(previousKey)) {
            throw new IllegalArgumentException("Ce preset personnalisé n'existe plus.");
        }
        if (isBuiltIn(key) || (entries.containsKey(key) && !key.equals(previousKey))) {
            throw new IllegalArgumentException("Un preset utilise déjà ce nom.");
        }
        var updated = new LinkedHashMap<>(entries);
        if (previousKey != null && !key.equals(previousKey)) updated.remove(previousKey);
        updated.put(key, preset);
        commit(updated);
    }

    public void delete(String name) {
        ensureWritable();
        String key = SimulationPreset.nameKey(name);
        var updated = new LinkedHashMap<>(entries);
        if (updated.remove(key) == null) throw new IllegalArgumentException("Ce preset personnalisé n'existe plus.");
        commit(updated);
    }

    private void ensureWritable() {
        if (readOnly) throw new IllegalStateException("Le fichier des presets est illisible. Corrige-le avant de l'enregistrer.");
    }

    private void commit(Map<String, SimulationPreset> updated) {
        var yaml = new YamlConfiguration();
        var presets = yaml.createSection("presets");
        int index = 0;
        for (SimulationPreset preset : updated.values()) {
            PresetYaml.write(presets.createSection("preset-" + ++index), preset);
        }
        try { ConfigService.atomicWrite(path, yaml.saveToString()); }
        catch (IOException error) {
            logger.log(Level.SEVERE, "Enregistrement impossible des presets de simulation.", error);
            throw new IllegalStateException("Impossible d'enregistrer le fichier des presets.", error);
        }
        entries = updated;
    }

    private void load() {
        if (Files.notExists(path)) return;
        var yaml = new YamlConfiguration();
        try {
            yaml.load(path.toFile());
            var presets = yaml.getConfigurationSection("presets");
            if (presets == null) throw new IllegalArgumentException("Section presets absente.");
            var loaded = new LinkedHashMap<String, SimulationPreset>();
            for (String id : presets.getKeys(false)) {
                var section = presets.getConfigurationSection(id);
                if (section == null) throw new IllegalArgumentException("Preset invalide : " + id);
                SimulationPreset preset = PresetYaml.read(section);
                var errors = preset.validationErrors();
                if (!errors.isEmpty()) throw new IllegalArgumentException(preset.name() + " : " + String.join(" ", errors));
                String key = SimulationPreset.nameKey(preset.name());
                if (isBuiltIn(key) || loaded.putIfAbsent(key, preset) != null) {
                    throw new IllegalArgumentException("Nom de preset en double : " + preset.name());
                }
            }
            entries = loaded;
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException error) {
            readOnly = true;
            logger.log(Level.SEVERE, "Impossible de lire les presets de simulation. Le fichier est conservé.", error);
        }
    }

    private static boolean isBuiltIn(String key) {
        return DEFAULTS.stream().anyMatch(preset -> SimulationPreset.nameKey(preset.name()).equals(key));
    }
}
