package fr.marcy.nocturne.presentation;

import fr.marcy.nocturne.world.ArenaManager;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Public cues. The score is independent of night turns, inventories and role assignments. */
public final class ArenaAtmosphere {
    public static final int COUNCIL_CALL_SECONDS = 8;
    private static final int BEAT_TICKS = 6;
    private static final int FINALE_HOLD_TICKS = 20;
    private static final int SCENERY_COUNT = 8;
    private record Note(Supplier<Sound> instrument, float pitch) {}

    public enum Scene {
        LOBBY(0xE9BC73),
        INTRO(0xDDC486, note(() -> Sound.BLOCK_NOTE_BLOCK_BELL, 0.71f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_HARP, 0.89f), note(() -> Sound.BLOCK_NOTE_BLOCK_HARP, 0.75f)),
        NIGHT(0x91A8ED, note(() -> Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.50f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_BASS, 0.67f), note(() -> Sound.BLOCK_NOTE_BLOCK_CHIME, 0.71f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_BASS, 0.50f)),
        DAWN(0xFFD185, note(() -> Sound.BLOCK_NOTE_BLOCK_HARP, 0.89f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_HARP, 1.12f), note(() -> Sound.BLOCK_NOTE_BLOCK_CHIME, 1.33f),
                note(() -> Sound.BLOCK_BELL_USE, 1.18f)),
        ELECTION(0xE4C982, note(() -> Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.84f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_BELL, 1.12f), note(() -> Sound.BLOCK_NOTE_BLOCK_HARP, 1.33f)),
        DISCUSSION(0x79DCC6, note(() -> Sound.BLOCK_NOTE_BLOCK_HARP, 1.06f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_HARP, 1.33f), note(() -> Sound.BLOCK_NOTE_BLOCK_FLUTE, 1.19f)),
        TRIBUNAL(0xDFC191, note(() -> Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.67f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_BELL, 0.92f), note(() -> Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.75f)),
        DEFENSE(0xFFE5A2, note(() -> Sound.BLOCK_NOTE_BLOCK_BELL, 0.82f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_FLUTE, 1.12f)),
        VOTE(0xFF815D, note(() -> Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.71f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.67f), note(() -> Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.84f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_BELL, 0.71f)),
        CANDLES(0x9E82DC, note(() -> Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.52f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_CHIME, 0.63f), note(() -> Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.61f)),
        GRACE(0xFFE5A2, note(() -> Sound.BLOCK_NOTE_BLOCK_BELL, 0.72f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_HARP, 1.06f), note(() -> Sound.BLOCK_NOTE_BLOCK_HARP, 1.36f)),
        VERDICT(0xFFBF76, note(() -> Sound.BLOCK_NOTE_BLOCK_BELL, 0.84f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_HARP, 1.06f), note(() -> Sound.BLOCK_NOTE_BLOCK_CHIME, 1.33f)),
        WOLVES(0xDD6381, note(() -> Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.50f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_BASS, 0.71f), note(() -> Sound.BLOCK_NOTE_BLOCK_BASS, 0.50f)),
        WHITE_WOLF(0xCFEDF5, note(() -> Sound.BLOCK_NOTE_BLOCK_CHIME, 1.41f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.94f), note(() -> Sound.BLOCK_NOTE_BLOCK_CHIME, 0.71f)),
        LOVERS(0xE6A2DD, note(() -> Sound.BLOCK_NOTE_BLOCK_HARP, 0.89f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_HARP, 1.19f), note(() -> Sound.BLOCK_NOTE_BLOCK_FLUTE, 1.41f)),
        DRAW(0xA5AFC7, note(() -> Sound.BLOCK_NOTE_BLOCK_CHIME, 0.73f),
                note(() -> Sound.BLOCK_NOTE_BLOCK_HARP, 0.67f));

        private final Color color;
        private final List<Note> notes;

        Scene(int rgb, Note... notes) {
            this.color = Color.fromRGB(rgb);
            this.notes = List.of(notes);
        }

        String score() {
            return switch (this) {
                case INTRO -> "theme";
                case VERDICT -> "village";
                case CANDLES -> "vote";
                case GRACE -> "dawn";
                case DEFENSE -> "election";
                default -> name().toLowerCase(java.util.Locale.ROOT);
            };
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
    private final ArenaSoundtrack soundtrack;
    private final IntSupplier intensity;
    private final Predicate<Player> reducedMotion;
    private Scene scene = Scene.LOBBY;
    private BukkitTask cue;
    private int pulse;
    private boolean paused;
    private boolean votePulse;
    private final List<BlockDisplay> scenery = new ArrayList<>();

    public ArenaAtmosphere(JavaPlugin plugin, ArenaManager arena,
                           Supplier<? extends Collection<? extends Player>> audience,
                           PlayerSound sound, ArenaSoundtrack soundtrack, IntSupplier intensity, Predicate<Player> reducedMotion) {
        this.plugin = plugin;
        this.arena = arena;
        this.audience = audience;
        this.sound = sound;
        this.soundtrack = soundtrack;
        this.intensity = intensity;
        this.reducedMotion = reducedMotion;
    }

    private static Note note(Supplier<Sound> sound, float pitch) { return new Note(sound, pitch); }

    public void play(Scene next, int phaseSeconds) {
        play(next, phaseSeconds, List.of());
    }

    public boolean canSeeFinale(Player player) {
        Location center = arena.center();
        return center != null && arena.controlsTime() && intensity.getAsInt() > 0 && stageViewer(player, center);
    }

    public static int finaleResultsDelay(Scene scene, int phaseSeconds) {
        if (FinaleEmblem.forScene(scene) == null || phaseSeconds < 3) return 0;
        return (beatCount(scene, phaseSeconds) - 1) * BEAT_TICKS + FINALE_HOLD_TICKS;
    }

    public void dawn(int phaseSeconds, List<Location> vacantSeats) {
        play(Scene.DAWN, phaseSeconds, vacantSeats);
    }

    private void play(Scene next, int phaseSeconds, List<Location> vacantSeats) {
        cancelCue();
        soundtrack.publicTransition();
        scene = next;
        pulse = 0;
        votePulse = false;
        Location center = arena.center();
        if (center != null && next != Scene.LOBBY) for (Player player : audience.get()) {
            if (nearby(player, center)) soundtrack.play(player, next.score(), SoundCategory.MUSIC, 0.72f);
        }
        int beats = beatCount(next, phaseSeconds);
        if (beats == 0) return;
        playBeat(next, 0, vacantSeats);
        int[] beat = {1};
        cue = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (beat[0] >= beats) cancelCue();
            else playBeat(next, beat[0]++, vacantSeats);
        }, BEAT_TICKS, BEAT_TICKS);
    }

    private static int beatCount(Scene scene, int phaseSeconds) {
        return Math.min(scene.notes.size(), 1 + (Math.max(1, phaseSeconds) * 20 - 1) / BEAT_TICKS);
    }

    private void playBeat(Scene active, int beat, List<Location> vacantSeats) {
        Location center = arena.center();
        if (center == null) return;
        var note = active.notes.get(beat);
        int effects = Math.clamp(intensity.getAsInt(), 0, 2);
        boolean staged = arena.controlsTime();
        boolean observatory = hasCrescent(center);
        Location phaseLandmark = !arena.importedVillage() ? null : switch (active) {
            case NIGHT -> arena.landmark(ArenaManager.Landmark.VIGIL);
            case DAWN -> arena.landmark(ArenaManager.Landmark.DAWN);
            default -> null;
        };
        FinaleEmblem emblem = FinaleEmblem.forScene(active);
        var finaleDust = emblem == null ? null : new Particle.DustOptions(active.color, 1.35f + beat * 0.2f);
        var viewers = audience.get();
        if (observatory && effects > 0 && viewers.stream().anyMatch(player -> stageViewer(player, center))) {
            animateScenery(center, active, beat);
        }
        for (Player player : viewers) {
            for (BlockDisplay display : scenery) {
                if (stageViewer(player, center)) player.showEntity(plugin, display);
                else player.hideEntity(plugin, display);
            }
            if (phaseLandmark != null && effects > 0 && stageViewer(player, phaseLandmark)) {
                ring(player, phaseLandmark, active.color, 1.25 + 0.25 * beat, 0.65, beat, 6, 0.85f);
            }
            if (!nearby(player, center)) continue;
            if (!soundtrack.supported(player)) sound.play(player, note.instrument().get(), 0.55f, note.pitch());
            if (!staged || effects == 0 || reducedMotion.test(player)) continue;
            if (emblem != null) {
                emblem.show(player, center, finaleDust, beat, effects);
                continue;
            }
            double radius = switch (active) {
                case NIGHT -> 12.5 - 2.8 * beat;
                case VOTE, CANDLES -> 7 + beat;
                case ELECTION, DISCUSSION -> 7 + 1.6 * beat;
                default -> 3 + 3.0 * beat;
            };
            ring(player, center, active.color, radius, 0.8 + beat * 0.45, beat * 0.35, 12 * effects, 1.25f);
            if (observatory) ring(player, center, active.color, 6.5, 12 + beat * 0.55,
                    -beat * 0.6, 8 * effects, 1.45f);
            for (Location seat : vacantSeats) {
                if (seat.getWorld() != center.getWorld()) continue;
                player.spawnParticle(Particle.SOUL, seat.getX(), seat.getY() + 0.45 + beat * 0.6, seat.getZ(),
                        3 * effects, 0.28, 0.12, 0.28, 0.015);
            }
        }
    }

    private void animateScenery(Location center, Scene active, int beat) {
        Material glass = switch (active) {
            case NIGHT -> Material.BLUE_STAINED_GLASS;
            case CANDLES, LOVERS -> Material.PURPLE_STAINED_GLASS;
            case WOLVES, VOTE -> Material.RED_STAINED_GLASS;
            case DISCUSSION, WHITE_WOLF -> Material.CYAN_STAINED_GLASS;
            default -> Material.ORANGE_STAINED_GLASS;
        };
        boolean inward = active == Scene.NIGHT || active == Scene.CANDLES;
        double radius = inward ? 9.0 - 1.7 * beat : 3.0 + 1.45 * beat;
        for (int i = 0; i < SCENERY_COUNT; i++) {
            double angle = Math.TAU * i / SCENERY_COUNT + (inward ? 1 : -1) * beat * 0.24;
            Location target = center.clone().add(Math.cos(angle) * radius, 2.5 + 0.45 * beat, Math.sin(angle) * radius);
            target.setYaw((float) Math.toDegrees(angle));
            if (i < scenery.size()) {
                scenery.get(i).teleport(target);
                continue;
            }
            var display = center.getWorld().spawn(target, BlockDisplay.class, entity -> {
                entity.setVisibleByDefault(false);
                entity.setPersistent(false);
                entity.setInvulnerable(true);
                entity.setTeleportDuration(BEAT_TICKS);
                entity.setBrightness(new Display.Brightness(15, 15));
                entity.setBlock(glass.createBlockData());
                var transform = entity.getTransformation();
                transform.getScale().set(0.48f);
                transform.getTranslation().set(-0.24f, -0.24f, -0.24f);
                entity.setTransformation(transform);
            });
            scenery.add(display);
        }
    }

    private boolean stageViewer(Player player, Location center) {
        return !reducedMotion.test(player) && nearby(player, center);
    }

    public void ambient(int remainingSeconds, boolean closingCouncil) {
        soundtrack.applyPreferences();
        if (paused) return;
        pulse++;
        Location center = arena.center();
        if (center == null) return;
        if ((scene == Scene.VOTE || scene == Scene.CANDLES) && remainingSeconds <= 8 && remainingSeconds > 0 && !votePulse) {
            votePulse = true;
            for (Player player : audience.get()) {
                if (nearby(player, center)) soundtrack.play(player, "vote_pulse", SoundCategory.AMBIENT, 0.62f);
            }
        }
        if (pulse % 3 != 0 || !arena.controlsTime()) return;
        boolean observatory = hasCrescent(center);
        int effects = Math.clamp(intensity.getAsInt(), 0, 2);
        for (Player player : audience.get()) {
            if (!nearby(player, center)) continue;
            if (arena.generatedMap() && effects > 0 && !reducedMotion.test(player)) {
                ring(player, center, scene.color, observatory ? 7.4 : 5.5, observatory ? 13.25 : 1.45,
                        pulse * 0.16, 8 * effects, 1.10f);
            }
            if (!closingCouncil && pulse % 15 == 0 && (scene == Scene.NIGHT || scene == Scene.LOBBY || scene == Scene.DISCUSSION)) {
                if (soundtrack.supported(player)) {
                    soundtrack.play(player, scene == Scene.NIGHT ? "night_air" : "village_air", SoundCategory.AMBIENT, 0.46f);
                } else if (scene == Scene.NIGHT) {
                    sound.play(player, Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.18f, 0.50f);
                }
            }
        }
    }

    public void councilCall(int remainingSeconds, boolean first) {
        Location center = arena.center();
        if (center == null || !arena.villageMap()) return;
        var ember = new Particle.DustOptions(Color.fromRGB(0xFFD185), 1.35f);
        var tip = new Particle.DustOptions(Color.fromRGB(0xFFF1C9), 1.65f);
        int effects = Math.clamp(intensity.getAsInt(), 0, 2);
        double radius = 5 + remainingSeconds * 3.5;
        for (Player player : audience.get()) {
            if (player.getWorld() != center.getWorld()) continue;
            if (first) {
                if (soundtrack.supported(player)) soundtrack.play(player, "council_call", SoundCategory.AMBIENT, 0.92f);
                else sound.play(player, Sound.BLOCK_BELL_USE, 0.75f, 0.7f);
            }
            if (effects == 0 || reducedMotion.test(player)) continue;
            for (int direction = 0; direction < 4; direction++) {
                double angle = direction * Math.PI / 2;
                for (int point = 0; point < 3 * effects; point++) {
                    double r = radius + point * 0.9;
                    double y = 0.35 + Math.sin(point * 0.6) * 0.24;
                    player.spawnParticle(Particle.DUST, center.getX() + Math.cos(angle) * r,
                            center.getY() + y, center.getZ() + Math.sin(angle) * r,
                            1, 0, 0, 0, 0, point == 0 ? tip : ember);
                }
            }
            ring(player, center, Color.fromRGB(0xFFD185), 5, 1.35, radius * 0.12, 8 * effects, 1.2f);
        }
    }

    private static boolean nearby(Player player, Location center) {
        return player.getWorld() == center.getWorld() && player.getLocation().distanceSquared(center) <= 48 * 48;
    }
    private static boolean hasCrescent(Location center) {
        String world = center.getWorld().getName();
        return ArenaManager.OBSERVATORY_NAME.equals(world) || ArenaManager.isVillageWorld(world);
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
        if (value && !paused) soundtrack.stopAll();
        paused = value;
        if (value) cancelCue();
    }

    public void reset() {
        cancelCue();
        soundtrack.stopAll();
        scene = Scene.LOBBY;
        pulse = 0;
        paused = false;
    }

    private void cancelCue() {
        if (cue != null) {
            cue.cancel();
            cue = null;
        }
        for (BlockDisplay display : scenery) display.remove();
        scenery.clear();
    }
}
