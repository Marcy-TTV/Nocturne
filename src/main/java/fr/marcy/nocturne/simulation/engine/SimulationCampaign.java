package fr.marcy.nocturne.simulation.engine;

import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.game.win.GameResult.Outcome;
import fr.marcy.nocturne.role.Camp;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.simulation.preset.SimulationPreset;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.Composition;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;

/** Comparative batches of complete bot games, sharing seeds across their comparison groups. */
final class SimulationCampaign {
    static final int MAX_GAMES = 100_000;
    private static final int MAX_CLOCKLESS_WINDOWS = 100;

    record Settings(int games, long seed, List<Integer> sizes, boolean includeLegacyStrategic, int threads,
                    GameRules rules, int maxSeconds, int maxNights) {
        Settings {
            sizes = sizes.stream().distinct().sorted().toList();
            if (games < 1 || games > MAX_GAMES) throw new IllegalArgumentException("Nombre de parties hors limites.");
            if (sizes.isEmpty() || sizes.getFirst() < 6 || sizes.getLast() > 24) {
                throw new IllegalArgumentException("Les tailles doivent être comprises entre 6 et 24.");
            }
            if (threads < 1 || threads > 64 || maxSeconds < 1 || maxNights < 1) {
                throw new IllegalArgumentException("Limites ou nombre de threads invalide.");
            }
        }
    }

    record Group(int size, Composition composition, BotBehavior behavior, BotPolicy.Version version) {}
    record Anomaly(int game, long seed, String composition, String reason, String phase, String turn, int night,
                   int virtualSeconds, String detail) {}
    record Result(Settings settings, List<GroupResult> groups, long elapsedMillis) {}

    static final class Games {
        final Map<Outcome, Integer> outcomes = new EnumMap<>(Outcome.class);
        int attempts;
        int completed;
        int limited;
        int failed;
        long durationSeconds;

        void finish(Outcome outcome, int seconds) {
            completed++;
            outcomes.merge(outcome, 1, Integer::sum);
            durationSeconds += seconds;
        }

        int outcome(Outcome outcome) { return outcomes.getOrDefault(outcome, 0); }
    }

    static final class Seats {
        int gamesPresent;
        int offered;
        int completed;
        int collectiveWins;
        int individualWins;
        int wins;
        int surviving;

        void finish(boolean alive, boolean collective, boolean individual) {
            completed++;
            if (alive) surviving++;
            if (collective) collectiveWins++;
            if (individual) individualWins++;
            if (collective || individual) wins++;
        }
    }

    static final class GroupResult {
        final Group group;
        final Games games = new Games();
        final Map<RoleId, Seats> roles = new EnumMap<>(RoleId.class);
        final Map<Camp, Seats> camps = new EnumMap<>(Camp.class);
        final Map<String, Games> compositions = new TreeMap<>();
        final List<Anomaly> anomalies = new ArrayList<>();
        private final int[] durations;

        GroupResult(Group group, int scheduledGames) {
            this.group = group;
            durations = new int[scheduledGames];
            for (RoleId role : RoleId.values()) roles.put(role, new Seats());
            for (Camp camp : Camp.values()) camps.put(camp, new Seats());
        }

        int durationPercentile(double percentile) {
            int index = (int) Math.ceil(games.completed * percentile) - 1;
            return index < 0 ? 0 : durations[index];
        }

        private void offered(Map<RoleId, Integer> counts) {
            var presentCamps = EnumSet.noneOf(Camp.class);
            for (var entry : counts.entrySet()) {
                int seats = entry.getValue();
                if (seats == 0) continue;
                RoleId role = entry.getKey();
                var roleStats = roles.get(role);
                roleStats.gamesPresent++;
                roleStats.offered += seats;
                camps.get(role.camp()).offered += seats;
                presentCamps.add(role.camp());
            }
            for (Camp camp : presentCamps) camps.get(camp).gamesPresent++;
        }

        private void finished(SimulationRun run, GameResult result, Games composition) {
            int seconds = run.virtualSeconds();
            durations[games.completed] = seconds;
            games.finish(result.outcome(), seconds);
            composition.finish(result.outcome(), seconds);
            for (var participant : run.session().participants().values()) {
                boolean collective = result.winners().contains(participant.id());
                boolean individual = result.individualWinners().contains(participant.id());
                roles.get(participant.role()).finish(participant.alive(), collective, individual);
                camps.get(participant.role().camp()).finish(participant.alive(), collective, individual);
            }
        }
    }

    private SimulationCampaign() {}

    static Result run(Settings settings) throws InterruptedException, ExecutionException {
        long start = System.nanoTime();
        List<Group> groups = groups(settings);
        long[] seeds = new SplittableRandom(settings.seed()).longs(
                Math.ceilDiv(settings.games(), groups.size())).toArray();
        List<Callable<GroupResult>> tasks = new ArrayList<>();
        for (int index = 0; index < Math.min(settings.games(), groups.size()); index++) {
            int first = index;
            tasks.add(() -> simulateGroup(settings, groups.get(first), first, groups.size(), seeds));
        }
        List<GroupResult> results = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(Math.min(settings.threads(), tasks.size()))) {
            for (var future : pool.invokeAll(tasks)) results.add(future.get());
        }
        return new Result(settings, List.copyOf(results), (System.nanoTime() - start) / 1_000_000);
    }

    static List<Group> groups(Settings settings) {
        List<Group> groups = new ArrayList<>();
        for (int size : settings.sizes()) {
            for (Composition composition : List.of(Composition.BALANCED, Composition.RANDOM)) {
                for (BotBehavior behavior : BotBehavior.values()) {
                    groups.add(new Group(size, composition, behavior, BotPolicy.Version.CURRENT));
                }
                if (settings.includeLegacyStrategic()) {
                    groups.add(new Group(size, composition, BotBehavior.STRATEGIC, BotPolicy.Version.V1));
                }
            }
        }
        return groups;
    }

    private static GroupResult simulateGroup(Settings settings, Group group, int first, int stride, long[] seeds) {
        var result = new GroupResult(group, Math.ceilDiv(settings.games() - first, stride));
        var preset = SimulationPreset.builder().participants(group.size()).rules(settings.rules())
                .composition(group.composition()).behavior(group.behavior()).build();
        Map<RoleId, Integer> balanced = group.composition() == Composition.BALANCED ? preset.roleCounts(0) : null;
        for (int game = first; game < settings.games(); game += stride) {
            long seed = seeds[game / stride];
            var counts = balanced == null ? preset.roleCounts(seed) : balanced;
            String distribution = distribution(counts);
            Games composition = result.compositions.computeIfAbsent(distribution, ignored -> new Games());
            composition.attempts++;
            result.games.attempts++;
            result.offered(counts);
            SimulationRun run = null;
            String reason = "";
            String detail = "";
            try {
                run = SimulationRun.headless(settings.rules(), seed, counts, group.behavior(), group.version());
                reason = runToLimit(run, settings);
            } catch (RuntimeException error) {
                reason = "ERROR";
                detail = error.getClass().getSimpleName() + ": " + error.getMessage();
            }
            switch (reason) {
                case "" -> result.finished(run, run.session().result(), composition);
                case "TIME_LIMIT", "NIGHT_LIMIT" -> {
                    result.games.limited++;
                    composition.limited++;
                }
                default -> {
                    result.games.failed++;
                    composition.failed++;
                }
            }
            if (!reason.isEmpty()) result.anomalies.add(anomaly(game, seed, distribution, run, reason, detail));
        }
        Arrays.sort(result.durations, 0, result.games.completed);
        return result;
    }

    private static String runToLimit(SimulationRun run, Settings settings) {
        int clockless = 0;
        while (!run.finished() && run.virtualSeconds() < settings.maxSeconds()
                && run.session().night() <= settings.maxNights()) {
            int before = run.virtualSeconds();
            run.advance(1);
            clockless = run.virtualSeconds() == before ? clockless + 1 : 0;
            if (clockless >= MAX_CLOCKLESS_WINDOWS) return "NO_CLOCK_PROGRESS";
        }
        if (run.finished()) return run.session().result().outcome() == Outcome.FORCED ? "FORCED" : "";
        return run.session().night() > settings.maxNights() ? "NIGHT_LIMIT" : "TIME_LIMIT";
    }

    private static String distribution(Map<RoleId, Integer> counts) {
        var parts = new ArrayList<String>();
        for (RoleId role : RoleId.values()) {
            int count = counts.getOrDefault(role, 0);
            if (count > 0) parts.add(role.name() + "=" + count);
        }
        return String.join("|", parts);
    }

    private static Anomaly anomaly(int game, long seed, String distribution, SimulationRun run, String reason,
                                   String detail) {
        if (run == null) return new Anomaly(game + 1, seed, distribution, reason, "", "", 0, 0, detail);
        var session = run.session();
        String turn = session.turn() == null ? "" : session.turn().name();
        return new Anomaly(game + 1, seed, distribution, reason, session.phase().name(), turn, session.night(),
                run.virtualSeconds(), detail);
    }
}
