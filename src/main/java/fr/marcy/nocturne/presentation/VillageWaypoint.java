package fr.marcy.nocturne.presentation;

import fr.marcy.nocturne.world.ArenaManager.Landmark;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** Private HUD marker for a public landmark in the Val. */
public record VillageWaypoint(Landmark landmark, Location target) {
    private static final List<String> ARROWS = List.of("↑", "↗", "→", "↘", "↓", "↙", "←", "↖");
    private static final int ARRIVAL_RADIUS = 3;

    public boolean show(Player player, MessageService messages) {
        Location origin = player.getLocation();
        int blocks = blocksTo(origin, target);
        double height = target.getY() - origin.getY();
        boolean arrived = blocks <= ARRIVAL_RADIUS && Math.abs(height) <= ARRIVAL_RADIUS;
        String key = "panorama.waypoint";
        if (arrived) key = "panorama.waypoint-arrived";
        else if (blocks <= ARRIVAL_RADIUS) key = height > 0 ? "panorama.waypoint-above" : "panorama.waypoint-below";
        var status = messages.text(key,
                Map.of("place", landmark.title, "blocks", blocks, "arrow", arrowTo(origin, target)));
        player.sendActionBar(TextLayout.singleLine(status, TextLayout.STATUS));
        return arrived;
    }

    static int blocksTo(Location origin, Location target) {
        return (int) Math.ceil(Math.hypot(target.getX() - origin.getX(), target.getZ() - origin.getZ()));
    }

    static String arrowTo(Location origin, Location target) {
        double bearing = Math.toDegrees(Math.atan2(origin.getX() - target.getX(), target.getZ() - origin.getZ()));
        long octant = Math.round((bearing - origin.getYaw()) / 45.0);
        return ARROWS.get(Math.floorMod(octant, ARROWS.size()));
    }
}
