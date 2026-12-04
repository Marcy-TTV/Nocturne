package fr.marcy.nocturne.presentation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** A voluntary three-shot tour. A spectator can leave at any cut by moving or crouching. */
public final class VillagePanorama {
    public record Shot(Location view, String title, String subtitle) {}
    private static final long SHOT_TICKS = 28;
    private final JavaPlugin plugin;
    private final MessageService messages;
    private final Map<UUID, Tour> active = new HashMap<>();

    private static final class Tour {
        final Location origin;
        Location last;
        BukkitTask task;

        Tour(Location origin) { this.origin = origin; }
    }

    public VillagePanorama(JavaPlugin plugin, MessageService messages) {
        this.plugin = plugin;
        this.messages = messages;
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
                    || !stillAtLastShot(player, tour) || next[0] >= shots.size()) {
                stop(player, player.isOnline());
                return;
            }
            if (!cut(player, tour, shots.get(next[0]++))) stop(player, true);
        }, SHOT_TICKS, SHOT_TICKS);
        return true;
    }

    private boolean cut(Player player, Tour tour, Shot shot) {
        if (!player.teleport(shot.view())) return false;
        tour.last = shot.view();
        messages.cinematic(player, shot.title(), shot.subtitle(), Map.of(), 1);
        return true;
    }

    private static boolean stillAtLastShot(Player player, Tour tour) {
        Location current = player.getLocation();
        return current.getWorld() == tour.last.getWorld() && current.distanceSquared(tour.last) < 4;
    }

    public void stop(Player player, boolean returnToOrigin) {
        var tour = active.remove(player.getUniqueId());
        if (tour == null) return;
        tour.task.cancel();
        messages.finishTitles(player);
        messages.clearTitles(player);
        if (returnToOrigin && player.getGameMode() == org.bukkit.GameMode.SPECTATOR && stillAtLastShot(player, tour)) {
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
