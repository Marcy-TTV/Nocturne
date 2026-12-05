package fr.marcy.nocturne.presentation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** A voluntary tour that gives control back to spectators when they move or crouch. */
public final class VillagePanorama {
    public enum View { MOON, CATHEDRAL, CRYPT, RAMPART, MILL, COUNCIL, MARKET, STANDS }
    public record Shot(Location camera, Location focus, View view) {}
    private static final int FRAME_TICKS = 4;
    private static final int SHOT_TICKS = 48;
    private static final String RAMPART_SOUND = "rampart_flight";
    private final JavaPlugin plugin;
    private final MessageService messages;
    private final ArenaSoundtrack soundtrack;
    private final ArenaAtmosphere.PlayerSound vanillaSound;
    private final IntSupplier effects;
    private final Map<UUID, Tour> active = new HashMap<>();

    private static final class Tour {
        final Location origin;
        Shot shot;
        int elapsed;
        BukkitTask task;

        Tour(Location origin) { this.origin = origin; }
    }

    public VillagePanorama(JavaPlugin plugin, MessageService messages, ArenaSoundtrack soundtrack,
                           ArenaAtmosphere.PlayerSound vanillaSound, IntSupplier effects) {
        this.plugin = plugin;
        this.messages = messages;
        this.soundtrack = soundtrack;
        this.vanillaSound = vanillaSound;
        this.effects = effects;
    }

    public boolean play(Player player, List<Shot> shots, BooleanSupplier allowed) {
        if (shots.isEmpty() || !allowed.getAsBoolean() || active.containsKey(player.getUniqueId())) return false;
        player.closeInventory();
        var tour = new Tour(player.getLocation());
        if (!cut(player, tour, shots.getFirst())) return false;
        active.put(player.getUniqueId(), tour);
        int[] next = {1};
        tour.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || player.isSneaking() || !allowed.getAsBoolean()
                    || !atShot(player.getLocation(), tour.shot.camera())) {
                stop(player, player.isOnline());
                return;
            }
            tour.elapsed += FRAME_TICKS;
            if (tour.elapsed >= SHOT_TICKS) {
                if (next[0] >= shots.size() || !cut(player, tour, shots.get(next[0]++))) stop(player, true);
            } else if (tour.shot.view() == View.RAMPART) {
                rampartLights(player, tour.shot.focus(), tour.elapsed);
            }
        }, FRAME_TICKS, FRAME_TICKS);
        return true;
    }

    private boolean cut(Player player, Tour tour, Shot shot) {
        if (!player.teleport(shot.camera()) || !atShot(player.getLocation(), shot.camera())) return false;
        tour.shot = shot;
        tour.elapsed = 0;
        String message = "panorama." + shot.view().name().toLowerCase(java.util.Locale.ROOT);
        messages.cinematic(player, message + ".title", message + ".subtitle", Map.of(), SHOT_TICKS / 20);
        if (shot.view() == View.RAMPART) {
            if (soundtrack.supported(player)) soundtrack.play(player, RAMPART_SOUND, SoundCategory.PLAYERS, 0.74f);
            else vanillaSound.play(player, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.64f, 0.75f);
            rampartLights(player, shot.focus(), 0);
        }
        return true;
    }

    static boolean atShot(Location current, Location camera) {
        return current.getWorld() == camera.getWorld() && current.toVector().distanceSquared(camera.toVector()) < 0.75 * 0.75;
    }

    private void rampartLights(Player player, Location focus, int elapsed) {
        int intensity = Math.clamp(effects.getAsInt(), 0, 2);
        if (intensity == 0) return;
        double progress = elapsed / (double) SHOT_TICKS;
        var glow = new Particle.DustOptions(Color.fromRGB(0xFFD185), 1.35f);
        for (int side : new int[]{-1, 1}) {
            for (int point = 0; point < 4 * intensity; point++) {
                double travel = Math.max(0, progress - point * 0.09);
                double x = 11 * (1 - travel), y = 9.4 + 3.5 * Math.sin(travel * Math.PI);
                player.spawnParticle(Particle.DUST, focus.getX() + side * x,
                        focus.getY() + y, focus.getZ() - 5 * travel, 1, 0, 0, 0, 0, glow);
            }
        }
    }

    public void stop(Player player, boolean returnToOrigin) {
        var tour = active.remove(player.getUniqueId());
        if (tour == null) return;
        tour.task.cancel();
        soundtrack.stopEffect(player, RAMPART_SOUND);
        messages.finishTitles(player);
        messages.clearTitles(player);
        if (returnToOrigin && player.getGameMode() == org.bukkit.GameMode.SPECTATOR && atShot(player.getLocation(), tour.shot.camera())) {
            player.teleport(tour.origin);
        }
    }

    public void stopAll(boolean returnToOrigin) {
        for (UUID id : List.copyOf(active.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) active.remove(id).task.cancel();
            else stop(player, returnToOrigin);
        }
    }
}
