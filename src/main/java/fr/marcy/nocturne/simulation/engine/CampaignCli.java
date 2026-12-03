package fr.marcy.nocturne.simulation.engine;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.win.GameResult.Outcome;
import fr.marcy.nocturne.simulation.engine.SimulationCampaign.Games;
import fr.marcy.nocturne.simulation.engine.SimulationCampaign.Group;
import fr.marcy.nocturne.simulation.engine.SimulationCampaign.Result;
import fr.marcy.nocturne.simulation.engine.SimulationCampaign.Seats;
import fr.marcy.nocturne.simulation.engine.SimulationCampaign.Settings;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

/** Paper-free batch entry point. The CSV output is independent of in-game reports. */
public final class CampaignCli {
    private static final String GROUP = "players,composition,behavior,policy";
    private static final String GAME_COUNTS = "attempted,completed,limited,failed,village,wolves,white_wolf,lovers,draw,mean_virtual_seconds";
    private static final String SEAT_COUNTS = "games_present,offered_seats,completed_seats,winning_seats,"
            + "collective_winning_seats,individual_winning_seats,surviving_seats,win_rate";
    private static final int DOMINANCE_MIN_GAMES = 100;
    private static final double DOMINANCE_SHARE = 0.65;

    private CampaignCli() {}

    public static void main(String[] args) throws Exception {
        if (Arrays.asList(args).contains("--help")) {
            System.out.println("""
                    --games N                 Nombre total de parties (1 à 100000, défaut 10000)
                    --seed N                  Graine de campagne (défaut 20261203)
                    --sizes 6,8,...           Tailles à comparer (défaut toutes de 6 à 24)
                    --threads N               Nombre de groupes en parallèle
                    --rules normal|accelerated  Durées du moteur (défaut normal)
                    --max-seconds N           Limite virtuelle d'une partie (défaut 20000)
                    --max-nights N            Limite en nuits (défaut 40)
                    --legacy-strategic        Ajoute la politique stratégique V1 au comparatif
                    --output CHEMIN           Dossier des rapports (défaut build/reports/campaign)
                    """);
            return;
        }
        Options options = parse(args);
        Result result = SimulationCampaign.run(options.settings());
        write(result, options.output());
        int completed = result.groups().stream().mapToInt(group -> group.games.completed).sum();
        int limited = result.groups().stream().mapToInt(group -> group.games.limited).sum();
        int failed = result.groups().stream().mapToInt(group -> group.games.failed).sum();
        System.out.printf(Locale.ROOT, "%d parties, %d terminées, %d limitées, %d en erreur en %.3f s.%n%s%n",
                options.settings().games(), completed, limited, failed, result.elapsedMillis() / 1000.0,
                options.output().toAbsolutePath().normalize());
    }

    record Options(Settings settings, Path output) {}

    static Options parse(String[] args) {
        int games = 10_000;
        long seed = 20261203;
        List<Integer> sizes = IntStream.rangeClosed(6, 24).boxed().toList();
        int threads = Math.min(8, Runtime.getRuntime().availableProcessors());
        int maxSeconds = 20_000;
        int maxNights = 40;
        GameRules rules = GameRules.defaults();
        boolean legacy = false;
        Path output = Path.of("build", "reports", "campaign");
        for (int i = 0; i < args.length; i++) {
            String option = args[i];
            if (option.equals("--legacy-strategic")) {
                legacy = true;
                continue;
            }
            if (++i == args.length || args[i].startsWith("--")) {
                throw new IllegalArgumentException("Valeur manquante pour " + option);
            }
            String value = args[i];
            switch (option) {
                case "--games" -> games = Integer.parseInt(value);
                case "--seed" -> seed = Long.parseLong(value);
                case "--sizes" -> sizes = Arrays.stream(value.split(",", -1)).map(Integer::parseInt).toList();
                case "--threads" -> threads = Integer.parseInt(value);
                case "--max-seconds" -> maxSeconds = Integer.parseInt(value);
                case "--max-nights" -> maxNights = Integer.parseInt(value);
                case "--rules" -> rules = switch (value) {
                    case "normal" -> GameRules.defaults();
                    case "accelerated" -> GameRules.acceleratedDefaults();
                    default -> throw new IllegalArgumentException("Règles inconnues : " + value);
                };
                case "--output" -> output = Path.of(value);
                default -> throw new IllegalArgumentException("Option inconnue : " + option);
            }
        }
        return new Options(new Settings(games, seed, sizes, legacy, threads, rules, maxSeconds, maxNights), output);
    }

    static void write(Result result, Path output) throws IOException {
        Files.createDirectories(output);
        try (var summary = Files.newBufferedWriter(output.resolve("summary.csv"));
             var roles = Files.newBufferedWriter(output.resolve("roles.csv"));
             var camps = Files.newBufferedWriter(output.resolve("camps.csv"));
             var compositions = Files.newBufferedWriter(output.resolve("compositions.csv"));
             var anomalies = Files.newBufferedWriter(output.resolve("anomalies.csv"))) {
            line(summary, GROUP + "," + GAME_COUNTS
                    + ",p50_virtual_seconds,p95_virtual_seconds,max_virtual_seconds,dominant_outcome,dominant_share,dominance_signal");
            line(roles, GROUP + ",role," + SEAT_COUNTS);
            line(camps, GROUP + ",initial_camp," + SEAT_COUNTS);
            line(compositions, GROUP + ",distribution," + GAME_COUNTS);
            line(anomalies, GROUP + ",game,seed,distribution,reason,phase,turn,night,virtual_seconds,detail");
            for (var resultGroup : result.groups()) {
                Group group = resultGroup.group;
                Games games = resultGroup.games;
                String key = key(group);
                int lead = games.outcomes.values().stream().mapToInt(Integer::intValue).max().orElse(0);
                List<String> leaders = games.outcomes.entrySet().stream().filter(entry -> entry.getValue() == lead)
                        .map(entry -> entry.getKey().name()).toList();
                boolean dominance = games.completed >= DOMINANCE_MIN_GAMES && lead >= DOMINANCE_SHARE * games.completed;
                line(summary, key + "," + gameCounts(games) + "," + cells(
                        duration(resultGroup.durationPercentile(0.50), games),
                        duration(resultGroup.durationPercentile(0.95), games),
                        duration(resultGroup.durationPercentile(1.0), games), String.join("|", leaders),
                        ratio(lead, games.completed), dominance));
                writeSeats(roles, key, resultGroup.roles);
                writeSeats(camps, key, resultGroup.camps);
                for (var entry : resultGroup.compositions.entrySet()) {
                    line(compositions, key + "," + cells(entry.getKey()) + "," + gameCounts(entry.getValue()));
                }
                for (var anomaly : resultGroup.anomalies) {
                    line(anomalies, key + "," + cells(anomaly.game(), anomaly.seed(), anomaly.composition(),
                            anomaly.reason(), anomaly.phase(), anomaly.turn(), anomaly.night(),
                            anomaly.virtualSeconds(), anomaly.detail()));
                }
            }
        }
        writeMetadata(result, output);
    }

    private static void writeMetadata(Result result, Path output) throws IOException {
        Settings settings = result.settings();
        try (var writer = Files.newBufferedWriter(output.resolve("metadata.csv"))) {
            line(writer, "key,value");
            line(writer, cells("format", 1));
            line(writer, cells("games", settings.games()));
            line(writer, cells("base_seed", settings.seed()));
            line(writer, cells("seed_generator", "SplittableRandom, one seed per round of groups"));
            line(writer, cells("requested_sizes", settings.sizes()));
            line(writer, cells("threads", settings.threads()));
            line(writer, cells("legacy_strategic", settings.includeLegacyStrategic()));
            line(writer, cells("max_virtual_seconds", settings.maxSeconds()));
            line(writer, cells("max_nights", settings.maxNights()));
            line(writer, cells("elapsed_real_ms", result.elapsedMillis()));
            line(writer, cells("dominance_minimum_completed_games", DOMINANCE_MIN_GAMES));
            line(writer, cells("dominance_threshold", DOMINANCE_SHARE));
            line(writer, cells("accelerated_rules", settings.rules().accelerated()));
            for (var entry : new TreeMap<>(settings.rules().timers()).entrySet()) {
                line(writer, cells("timer." + entry.getKey(), entry.getValue()));
            }
        }
    }

    private static void writeSeats(BufferedWriter writer, String group, Map<?, Seats> seats) throws IOException {
        for (var entry : seats.entrySet()) {
            Seats stats = entry.getValue();
            line(writer, group + "," + cells(entry.getKey(), stats.gamesPresent, stats.offered, stats.completed, stats.wins,
                    stats.collectiveWins, stats.individualWins, stats.surviving, ratio(stats.wins, stats.completed)));
        }
    }

    private static String key(Group group) {
        return cells(group.size(), group.composition(), group.behavior(), group.version());
    }

    private static String gameCounts(Games games) {
        return cells(games.attempts, games.completed, games.limited, games.failed,
                games.outcome(Outcome.VILLAGE), games.outcome(Outcome.WOLVES), games.outcome(Outcome.WHITE_WOLF),
                games.outcome(Outcome.LOVERS), games.outcome(Outcome.DRAW), ratio(games.durationSeconds, games.completed));
    }

    private static Object duration(int seconds, Games games) { return games.completed == 0 ? "" : seconds; }

    private static String ratio(long numerator, long denominator) {
        return denominator == 0 ? "" : String.format(Locale.ROOT, "%.6f", (double) numerator / denominator);
    }

    private static String cells(Object... values) {
        var line = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) line.append(',');
            String value = String.valueOf(values[i]);
            if (value.contains(",") || value.contains("\"") || value.contains("\r") || value.contains("\n")) {
                line.append('"').append(value.replace("\"", "\"\"")).append('"');
            } else {
                line.append(value);
            }
        }
        return line.toString();
    }

    private static void line(BufferedWriter writer, String line) throws IOException {
        writer.write(line);
        writer.write('\n');
    }
}
