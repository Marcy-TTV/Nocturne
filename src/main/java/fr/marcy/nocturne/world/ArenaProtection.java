package fr.marcy.nocturne.world;

import java.util.ArrayList;
import java.util.List;

/** Geometry of the generated village. The outer ring includes diagonal neighbours. */
final class ArenaProtection {
    static final int RADIUS = 22;
    static final int FLOOR = 64;
    static final int TOP = FLOOR + 10;
    record Cell(int x, int y, int z) {}

    static boolean inside(int x, int z) { return x * x + z * z <= RADIUS * RADIUS; }

    static List<Cell> cells() {
        List<Cell> cells = new ArrayList<>();
        for (int x = -RADIUS - 1; x <= RADIUS + 1; x++) {
            for (int z = -RADIUS - 1; z <= RADIUS + 1; z++) {
                if (inside(x, z)) cells.add(new Cell(x, FLOOR, z));
                else if (touchesVillage(x, z)) {
                    for (int y = FLOOR; y <= TOP; y++) cells.add(new Cell(x, y, z));
                }
            }
        }
        return List.copyOf(cells);
    }

    private static boolean touchesVillage(int x, int z) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                if (inside(x + dx, z + dz)) return true;
        return false;
    }
}
