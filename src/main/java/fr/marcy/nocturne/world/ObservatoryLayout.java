package fr.marcy.nocturne.world;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.IntStream;
import org.bukkit.Material;

/** The observatory's floor, sight lines and monuments share one deterministic plan. */
final class ObservatoryLayout {
    static final int SEATS = 24;
    static final int FLOOR = ArenaProtection.FLOOR;
    private static final int SEAT_RADIUS = 15;

    record Seat(int x, int z) {}

    private ObservatoryLayout() {}

    static Seat seat(int index) {
        double angle = index * Math.TAU / SEATS;
        return new Seat((int) Math.round(SEAT_RADIUS * Math.cos(angle)),
                (int) Math.round(SEAT_RADIUS * Math.sin(angle)));
    }

    static Map<ArenaProtection.Cell, Material> blocks() {
        Map<ArenaProtection.Cell, Material> blocks = new LinkedHashMap<>();
        int boundary = ArenaProtection.RADIUS;
        for (int x = -boundary; x <= boundary; x++) {
            for (int z = -boundary; z <= boundary; z++) {
                if (!ArenaProtection.inside(x, z)) continue;
                int radiusSquared = x * x + z * z;
                int depth = 1 + (boundary * boundary - radiusSquared) / 85;
                for (int level = 1; level <= depth; level++) {
                    put(blocks, x, -level, z, Math.floorMod(x + z + level, 7) == 0
                            ? Material.POLISHED_BASALT : Material.COBBLED_DEEPSLATE);
                }
                put(blocks, x, 0, z, floor(x, z, radiusSquared));
                if (radiusSquared >= 21 * 21 && Math.abs(x) > 2 && Math.abs(z) > 2) {
                    put(blocks, x, 1, z, Material.POLISHED_BLACKSTONE_BRICK_WALL);
                }
            }
        }
        IntStream.range(0, SEATS).mapToObj(ObservatoryLayout::seat).forEach(seat -> {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    put(blocks, seat.x() + dx, 0, seat.z() + dz,
                            dx == 0 && dz == 0 ? Material.CHISELED_TUFF : Material.WAXED_EXPOSED_COPPER);
                }
            }
        });
        for (int side = 0; side < 4; side++) gate(blocks, side);
        crescent(blocks);
        return blocks;
    }

    private static Material floor(int x, int z, int radiusSquared) {
        if (radiusSquared == 0) return Material.LODESTONE;
        if (radiusSquared >= 32 && radiusSquared <= 44 || radiusSquared >= 112 && radiusSquared <= 132) {
            return (x + z) % 3 == 0 ? Material.VERDANT_FROGLIGHT : Material.WAXED_OXIDIZED_COPPER;
        }
        if (x == 0 || z == 0 || Math.abs(x) == Math.abs(z)) {
            return Math.floorMod(x - z, 4) == 0 ? Material.OCHRE_FROGLIGHT : Material.WAXED_COPPER_BLOCK;
        }
        return Math.floorMod(x * 11 + z * 7, 9) < 2 ? Material.POLISHED_BLACKSTONE_BRICKS : Material.DEEPSLATE_TILES;
    }

    private static void gate(Map<ArenaProtection.Cell, Material> blocks, int side) {
        for (int offset : new int[]{-4, 4}) {
            for (int y = 1; y <= 7; y++) {
                gateBlock(blocks, side, offset, y, 19, y == 5 ? Material.VERDANT_FROGLIGHT : Material.POLISHED_BASALT);
            }
            for (int trim : new int[]{-1, 1}) {
                gateBlock(blocks, side, offset + trim, 1, 19, Material.CHISELED_TUFF);
                gateBlock(blocks, side, offset + trim, 7, 19, Material.WAXED_OXIDIZED_COPPER);
            }
        }
        for (int x = -4; x <= 4; x++) {
            int arch = 8 + (4 - Math.abs(x)) / 2;
            gateBlock(blocks, side, x, arch, 19, Material.WAXED_OXIDIZED_COPPER);
            if (Math.abs(x) <= 2) gateBlock(blocks, side, x, arch - 1, 19,
                    x == 0 ? Material.OCHRE_FROGLIGHT : Material.WAXED_EXPOSED_COPPER);
        }
        gateBlock(blocks, side, 0, 7, 19, Material.OCHRE_FROGLIGHT);
        gateBlock(blocks, side, 0, 8, 19, Material.WAXED_EXPOSED_COPPER);
    }

    private static void gateBlock(Map<ArenaProtection.Cell, Material> blocks, int side, int x, int y, int z, Material material) {
        switch (side) {
            case 0 -> put(blocks, x, y, z, material);
            case 1 -> put(blocks, z, y, -x, material);
            case 2 -> put(blocks, -x, y, -z, material);
            case 3 -> put(blocks, -z, y, x, material);
        }
    }

    private static void crescent(Map<ArenaProtection.Cell, Material> blocks) {
        for (int x = -7; x <= 7; x++) {
            for (int y = -7; y <= 7; y++) {
                int radiusSquared = x * x + y * y;
                int cut = (x - 3) * (x - 3) + (y - 1) * (y - 1);
                if (radiusSquared > 49 || cut < 32) continue;
                Material metal = radiusSquared >= 40 ? Material.WAXED_EXPOSED_COPPER : Material.WAXED_OXIDIZED_COPPER;
                put(blocks, x, 16 + y, 0, metal);
                for (int z : new int[]{-1, 1}) {
                    put(blocks, x, 16 + y, z, Math.floorMod(x + y, 4) == 0 ? Material.OCHRE_FROGLIGHT : metal);
                }
            }
        }
        for (int z : new int[]{-6, 6}) {
            put(blocks, 0, 17, z, Material.OCHRE_FROGLIGHT);
            put(blocks, 0, 16, z, Material.WAXED_OXIDIZED_COPPER);
        }
    }

    private static void put(Map<ArenaProtection.Cell, Material> blocks, int x, int elevation, int z, Material material) {
        blocks.put(new ArenaProtection.Cell(x, FLOOR + elevation, z), material);
    }
}
