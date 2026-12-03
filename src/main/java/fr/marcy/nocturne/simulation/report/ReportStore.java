package fr.marcy.nocturne.simulation.report;

import fr.marcy.nocturne.config.ConfigService;
import fr.marcy.nocturne.simulation.engine.BotPolicy.Version;
import fr.marcy.nocturne.simulation.preset.PresetYaml;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/** One atomic YAML write per attempt. The GUI history is bounded; the files remain available by ID. */
public final class ReportStore implements AutoCloseable {
    private static final int FORMAT_VERSION = 2;
    private static final int HISTORY_LIMIT = 100;
    private static final Comparator<SimulationReport> RECENT_FIRST = Comparator
            .comparing(SimulationReport::finishedAt).reversed().thenComparing(SimulationReport::id);
    private final Path directory;
    private final Logger logger;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(task -> {
        var thread = new Thread(task, "Nocturne-rapports-simulation");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<UUID, PendingReport> pending = new LinkedHashMap<>();
    private List<SimulationReport> recent;
    private boolean closed;

    public ReportStore(Path dataDirectory, Logger logger) {
        this.directory = dataDirectory.resolve("simulation-reports");
        this.logger = logger;
    }

    public void save(SimulationReport report) {
        try {
            enqueue(report, null).get();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Enregistrement du rapport interrompu.", error);
        } catch (ExecutionException error) {
            throw new IllegalStateException("Impossible d'enregistrer le rapport de simulation.", error.getCause());
        }
    }

    /** Pending reports are visible immediately and removed from history if writing fails. */
    public void saveLater(SimulationReport report, Consumer<RuntimeException> onError) {
        enqueue(report, Objects.requireNonNull(onError));
    }

    private synchronized Future<?> enqueue(SimulationReport report, Consumer<RuntimeException> onError) {
        if (closed) throw new IllegalStateException("Le stockage des rapports de simulation est fermé.");
        var item = new PendingReport(report);
        pending.put(report.id(), item);
        return writer.submit(() -> {
            try {
                write(report.id(), serialize(report));
            } catch (RuntimeException error) {
                complete(item, false);
                if (onError == null) throw error;
                onError.accept(error);
                return;
            }
            complete(item, true);
        });
    }

    private synchronized void complete(PendingReport item, boolean saved) {
        SimulationReport report = item.report();
        if (pending.get(report.id()) == item) pending.remove(report.id());
        if (saved && recent != null) {
            var updated = new ArrayList<>(recent);
            updated.removeIf(existing -> existing.id().equals(report.id()));
            updated.add(report);
            recent = updated.stream().sorted(RECENT_FIRST).limit(HISTORY_LIMIT).toList();
        }
    }

    private static String serialize(SimulationReport report) {
        var yaml = new YamlConfiguration();
        yaml.set("format-version", FORMAT_VERSION);
        yaml.set("bot-policy-version", report.botPolicyVersion().name());
        yaml.set("id", report.id().toString());
        yaml.set("scenario", report.scenarioId());
        yaml.set("seed", report.seed());
        yaml.set("status", report.status().name());
        yaml.set("started-at", report.startedAt().toString());
        yaml.set("finished-at", report.finishedAt().toString());
        yaml.set("outcome", report.outcome());
        yaml.set("configuration", report.configuration().entrySet().stream()
                .map(entry -> Map.of("key", entry.getKey(), "value", entry.getValue())).toList());
        yaml.set("actions", report.actions());
        yaml.set("assertions", report.assertions());
        yaml.set("errors", report.errors());
        PresetYaml.write(yaml.createSection("preset"), report.preset());
        return yaml.saveToString();
    }

    private void write(UUID id, String data) {
        try { ConfigService.atomicWrite(path(id), data); }
        catch (IOException error) {
            logger.log(Level.SEVERE, "Enregistrement impossible du rapport " + id, error);
            throw new IllegalStateException("Impossible d'enregistrer le rapport de simulation.", error);
        }
    }

    @Override public void close() {
        synchronized (this) {
            if (closed) return;
            closed = true;
            writer.shutdown();
        }
        try {
            if (!writer.awaitTermination(10, TimeUnit.SECONDS)) {
                logger.warning("Des rapports de simulation sont encore en cours d'enregistrement à l'arrêt.");
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    public synchronized List<SimulationReport> history() {
        if (recent == null) recent = readHistory();
        if (pending.isEmpty()) return recent;
        return Stream.concat(
                        pending.values().stream().map(PendingReport::report),
                        recent.stream().filter(report -> !pending.containsKey(report.id())))
                .sorted(RECENT_FIRST).limit(HISTORY_LIMIT).toList();
    }

    private List<SimulationReport> readHistory() {
        if (Files.notExists(directory)) return List.of();
        try (var files = Files.list(directory)) {
            List<ReportFile> paths = files.filter(Files::isRegularFile)
                    .flatMap(file -> info(file).stream())
                    .sorted(Comparator.comparing(ReportFile::modifiedAt).reversed())
                    .toList();
            return paths.stream().map(ReportFile::id).map(this::loadFile).flatMap(Optional::stream)
                    .limit(HISTORY_LIMIT).sorted(RECENT_FIRST).toList();
        } catch (IOException error) {
            logger.log(Level.SEVERE, "Lecture impossible de l'historique de simulation.", error);
            throw new IllegalStateException("Impossible de lire l'historique de simulation.", error);
        }
    }

    public synchronized Optional<SimulationReport> load(UUID id) {
        PendingReport item = pending.get(id);
        if (item != null) return Optional.of(item.report());
        if (recent != null) {
            var cached = recent.stream().filter(report -> report.id().equals(id)).findFirst();
            if (cached.isPresent()) return cached;
        }
        return loadFile(id);
    }

    private Optional<SimulationReport> loadFile(UUID id) {
        Path path = path(id);
        if (Files.notExists(path)) return Optional.empty();
        var yaml = new YamlConfiguration();
        try {
            yaml.load(path.toFile());
            Object format = yaml.get("format-version", 1);
            Version botPolicyVersion = switch (format) {
                case Integer version when version == 1 -> Version.V1;
                case Integer version when version == FORMAT_VERSION -> Version.valueOf(yaml.getString("bot-policy-version", ""));
                default -> throw new IllegalArgumentException("Version de format de replay non prise en charge : " + format);
            };
            if (!id.toString().equals(yaml.getString("id"))) throw new IllegalArgumentException("Identifiant incohérent.");
            var preset = yaml.getConfigurationSection("preset");
            if (preset == null) throw new IllegalArgumentException("Configuration du preset absente.");
            Object seedValue = yaml.get("seed");
            if (!(seedValue instanceof Integer) && !(seedValue instanceof Long)) throw new IllegalArgumentException("Seed invalide.");
            Map<String, String> configuration = new LinkedHashMap<>();
            for (var entry : yaml.getMapList("configuration")) {
                if (!(entry.get("key") instanceof String key) || !(entry.get("value") instanceof String value)) {
                    throw new IllegalArgumentException("Configuration du scénario invalide.");
                }
                configuration.put(key, value);
            }
            return Optional.of(new SimulationReport(id, PresetYaml.read(preset), yaml.getString("scenario"),
                    ((Number) seedValue).longValue(), SimulationReport.Status.valueOf(yaml.getString("status", "")),
                    Instant.parse(yaml.getString("started-at", "")), Instant.parse(yaml.getString("finished-at", "")),
                    yaml.getString("outcome", ""), configuration, yaml.getStringList("actions"),
                    yaml.getStringList("assertions"), yaml.getStringList("errors"), botPolicyVersion));
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException | DateTimeParseException error) {
            logger.log(Level.WARNING, "Rapport de simulation illisible : " + id, error);
            return Optional.empty();
        }
    }

    private Path path(UUID id) { return directory.resolve(id + ".yml"); }

    private Optional<ReportFile> info(Path path) {
        String name = path.getFileName().toString();
        if (!name.endsWith(".yml")) return Optional.empty();
        try {
            UUID id = UUID.fromString(name.substring(0, name.length() - 4));
            return Optional.of(new ReportFile(id, Files.getLastModifiedTime(path)));
        } catch (IllegalArgumentException error) {
            return Optional.empty();
        } catch (IOException error) {
            logger.log(Level.WARNING, "Métadonnées illisibles pour le rapport " + name, error);
            return Optional.empty();
        }
    }

    private record ReportFile(UUID id, FileTime modifiedAt) {}
    private record PendingReport(SimulationReport report) {}
}
