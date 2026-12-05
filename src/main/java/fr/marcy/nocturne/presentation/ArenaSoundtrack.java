package fr.marcy.nocturne.presentation;

import fr.marcy.nocturne.config.ConfigService;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

/** Plays optional pack cues and manages the exact tracks that must be stopped. */
public final class ArenaSoundtrack {
    private record Tracks(String music, String bed, String effect, float volume) {}
    private final ConfigService config;
    private final Predicate<Player> packLoaded;
    private final Map<UUID, Tracks> playing = new HashMap<>();

    public ArenaSoundtrack(ConfigService config, Predicate<Player> packLoaded) {
        this.config = config;
        this.packLoaded = packLoaded;
    }

    public boolean supported(Player player) { return packLoaded.test(player); }

    private float volume(Player player) {
        String preferences = "personal." + player.getUniqueId();
        if (!config.bool("sounds", true) || !config.bool(preferences + ".sounds", true)) return 0;
        return Math.clamp(config.integer("soundtrack-volume", 75), 0, 100)
                * Math.clamp(config.integer(preferences + ".soundtrack-volume", 100), 0, 100) / 10000f;
    }

    private static String key(String clip) { return "nocturne:score." + clip; }

    public void play(Player player, String clip, SoundCategory channel, float mix) {
        if (!supported(player)) return;
        float volume = volume(player);
        if (volume == 0) { stop(player); return; }
        UUID id = player.getUniqueId();
        var track = playing.getOrDefault(id, new Tracks(null, null, null, volume));
        String cue = key(clip);
        var next = switch (channel) {
            case MUSIC -> new Tracks(cue, track.bed(), track.effect(), volume);
            case AMBIENT -> new Tracks(track.music(), cue, track.effect(), volume);
            case PLAYERS -> new Tracks(track.music(), track.bed(), cue, volume);
            default -> throw new IllegalArgumentException("Unexpected Nocturne sound channel");
        };
        switch (channel) {
            case MUSIC -> stop(player, track.music(), channel);
            case AMBIENT -> stop(player, track.bed(), channel);
            case PLAYERS -> stop(player, track.effect(), channel);
            default -> { }
        }
        playing.put(id, next);
        player.playSound(player.getLocation(), cue, channel, volume * mix, 1);
    }

    public void publicTransition() {
        playing.replaceAll((id, track) -> {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                stop(player, track.music(), SoundCategory.MUSIC);
                stop(player, track.bed(), SoundCategory.AMBIENT);
            }
            return new Tracks(null, null, track.effect(), track.volume());
        });
    }

    public void applyPreferences() {
        for (UUID id : java.util.List.copyOf(playing.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) playing.remove(id);
            else if (!supported(player) || volume(player) != playing.get(id).volume()) stop(player);
        }
    }

    public void stop(Player player) {
        var track = playing.remove(player.getUniqueId());
        if (track == null) return;
        stop(player, track.music(), SoundCategory.MUSIC);
        stop(player, track.bed(), SoundCategory.AMBIENT);
        stop(player, track.effect(), SoundCategory.PLAYERS);
    }

    void stopEffect(Player player, String clip) {
        UUID id = player.getUniqueId();
        var track = playing.get(id);
        if (track == null || !key(clip).equals(track.effect())) return;
        stop(player, track.effect(), SoundCategory.PLAYERS);
        playing.put(id, new Tracks(track.music(), track.bed(), null, track.volume()));
    }

    public void stopAll() {
        for (UUID id : java.util.List.copyOf(playing.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) stop(player);
        }
        playing.clear();
    }

    private static void stop(Player player, String cue, SoundCategory channel) {
        if (cue != null) player.stopSound(cue, channel);
    }
}
