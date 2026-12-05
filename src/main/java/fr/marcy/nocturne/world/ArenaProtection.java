package fr.marcy.nocturne.world;

import java.util.ArrayList;
import java.util.List;

/** Geometry of the generated village. The outer ring includes diagonal neighbours. */
final class ArenaProtection {
    static final int RADIUS = 22;
    static final int FLOOR = 64;
    static final int TOP = FLOOR + 10;
    record Cell(int x, int y, int z) {}

    static boolean inside(int x, int z) { return inside(x, z, RADIUS); }

    static boolean inside(int x, int z, int radius) { return x * x + z * z <= radius * radius; }

    static List<Cell> cells() {
        return cells(RADIUS, TOP);
    }

    static List<Cell> cells(int radius, int top) {
        List<Cell> cells = new ArrayList<>();
        for (int x = -radius - 1; x <= radius + 1; x++) {
            for (int z = -radius - 1; z <= radius + 1; z++) {
                if (inside(x, z, radius)) cells.add(new Cell(x, FLOOR, z));
                else if (touchesVillage(x, z, radius)) {
                    for (int y = FLOOR; y <= top; y++) cells.add(new Cell(x, y, z));
                }
            }
        }
        return List.copyOf(cells);
    }

    private static boolean touchesVillage(int x, int z, int radius) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                if (inside(x + dx, z + dz, radius)) return true;
        return false;
    }
}
