package fr.marcy.nocturne.world;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.bukkit.Location;

/** Bounded, deterministic search; never returns an unchecked destination. */
final class LobbyPlacement {
    private LobbyPlacement() {}

    static List<Location> find(Location origin, int count, Predicate<Location> safe) {
        var result = new ArrayList<Location>();
        if (origin == null || count <= 0) return result;
        for (int radius = 0; radius <= 12 && result.size() < count; radius++) {
            for (int x = -radius; x <= radius && result.size() < count; x++) {
                for (int z = -radius; z <= radius && result.size() < count; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != radius) continue;
                    var candidate = origin.clone().add(x, 0, z);
                    if (result.stream().anyMatch(p -> horizontalDistanceSquared(p, candidate) < 4)) continue;
                    for (int y : new int[] {0, 1, -1, 2, -2, 3, -3}) {
                        var point = candidate.clone().add(0, y, 0);
                        if (safe.test(point)) { result.add(point); break; }
                    }
                }
            }
        }
        return List.copyOf(result);
    }

    static double horizontalDistanceSquared(Location a, Location b) {
        double x = a.getX() - b.getX(), z = a.getZ() - b.getZ();
        return x * x + z * z;
    }
}
