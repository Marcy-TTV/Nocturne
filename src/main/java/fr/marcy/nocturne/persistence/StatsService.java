package fr.marcy.nocturne.persistence;

import fr.marcy.nocturne.config.ConfigService;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.GameSession.ChronicleEntry;
import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Each completed session is accounted once; serialized snapshots are persisted atomically. */
public final class StatsService {
    public record PlayerStats(
            UUID id,
            String name,
            long played,
            long wins,
            long villageWins,
            long wolfWins,
            long individualWins,
            long votes,
            boolean onlineInLobby) {}
    public record RecentGame(Instant finishedAt, RoleId role, GameResult.Outcome outcome, boolean won, int nights, UUID match) {}
    public record RoleStats(long played, long wins) {}
    public enum Distinction {
        COPPER("Cercle de cuivre", 5, "parties terminées"),
        VILLAGE("Gardien du Val", 3, "victoires du Village"),
        WOLVES("Crocs d’argile", 3, "victoires de la Meute"),
        DESTINY("Destin singulier", 1, "victoire individuelle");

        public final String title;
        public final int threshold;
        public final String requirement;

        Distinction(String title, int threshold, String requirement) {
            this.title = title;
            this.threshold = threshold;
            this.requirement = requirement;
        }

        public long progress(PlayerStats stats) {
            return switch (this) {
                case COPPER -> stats.played();
                case VILLAGE -> stats.villageWins();
                case WOLVES -> stats.wolfWins();
                case DESTINY -> stats.individualWins();
            };
        }

        public boolean unlocked(PlayerStats stats) { return progress(stats) >= threshold; }
    }
    private static final int RECENT_LIMIT = 12;
    private static final int CHRONICLE_LIMIT = 64;

    private static final int VOTE_SAVE_INTERVAL_SECONDS = 5;
    private final YamlConfiguration stats;
    private final Runnable saveSnapshot;
    private final Set<UUID> recorded = new HashSet<>();
    private int voteSaveCountdown;

    public StatsService(JavaPlugin plugin, ConfigService config) {
        this(config.stats(), config::saveStats);
    }

    StatsService(YamlConfiguration stats, Runnable saveSnapshot) {
        this.stats = stats;
        this.saveSnapshot = saveSnapshot;
    }

    private void increment(UUID id, String counter) {
        add(id, counter, 1);
    }

    private void add(UUID id, String counter, int amount) {
        String path = "players." + id + "." + counter;
        stats.set(path, stats.getLong(path, 0) + amount);
    }

    public void countBallots(Map<UUID, Integer> ballots) {
        if (ballots.isEmpty()) return;
        ballots.forEach((player, count) -> add(player, "votes", count));
        if (voteSaveCountdown == 0) voteSaveCountdown = VOTE_SAVE_INTERVAL_SECONDS;
    }

    /** Called once per second on the server thread. */
    public void tick() {
        if (voteSaveCountdown > 1) voteSaveCountdown--;
        else flushVotes();
    }

    public void flushVotes() {
        if (voteSaveCountdown > 0) save();
    }

    private void save() {
        saveSnapshot.run();
        voteSaveCountdown = 0;
    }
    public void individual(GameSession session, UUID id) {
        String marker = "awards." + session.sessionId() + "." + id;
        if (stats.getBoolean(marker, false)) return;
        stats.set(marker, true);
        increment(id, "wins"); increment(id, "individual-wins");
        save();
    }
    public void record(GameSession session) {
        GameResult result = session.result();
        if (result == null || result.outcome() == GameResult.Outcome.FORCED || !recorded.add(session.sessionId())) return;
        String finishedAt = Instant.now().toString();
        boolean individualOutcome = switch (result.outcome()) {
            case WHITE_WOLF, LOVERS, ANGEL, FLUTE_PLAYER, ABOMINABLE_SECTARIAN -> true;
            default -> false;
        };
        for (Participant participant : session.participants().values()) {
            UUID id = participant.id(); increment(id, "played");
            stats.set("players." + id + ".last-name", participant.name());
            boolean teamWin = result.winners().contains(id);
            boolean individualWin = result.individualWinners().contains(id);
            boolean awarded = stats.getBoolean("awards." + session.sessionId() + "." + id, false);
            if ((teamWin || individualWin) && !awarded) increment(id, "wins");
            if (teamWin && result.outcome() == GameResult.Outcome.VILLAGE) increment(id, "village-wins");
            if (teamWin && result.outcome() == GameResult.Outcome.WOLVES) increment(id, "wolf-wins");
            if (!awarded && (individualWin || teamWin && individualOutcome)) increment(id, "individual-wins");
            if (participant.role() != null) {
                recordRole(id, participant.role(), teamWin || individualWin);
                String recent = "players." + id + ".recent";
                var history = new ArrayList<Map<?, ?>>();
                history.add(Map.of("finished-at", finishedAt, "role", participant.role().name(),
                        "outcome", result.outcome().name(), "won", teamWin || individualWin, "nights", session.night(),
                        "match", session.sessionId().toString()));
                history.addAll(stats.getMapList(recent).stream().limit(RECENT_LIMIT - 1L).toList());
                stats.set(recent, history);
            }
        }
        var draws = new ArrayList<Map<String,Object>>();
        for (var entry : session.auditTrail()) {
            Map<String,Object> draw = new LinkedHashMap<>();
            draw.put("event", entry.event()); draw.put("player", entry.player().toString());
            draw.put("seed", entry.seed()); draw.put("revision", entry.revision()); draws.add(draw);
        }
        // Written only after the outcome; never expose this audit in player/admin menus.
        stats.set("games." + session.sessionId() + ".draws", draws);
        stats.set("games." + session.sessionId() + ".outcome", result.outcome().name());
        rememberChronicle(session);
        save();
    }

    public Map<RoleId, RoleStats> roleStats(UUID player) {
        String path = roleStatsPath(player);
        var totals = new EnumMap<RoleId, RoleStats>(RoleId.class);
        if (stats.isConfigurationSection(path)) {
            for (RoleId role : RoleId.values()) {
                String entry = path + "." + role.name();
                long played = Math.max(0, stats.getLong(entry + ".played"));
                if (played == 0) continue;
                totals.put(role, new RoleStats(played, Math.clamp(stats.getLong(entry + ".wins"), 0, played)));
            }
        } else {
            for (RecentGame game : recentGames(player)) {
                totals.merge(game.role(), new RoleStats(1, game.won() ? 1 : 0),
                        (older, recent) -> new RoleStats(older.played() + recent.played(), older.wins() + recent.wins()));
            }
        }
        return Collections.unmodifiableMap(totals);
    }

    private void recordRole(UUID player, RoleId role, boolean won) {
        String path = roleStatsPath(player);
        if (!stats.isConfigurationSection(path)) {
            // Seed once from the retained history before appending the just-completed match.
            roleStats(player).forEach((known, totals) -> {
                String entry = path + "." + known.name();
                stats.set(entry + ".played", totals.played());
                stats.set(entry + ".wins", totals.wins());
            });
        }
        increment(player, "by-role." + role.name() + ".played");
        if (won) increment(player, "by-role." + role.name() + ".wins");
    }

    private static String roleStatsPath(UUID player) {
        return "players." + player + ".by-role";
    }

    private void rememberChronicle(GameSession session) {
        String id = session.sessionId().toString();
        var entries = session.chronicle().stream().map(entry -> Map.of(
                "night", entry.night(), "key", entry.key(), "values", entry.values())).toList();
        if (entries.isEmpty()) return;
        stats.set("chronicles." + id, entries);
        var previous = stats.getStringList("chronicle-order");
        var retained = new LinkedHashSet<String>();
        retained.add(id);
        for (String older : previous) {
            if (parseId(older) == null || retained.contains(older)) continue;
            if (retained.size() < CHRONICLE_LIMIT) retained.add(older);
            else stats.set("chronicles." + older, null);
        }
        stats.set("chronicle-order", List.copyOf(retained));
    }

    public List<ChronicleEntry> replay(UUID viewer, UUID match) {
        if (match == null) return List.of();
        var game = recentGames(viewer).stream().filter(g -> match.equals(g.match())).findFirst().orElse(null);
        if (game == null) return List.of();
        var ending = ChronicleEntry.ending(game.nights(), game.outcome());
        boolean recordedEnding = false;
        var ordered = new ArrayList<ChronicleEntry>();
        for (Map<?, ?> entry : stats.getMapList("chronicles." + match)) {
            if (!(entry.get("night") instanceof Number night) || !(entry.get("key") instanceof String key)
                    || !(entry.get("values") instanceof Map<?, ?> values)) continue;
            var visible = ChronicleEntry.visible(night.intValue(), key, values);
            if (visible == null) continue;
            if (visible.isEnding()) recordedEnding |= visible.equals(ending);
            else ordered.add(visible);
            if (ordered.size() == 83) break;
        }
        // Close legacy archives too, but keep expired ones unavailable.
        if (ordered.isEmpty() && !recordedEnding) return List.of();
        ordered.addFirst(ending);
        return List.copyOf(ordered.reversed());
    }

    private static UUID parseId(Object raw) {
        if (!(raw instanceof String id) || id.length() != 36) return null;
        try { return UUID.fromString(id); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    public List<RecentGame> recentGames(UUID id) {
        var result = new ArrayList<RecentGame>();
        for (Map<?, ?> entry : stats.getMapList("players." + id + ".recent")) {
            try {
                if (!(entry.get("nights") instanceof Number count) || count.intValue() < 0
                        || !(entry.get("won") instanceof Boolean winner)) continue;
                var outcome = GameResult.Outcome.valueOf(String.valueOf(entry.get("outcome")));
                if (outcome == GameResult.Outcome.FORCED) continue;
                result.add(new RecentGame(Instant.parse(String.valueOf(entry.get("finished-at"))),
                        RoleId.valueOf(String.valueOf(entry.get("role"))), outcome, winner, count.intValue(),
                        parseId(entry.get("match"))));
                if (result.size() == RECENT_LIMIT) break;
            } catch (IllegalArgumentException | DateTimeParseException ignored) {
                // A damaged historical entry should not make the player's dossier unreadable.
            }
        }
        return List.copyOf(result);
    }

    public PlayerStats personal(UUID id, String name) {
        return readPlayer(id, name, true);
    }

    public String activeTitle(UUID id, String name, String selection) {
        if (selection == null || selection.isBlank()) return null;
        try {
            var distinction = Distinction.valueOf(selection);
            return distinction.unlocked(personal(id, name)) ? distinction.title : null;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private PlayerStats readPlayer(UUID id, String name, boolean onlineInLobby) {
        String prefix = "players." + id + ".";
        return new PlayerStats(id, name, count(prefix + "played"), count(prefix + "wins"),
                count(prefix + "village-wins"), count(prefix + "wolf-wins"), count(prefix + "individual-wins"),
                count(prefix + "votes"), onlineInLobby);
    }

    private long count(String path) { return stats == null ? 0 : stats.getLong(path, 0L); }

    public List<PlayerStats> listAll(Collection<Participant> lobbyParticipants) {
        Map<UUID, Participant> lobbyById = new LinkedHashMap<>();
        if (lobbyParticipants != null) {
            for (Participant participant : lobbyParticipants) {
                if (participant != null && participant.id() != null) {
                    lobbyById.put(participant.id(), participant);
                }
            }
        }
        Set<UUID> allIds = new LinkedHashSet<>(lobbyById.keySet());
        var statsYaml = stats;
        if (statsYaml != null) {
            var playersSection = statsYaml.getConfigurationSection("players");
            if (playersSection != null) {
                for (String rawKey : playersSection.getKeys(false)) {
                    try {
                        allIds.add(UUID.fromString(rawKey));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        }
        List<PlayerStats> entries = new ArrayList<>(allIds.size());
        for (UUID id : allIds) {
            Participant lobby = lobbyById.get(id);
            boolean onlineInLobby = lobby != null;
            String storedName = statsYaml == null ? null : statsYaml.getString("players." + id + ".last-name");
            String name;
            if (lobby != null && lobby.name() != null && !lobby.name().isBlank()) {
                name = lobby.name();
            } else if (storedName != null && !storedName.isBlank()) {
                name = storedName;
            } else {
                name = id.toString().substring(0, 8);
            }
            entries.add(readPlayer(id, name, onlineInLobby));
        }
        entries.sort(Comparator.comparingLong(PlayerStats::wins).reversed()
                .thenComparing(Comparator.comparingLong(PlayerStats::played).reversed())
                .thenComparing(PlayerStats::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(PlayerStats::id));
        return List.copyOf(entries);
    }
}
