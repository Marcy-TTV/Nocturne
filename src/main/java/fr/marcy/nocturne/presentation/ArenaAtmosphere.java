package fr.marcy.nocturne.presentation;

import fr.marcy.nocturne.world.ArenaManager;
import java.util.Collection;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Public cues. The score is independent of night turns, inventories and role assignments. */
public final class ArenaAtmosphere {
    private static final int BEAT_TICKS = 6;
    private record Note(Sound instrument, float pitch) {}

    public enum Scene {
        LOBBY(0xE9BC73),
        NIGHT(0x91A8ED, note(Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.50f),
                note(Sound.BLOCK_NOTE_BLOCK_BASS, 0.67f), note(Sound.BLOCK_NOTE_BLOCK_CHIME, 0.71f),
                note(Sound.BLOCK_NOTE_BLOCK_BASS, 0.50f)),
        DAWN(0xFFD185, note(Sound.BLOCK_NOTE_BLOCK_HARP, 0.89f),
                note(Sound.BLOCK_NOTE_BLOCK_HARP, 1.12f), note(Sound.BLOCK_NOTE_BLOCK_CHIME, 1.33f),
                note(Sound.BLOCK_BELL_USE, 1.18f)),
        ELECTION(0xE4C982, note(Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.84f),
                note(Sound.BLOCK_NOTE_BLOCK_BELL, 1.12f), note(Sound.BLOCK_NOTE_BLOCK_HARP, 1.33f)),
        DISCUSSION(0x79DCC6, note(Sound.BLOCK_NOTE_BLOCK_HARP, 1.06f),
                note(Sound.BLOCK_NOTE_BLOCK_HARP, 1.33f), note(Sound.BLOCK_NOTE_BLOCK_FLUTE, 1.19f)),
        VOTE(0xFF815D, note(Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.71f),
                note(Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.67f), note(Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.84f),
                note(Sound.BLOCK_NOTE_BLOCK_BELL, 0.71f)),
        VERDICT(0xFFBF76, note(Sound.BLOCK_NOTE_BLOCK_BELL, 0.84f),
                note(Sound.BLOCK_NOTE_BLOCK_HARP, 1.06f), note(Sound.BLOCK_NOTE_BLOCK_CHIME, 1.33f)),
        WOLVES(0xDD6381, note(Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.50f),
                note(Sound.BLOCK_NOTE_BLOCK_BASS, 0.71f), note(Sound.BLOCK_NOTE_BLOCK_BASS, 0.50f)),
        WHITE_WOLF(0xCFEDF5, note(Sound.BLOCK_NOTE_BLOCK_CHIME, 1.41f),
                note(Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.94f), note(Sound.BLOCK_NOTE_BLOCK_CHIME, 0.71f)),
        LOVERS(0xE6A2DD, note(Sound.BLOCK_NOTE_BLOCK_HARP, 0.89f),
                note(Sound.BLOCK_NOTE_BLOCK_HARP, 1.19f), note(Sound.BLOCK_NOTE_BLOCK_FLUTE, 1.41f));

        private final Color color;
        private final List<Note> notes;

        Scene(int rgb, Note... notes) {
            this.color = Color.fromRGB(rgb);
            this.notes = List.of(notes);
        }
    }

    @FunctionalInterface
    public interface PlayerSound {
        void play(Player player, Sound sound, float volume, float pitch);
    }

    private final JavaPlugin plugin;
    private final ArenaManager arena;
    private final Supplier<? extends Collection<? extends Player>> audience;
    private final PlayerSound sound;
    private final IntSupplier intensity;
    private Scene scene = Scene.LOBBY;
    private BukkitTask cue;
    private int pulse;
    private boolean paused;

    public ArenaAtmosphere(JavaPlugin plugin, ArenaManager arena,
                           Supplier<? extends Collection<? extends Player>> audience,
                           PlayerSound sound, IntSupplier intensity) {
        this.plugin = plugin;
        this.arena = arena;
        this.audience = audience;
        this.sound = sound;
        this.intensity = intensity;
    }

    private static Note note(Sound sound, float pitch) { return new Note(sound, pitch); }

    public void play(Scene next, int phaseSeconds) {
        cancelCue();
        scene = next;
        pulse = 0;
        int beats = Math.min(scene.notes.size(), 1 + (Math.max(1, phaseSeconds) * 20 - 1) / BEAT_TICKS);
        if (beats == 0) return;
        playBeat(next, 0);
        if (beats == 1) return;
        int[] beat = {1};
        cue = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            playBeat(next, beat[0]++);
            if (beat[0] >= beats) cancelCue();
        }, BEAT_TICKS, BEAT_TICKS);
    }

    private void playBeat(Scene active, int beat) {
        Location center = arena.center();
        if (center == null) return;
        var note = active.notes.get(beat);
        int effects = Math.clamp(intensity.getAsInt(), 0, 2);
        boolean generated = arena.generatedMap();
        boolean observatory = ArenaManager.OBSERVATORY_NAME.equals(center.getWorld().getName());
        for (Player player : audience.get()) {
            if (!nearby(player, center)) continue;
            sound.play(player, note.instrument(), 0.55f, note.pitch());
            if (!generated || effects == 0) continue;
            double radius = switch (active) {
                case NIGHT -> 12.5 - 2.8 * beat;
                case VOTE -> 7 + beat;
                case ELECTION, DISCUSSION -> 7 + 1.6 * beat;
                default -> 3 + 3.0 * beat;
            };
            ring(player, center, active.color, radius, 0.8 + beat * 0.45, beat * 0.35, 12 * effects, 1.25f);
            if (observatory) ring(player, center, active.color, 6.5, 12 + beat * 0.55,
                    -beat * 0.6, 8 * effects, 1.45f);
        }
    }

    public void ambient() {
        if (paused) return;
        pulse++;
        if (pulse % 3 != 0 || !arena.generatedMap()) return;
        Location center = arena.center();
        boolean observatory = ArenaManager.OBSERVATORY_NAME.equals(center.getWorld().getName());
        int effects = Math.clamp(intensity.getAsInt(), 0, 2);
        for (Player player : audience.get()) {
            if (!nearby(player, center)) continue;
            if (effects > 0) {
                ring(player, center, scene.color, observatory ? 7.4 : 5.5, observatory ? 13.25 : 1.45,
                        pulse * 0.16, 8 * effects, 1.10f);
            }
            if (scene == Scene.NIGHT && pulse % 15 == 0) {
                sound.play(player, Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.18f, 0.50f);
            }
        }
    }

    private static boolean nearby(Player player, Location center) {
        return player.getWorld() == center.getWorld() && player.getLocation().distanceSquared(center) <= 48 * 48;
    }

    private static void ring(Player player, Location center, Color color, double radius, double height,
                             double rotation, int points, float size) {
        var dust = new Particle.DustOptions(color, size);
        for (int point = 0; point < points; point++) {
            double angle = point * Math.TAU / points + rotation;
            player.spawnParticle(Particle.DUST, center.getX() + Math.cos(angle) * radius, center.getY() + height,
                    center.getZ() + Math.sin(angle) * radius, 1, 0, 0, 0, 0, dust);
        }
    }

    public void paused(boolean value) {
        paused = value;
        if (value) cancelCue();
    }

    public void reset() {
        cancelCue();
        scene = Scene.LOBBY;
        pulse = 0;
        paused = false;
    }

    private void cancelCue() {
        if (cue != null) {
            cue.cancel();
            cue = null;
        }
    }
}
