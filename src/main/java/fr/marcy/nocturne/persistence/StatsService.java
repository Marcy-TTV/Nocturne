package fr.marcy.nocturne.persistence;

import fr.marcy.nocturne.config.ConfigService;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.player.Participant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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

    private final ConfigService config;
    private final Set<UUID> recorded = new HashSet<>();
    public StatsService(JavaPlugin plugin, ConfigService config) { this.config = config; }
    private void increment(UUID id, String counter) {
        String path = "players." + id + "." + counter;
        config.stats().set(path, config.stats().getLong(path, 0) + 1);
    }
    public void vote(UUID id) {
        increment(id, "votes");
        // Writes happen asynchronously in ConfigService, never from a gameplay callback.
        config.saveStats();
    }
    public void individual(GameSession session, UUID id) {
        String marker = "awards." + session.sessionId() + "." + id;
        if (config.stats().getBoolean(marker, false)) return;
        config.stats().set(marker, true);
        increment(id, "wins"); increment(id, "individual-wins");
        config.saveStats();
    }
    public void record(GameSession session) {
        GameResult result = session.result();
        if (result == null || result.outcome() == GameResult.Outcome.FORCED || !recorded.add(session.sessionId())) return;
        for (Participant participant : session.participants().values()) {
            UUID id = participant.id(); increment(id, "played");
            config.stats().set("players." + id + ".last-name", participant.name());
            boolean teamWin = result.winners().contains(id);
            boolean individualWin = result.individualWinners().contains(id);
            boolean awarded = config.stats().getBoolean("awards." + session.sessionId() + "." + id, false);
            if ((teamWin || individualWin) && !awarded) increment(id, "wins");
            if (teamWin && result.outcome() == GameResult.Outcome.VILLAGE) increment(id, "village-wins");
            if (teamWin && result.outcome() == GameResult.Outcome.WOLVES) increment(id, "wolf-wins");
            if (!awarded && (individualWin || teamWin && (result.outcome() == GameResult.Outcome.WHITE_WOLF || result.outcome() == GameResult.Outcome.LOVERS))) increment(id, "individual-wins");
        }
        var draws = new ArrayList<Map<String,Object>>();
        for (var entry : session.auditTrail()) {
            Map<String,Object> draw = new LinkedHashMap<>();
            draw.put("event", entry.event()); draw.put("player", entry.player().toString());
            draw.put("seed", entry.seed()); draw.put("revision", entry.revision()); draws.add(draw);
        }
        // Written only after the outcome; never expose this audit in player/admin menus.
        config.stats().set("games." + session.sessionId() + ".draws", draws);
        config.stats().set("games." + session.sessionId() + ".outcome", result.outcome().name());
        config.saveStats();
    }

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
        var statsYaml = config.stats();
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
            String prefix = "players." + id + ".";
            long played = statsYaml == null ? 0L : statsYaml.getLong(prefix + "played", 0L);
            long wins = statsYaml == null ? 0L : statsYaml.getLong(prefix + "wins", 0L);
            long villageWins = statsYaml == null ? 0L : statsYaml.getLong(prefix + "village-wins", 0L);
            long wolfWins = statsYaml == null ? 0L : statsYaml.getLong(prefix + "wolf-wins", 0L);
            long individualWins = statsYaml == null ? 0L : statsYaml.getLong(prefix + "individual-wins", 0L);
            long votes = statsYaml == null ? 0L : statsYaml.getLong(prefix + "votes", 0L);
            entries.add(new PlayerStats(id, name, played, wins, villageWins, wolfWins, individualWins, votes, onlineInLobby));
        }
        entries.sort(Comparator.comparingLong(PlayerStats::wins).reversed()
                .thenComparing(Comparator.comparingLong(PlayerStats::played).reversed())
                .thenComparing(PlayerStats::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(PlayerStats::id));
        return List.copyOf(entries);
    }
}
