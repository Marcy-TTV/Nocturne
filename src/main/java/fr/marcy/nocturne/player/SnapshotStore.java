package fr.marcy.nocturne.player;

import fr.marcy.nocturne.config.ConfigService;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Durable original-state store. Capturing never mutates the player; the caller must
 * wait for capture to return before giving a journal or clearing an inventory.
 * A crash keeps entries available for the next connection, including offline players.
 */
public final class SnapshotStore {
    private final JavaPlugin plugin;
    private final ConfigService config;
    private final Map<UUID, PlayerSnapshot> cache = new HashMap<>();

    public SnapshotStore(JavaPlugin plugin, ConfigService config) { this.plugin = plugin; this.config = config; }

    public boolean has(UUID id) { return config.playerState().isConfigurationSection("players." + id); }

    public void evictCache(UUID id) { cache.remove(id); }

    private Optional<PlayerSnapshot> snapshot(Player player) {
        UUID id = player.getUniqueId();
        var section = config.playerState().getConfigurationSection("players." + id);
        if (section == null) {
            cache.remove(id);
            return Optional.empty();
        }
        PlayerSnapshot cached = cache.get(id);
        if (cached != null) return Optional.of(cached);
        try {
            PlayerSnapshot snapshot = PlayerSnapshot.deserialize(section, player.getInventory().getExtraContents().length);
            cache.put(id, snapshot);
            return Optional.of(snapshot);
        } catch (IllegalArgumentException error) {
            plugin.getLogger().severe("État d’origine illisible pour " + id + " : " + error.getMessage());
            throw new IllegalStateException("Votre état sauvegardé doit être réparé avant de rejoindre Nocturne.", error);
        }
    }

    public PlayerSnapshot capture(Player player) {
        UUID id = player.getUniqueId();
        Optional<PlayerSnapshot> existing = snapshot(player);
        if (existing.isPresent()) return existing.get();
        PlayerSnapshot snapshot = PlayerSnapshot.capture(player);
        String key = "players." + id;
        config.playerState().createSection(key, snapshot.serialize());
        try { config.savePlayerStateNow(); }
        catch (IllegalStateException error) { config.playerState().set(key, null); throw error; }
        cache.put(id, snapshot);
        return snapshot;
    }

    public boolean restore(Player player) {
        UUID id = player.getUniqueId();
        Optional<PlayerSnapshot> snapshot = snapshot(player);
        if (snapshot.isEmpty()) return false;
        try {
            snapshot.get().restore(player);
            // Persist the restored Minecraft inventory before dropping the durable recovery entry.
            player.saveData();
        } catch (RuntimeException error) {
            throw new IllegalStateException("Restauration incomplète : " + error.getMessage(), error);
        }
        String key = "players." + id;
        config.playerState().set(key, null);
        try { config.savePlayerStateNow(); }
        catch (IllegalStateException error) {
            // Keep the recovery copy when removal could not be persisted.
            config.playerState().createSection(key, snapshot.get().serialize());
            throw error;
        }
        cache.remove(id);
        return true;
    }
}
