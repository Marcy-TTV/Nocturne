package fr.marcy.nocturne.world;

import fr.marcy.nocturne.presentation.VillagePanorama.Shot;
import fr.marcy.nocturne.presentation.VillagePanorama.View;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

/** Coordinates of the approved, locally imported Epic Medieval Village. */
final class EpicVillageLayout {
    static final String WORLD_NAME = "nocturne_epic_village";
    static final int SEATS = 24;
    private static final int COUNCIL_X = 132;
    private static final int COUNCIL_Z = -1283;

    private EpicVillageLayout() {}

    static List<Location> seats(World world) {
        var seats = new ArrayList<Location>(SEATS);
        for (int index = 0; index < SEATS; index++) {
            double angle = (index + 0.5) * (2 * Math.PI / SEATS);
            int dx = (int) Math.round(8 * Math.sin(angle));
            int dz = (int) Math.round(8 * Math.cos(angle));
            var seat = point(world, COUNCIL_X + dx, 128, COUNCIL_Z + dz,
                    (float) Math.toDegrees(Math.atan2(dx, -dz)));
            if (seat.getBlock().getRelative(0, -1, 0).getType() != Material.SPRUCE_STAIRS || !safeFeet(seat)) {
                throw new IllegalStateException("Siège du conseil absent ou obstrué : " + (index + 1)
                        + " (" + seat.getBlockX() + ", " + seat.getBlockZ() + ").");
            }
            seats.add(seat);
        }
        for (var entrance : List.of(council(world), welcome(world), stands(world))) {
            if (!safeFeet(entrance)) throw new IllegalStateException("Accès du village obstrué : " + entrance.toVector());
        }
        return List.copyOf(seats);
    }

    static boolean safeFeet(Location location) {
        var feet = location.getBlock();
        var head = feet.getRelative(0, 1, 0);
        var floor = feet.getRelative(0, -1, 0);
        return feet.isPassable() && !feet.isLiquid() && head.isPassable() && !head.isLiquid()
                && floor.getType().isSolid() && !ArenaManager.isHazard(floor.getType());
    }

    static boolean inDebateArea(Location location) {
        return location.getBlockX() >= 88 && location.getBlockX() <= 155
                && location.getBlockZ() >= -1361 && location.getBlockZ() <= -1265
                && location.getY() >= 124 && location.getY() <= 160;
    }

    static Location point(World world, int x, int y, int z, float yaw) {
        return new Location(world, x + 0.5, y, z + 0.5, yaw, 0);
    }

    static Location council(World world) { return point(world, COUNCIL_X, 127, COUNCIL_Z, 0); }
    static Location welcome(World world) { return point(world, 107, 129, -1297, -75); }
    static Location stands(World world) { return point(world, 132, 127, -1268, 180); }

    static List<Shot> panorama(World world) {
        return List.of(new Shot(new Location(world, 120.5, 164, -1260.5, 180, 29), welcome(world), View.MILL),
                new Shot(new Location(world, 142.5, 142, -1263.5, 155, 31), council(world), View.COUNCIL),
                new Shot(new Location(world, 137.5, 132, -1334.5, 205, 7), point(world, 138, 130, -1335, 205), View.MARKET),
                new Shot(stands(world), council(world), View.STANDS));
    }
}
