package fr.marcy.nocturne.world;

import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.Material;

/** A deterministic district plan. Every listed block belongs to the dedicated village world. */
final class VillageLayout {
    static final int RADIUS = 58;
    static final int FORTIFIED_RADIUS = 66;
    static final int RAMPART_ELEVATION = 9;
    private static final int FLOOR = ArenaProtection.FLOOR;
    private final Map<ArenaProtection.Cell, Material> blocks = new LinkedHashMap<>();

    private VillageLayout() {}

    static Map<ArenaProtection.Cell, Material> blocks() {
        return blocks(false);
    }

    static Map<ArenaProtection.Cell, Material> fortifiedBlocks() {
        return blocks(true);
    }

    private static Map<ArenaProtection.Cell, Material> blocks(boolean fortified) {
        var village = new VillageLayout();
        village.terrain(fortified ? FORTIFIED_RADIUS : RADIUS);
        village.blocks.putAll(ObservatoryLayout.blocks());
        village.cathedral();
        village.manor();
        village.cemetery();
        village.hamlet();
        village.pines();
        if (fortified) village.fortifications();
        return village.blocks;
    }

    private void terrain(int radius) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                int distance = x * x + z * z;
                if (distance > radius * radius) continue;
                int depth = distance < 40 * 40 ? 3 : distance < 51 * 51 ? 5 : 2;
                for (int dy = -depth; dy < 0; dy++) {
                    put(x, dy, z, Math.floorMod(x * 7 + z * 11 + dy, 9) < 2 ? Material.TUFF : Material.COBBLED_DEEPSLATE);
                }
                int pathWidth = Math.abs(x) < 23 || Math.abs(z) < 23 ? 3 : 2;
                boolean route = Math.abs(x) <= pathWidth || Math.abs(z) <= pathWidth;
                boolean bridge = route && z >= 24 && z <= 29;
                Material floor = bridge ? Material.DARK_OAK_PLANKS
                        : route ? Material.STONE_BRICKS
                        : distance > 43 * 43 ? Material.PODZOL : Material.MOSS_BLOCK;
                put(x, 0, z, floor);
                if (distance > 49 * 49 && Math.abs(x) > 4 && Math.abs(z) > 4) {
                    double angle = Math.atan2(z, x);
                    int ridge = (int) Math.clamp((Math.sqrt(distance) - 48)
                            * (1.22 + 0.55 * Math.sin(5 * angle) + 0.25 * Math.cos(11 * angle)), 0, 22);
                    for (int y = 1; y <= ridge; y++) {
                        put(x, y, z, y == ridge && ridge >= 13 ? Material.CALCITE
                                : y % 4 == 0 ? Material.TUFF : Material.POLISHED_BASALT);
                    }
                }
            }
        }
        for (int z = 24; z <= 29; z++) {
            for (int side : new int[]{-4, 4}) {
                put(side, 1, z, Material.DARK_OAK_FENCE);
                put(side, -1, z, Material.STRIPPED_DARK_OAK_LOG);
            }
            for (int x = -12; x <= 12; x++) {
                if (Math.abs(x) > 4) put(x, 0, z, Material.BLUE_TERRACOTTA);
            }
        }
        for (int p = 24; p <= 45; p += 6) {
            lantern(4, p); lantern(-4, -p); lantern(p, 4); lantern(-p, -4);
        }
    }

    private void fortifications() {
        // The central stair rises above a ground-level passage that splits towards either tower.
        for (int z = 32; z <= 50; z++) {
            int elevation = Math.min(RAMPART_ELEVATION, (z - 31) / 2);
            for (int x = -2; x <= 2; x++) put(x, elevation, z,
                    x == 0 ? Material.POLISHED_TUFF : Material.DEEPSLATE_BRICKS);
            if (z < 38) continue;
            for (int x : new int[]{-3, 3}) {
                for (int y = 1; y <= elevation; y++) put(x, y, z, Material.COBBLED_DEEPSLATE);
                put(x, elevation + 1, z, z % 4 == 0 ? Material.OCHRE_FROGLIGHT : Material.CHISELED_TUFF);
            }
        }
        for (int x = -14; x <= 14; x++) for (int z = 51; z <= 61; z++) {
            // Keep the deck level and the entrance to the undercroft clear even where it cuts the ridge.
            for (int y = 1; y <= 23; y++) blocks.remove(new ArenaProtection.Cell(x, FLOOR + y, z));
            put(x, RAMPART_ELEVATION, z, (x + z) % 5 == 0 ? Material.CHISELED_TUFF : Material.POLISHED_DEEPSLATE);
            if (Math.abs(x) == 14 || z == 51 && Math.abs(x) > 2 || z == 61) {
                put(x, 10, z, Material.DEEPSLATE_BRICKS);
                if ((x + z) % 2 == 0) put(x, 11, z, Material.CHISELED_TUFF);
            }
            if (Math.abs(x) > 6 || z == 61 || z == 51 && Math.abs(x) > 2) {
                for (int y = 1; y < RAMPART_ELEVATION; y++) {
                    boolean port = z >= 55 && z <= 57 && y <= 3;
                    if (!port) put(x, y, z, y == 6 ? Material.TUFF_BRICKS : Material.DEEPSLATE_BRICKS);
                }
            }
            if (z >= 55 && z <= 57 || Math.abs(x) <= 2) put(x, 0, z, Material.CHISELED_TUFF);
        }
        // The two posterns meet beneath the terrace. Ribbed arches and pale lights mark the interior.
        for (int z : new int[]{52, 55, 59}) {
            for (int x = -6; x <= 6; x++) put(x, Math.abs(x) >= 4 ? 5 : 6, z, Material.TUFF_BRICKS);
            put(0, 5, z, Material.PEARLESCENT_FROGLIGHT);
        }
        for (int side : new int[]{-1, 1}) {
            for (int x = 15; x <= 18; x++) for (int z = 44; z <= 57; z++) {
                if (x == 15 && z < 55) continue;
                put(side * x, 0, z, Material.CHISELED_TUFF);
                for (int y = 1; y <= 3; y++) blocks.remove(new ArenaProtection.Cell(side * x, FLOOR + y, z));
            }
            fortifiedTower(side * 11, 56, side);
        }
    }

    private void fortifiedTower(int centerX, int centerZ, int side) {
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            if (Math.abs(dx) == 3 && Math.abs(dz) == 3) continue;
            int x = centerX + dx, z = centerZ + dz;
            if (Math.abs(dx) == 3 || Math.abs(dz) == 3) {
                for (int y = 10; y <= 20; y++) {
                    if (dx == -3 * side && Math.abs(dz) <= 1 && y <= 12) continue;
                    boolean window = (dx == 0 || dz == 0) && y >= 14 && y <= 17;
                    put(x, y, z, window ? Material.ORANGE_STAINED_GLASS
                            : y == 13 || y == 20 ? Material.CHISELED_TUFF : Material.DEEPSLATE_BRICKS);
                }
            }
            put(x, 21, z, Material.WAXED_OXIDIZED_COPPER);
            int distance = Math.max(Math.abs(dx), Math.abs(dz));
            put(x, 24 - distance, z, Material.WAXED_OXIDIZED_COPPER);
            if (distance == 0) put(x, 25, z, Material.OCHRE_FROGLIGHT);
        }
        put(centerX, 18, centerZ, Material.OCHRE_FROGLIGHT);
    }

    private void cathedral() {
        // A west-facing nave, side aisles, striped clerestory and two western spires.
        for (int x = 28; x <= 49; x++) {
            for (int z = -10; z <= 10; z++) {
                put(x, 0, z, Math.abs(z) <= 1 ? Material.CHISELED_TUFF : Material.POLISHED_DEEPSLATE);
                if (x == 28 || x == 49 || Math.abs(z) == 10) {
                    for (int y = 1; y <= 11; y++) {
                        boolean portal = x == 28 && Math.abs(z) <= 2 && y <= 5;
                        if (portal) continue;
                        boolean glass = Math.abs(z) == 10 && y >= 4 && y <= 8 && Math.floorMod(x, 5) <= 1
                                || x == 49 && Math.abs(z) < 4 && y >= 5 && y <= 9;
                        put(x, y, z, glass ? ((y + z) % 2 == 0 ? Material.PURPLE_STAINED_GLASS
                                : Material.BLUE_STAINED_GLASS) : y == 3 || y == 10
                                ? Material.CHISELED_TUFF : Material.DEEPSLATE_BRICKS);
                    }
                }
                int roof = 12 + (10 - Math.abs(z)) / 2;
                put(x, roof, z, Math.abs(z) == 10 ? Material.POLISHED_BLACKSTONE_BRICKS : Material.DEEPSLATE_TILES);
                if (x == 28 || x == 49) {
                    for (int y = 12; y < roof; y++) put(x, y, z, Material.DEEPSLATE_BRICKS);
                }
            }
        }
        for (int side : new int[]{-1, 1}) {
            int centerZ = side * 8;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    for (int y = 1; y <= 20; y++) {
                        if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                            Material wall = y > 14 && y < 18 && (dx == 0 || dz == 0)
                                    ? Material.AMETHYST_BLOCK : Material.POLISHED_BLACKSTONE_BRICKS;
                            put(29 + dx, y, centerZ + dz, wall);
                        }
                    }
                    int height = 21 + (2 - Math.max(Math.abs(dx), Math.abs(dz))) * 2;
                    for (int y = 21; y <= height; y++) put(29 + dx, y, centerZ + dz, Material.WAXED_OXIDIZED_COPPER);
                }
            }
            put(29, 26, centerZ, Material.OCHRE_FROGLIGHT);
            for (int x = 34; x <= 46; x += 4) {
                for (int y = 1; y <= 10; y++) put(x, y, side * 6, Material.POLISHED_BASALT);
                put(x, 8, side * 5, Material.OCHRE_FROGLIGHT);
            }
            for (int x = 33; x <= 43; x += 3) for (int z = 2; z <= 5; z++) {
                put(x, 1, side * z, Material.DARK_OAK_SLAB);
            }
        }
        put(46, 1, 0, Material.LODESTONE);
        for (int z = -2; z <= 2; z++) put(48, 2, z, Material.OCHRE_FROGLIGHT);
    }

    private void manor() {
        for (int x = -10; x <= 10; x++) {
            for (int z = -46; z <= -30; z++) {
                put(x, 0, z, Material.DARK_OAK_PLANKS);
                boolean edge = Math.abs(x) == 10 || z == -46 || z == -30;
                for (int y = 1; y <= 9; y++) {
                    if (edge) {
                        if (z == -30 && Math.abs(x) <= 1 && y <= 4) continue;
                        boolean sideWindow = Math.abs(x) == 10 && Math.floorMod(z, 5) <= 1 && y >= 3 && y <= 6;
                        put(x, y, z, sideWindow ? Material.RED_STAINED_GLASS
                                : Math.floorMod(x + z, 5) == 0 ? Material.DARK_OAK_LOG : Material.DEEPSLATE_BRICKS);
                    }
                }
                put(x, 10 + (10 - Math.abs(x)) / 2, z, Material.DEEPSLATE_TILES);
            }
        }
        // Furniture leaves the corridor through the manor unobstructed.
        for (int x = -7; x <= 7; x++) {
            put(x, 1, -39, Material.DARK_OAK_SLAB);
            if (Math.abs(x) > 5) put(x, 2, -39, Material.BOOKSHELF);
        }
        for (int x : new int[]{-4, 4}) {
            for (int z : new int[]{-33, -43}) put(x, 5, z, Material.OCHRE_FROGLIGHT);
            for (int y = 10; y <= 17; y++) put(x * 2, y, -45, Material.CHISELED_DEEPSLATE);
        }
    }

    private void cemetery() {
        for (int x = -43; x <= -26; x++) {
            for (int z = 3; z <= 18; z++) {
                if ((x == -43 || x == -26 || z == 18) && z != 10 && z != 11) {
                    put(x, 1, z, Material.POLISHED_BLACKSTONE_BRICK_WALL);
                }
            }
        }
        for (int x = -41; x <= -30; x += 4) {
            for (int z = 5; z <= 15; z += 4) {
                put(x, 0, z, Material.COARSE_DIRT);
                put(x, 0, z + 1, Material.COARSE_DIRT);
                put(x, 1, z, Material.CHISELED_TUFF);
                put(x, 2, z, Material.POLISHED_BLACKSTONE_BRICK_WALL);
            }
        }
        // The vault sits under a moss-covered mound. A second passage exits behind the boundary wall.
        for (int x = -46; x <= -35; x++) {
            for (int z = -8; z <= 2; z++) {
                for (int y = 1; y <= 4; y++) {
                    if (x == -35 && Math.abs(z) <= 1 && y < 4) continue;
                    if (z == 2 && x >= -45 && x <= -43 && y < 4) continue;
                    if (x == -46 || x == -35 || z == -8 || z == 2) put(x, y, z, Material.DEEPSLATE_BRICKS);
                }
                put(x, 5, z, Material.TUFF);
                put(x, 6, z, Material.MOSS_BLOCK);
            }
        }
        for (int z = 3; z <= 17; z++) {
            if (z != 17) {
                for (int y = 1; y <= 3; y++) {
                    put(-46, y, z, Material.TUFF);
                    put(-42, y, z, Material.TUFF);
                }
            }
            for (int x = -46; x <= -42; x++) put(x, 4, z, Material.MOSS_BLOCK);
            if (z % 5 == 0) put(-45, 3, z, Material.VERDANT_FROGLIGHT);
        }
        put(-43, 4, -5, Material.VERDANT_FROGLIGHT);
        put(-44, 1, -5, Material.CHISELED_DEEPSLATE);
    }

    private void hamlet() {
        house(-11, 34, Material.WAXED_EXPOSED_COPPER);
        house(12, 34, Material.DEEPSLATE_TILES);
        house(-10, 46, Material.WAXED_OXIDIZED_COPPER);
        house(11, 46, Material.DEEPSLATE_TILES);
        house(15, -24, Material.WAXED_EXPOSED_COPPER);
    }

    private void house(int cx, int cz, Material roof) {
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                put(cx + x, 0, cz + z, Material.SPRUCE_PLANKS);
                for (int y = 1; y <= 5; y++) {
                    boolean doorway = z == -4 && Math.abs(x) <= 1 && y <= 2;
                    if (doorway || Math.abs(x) != 4 && Math.abs(z) != 4) continue;
                    boolean glass = Math.abs(x) == 4 && Math.abs(z) <= 1 && (y == 3 || y == 4);
                    put(cx + x, y, cz + z, glass ? Material.ORANGE_STAINED_GLASS
                            : Math.abs(x) == 4 && Math.abs(z) == 4 || y == 5 ? Material.DARK_OAK_LOG
                            : y <= 2 ? Material.COBBLED_DEEPSLATE : Material.TUFF_BRICKS);
                }
                put(cx + x, 6 + 4 - Math.abs(x), cz + z, roof);
                if (Math.abs(z) == 4) for (int y = 6; y < 10 - Math.abs(x); y++) {
                    put(cx + x, y, cz + z, Material.DARK_OAK_PLANKS);
                }
            }
        }
        put(cx + 2, 4, cz + 3, Material.OCHRE_FROGLIGHT);
        put(cx - 2, 1, cz + 2, Material.CRAFTING_TABLE);
        put(cx - 1, 1, cz + 2, Material.SPRUCE_SLAB);
    }

    private void pines() {
        for (int x = -43; x < 40; x += 6) {
            for (int z = -43; z < 44; z += 6) {
                if (x * x + z * z <= 29 * 29 || x * x + z * z >= 46 * 46) continue;
                if (!(x < -16 && (z < -12 || z > 23) || x > 14 && z < -26 || x > 21 && z > 19)) continue;
                int height = 6 + Math.floorMod(x + z, 4);
                for (int y = 1; y <= height; y++) put(x, y, z, Material.SPRUCE_LOG);
                for (int y = height - 4; y <= height + 1; y++) {
                    int reach = y >= height ? 1 : y % 2 == 0 ? 3 : 2;
                    for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
                        if (Math.abs(dx) + Math.abs(dz) <= reach && (dx != 0 || dz != 0 || y > height)) {
                            put(x + dx, y, z + dz, Material.SPRUCE_LEAVES);
                        }
                    }
                }
            }
        }
    }

    private void lantern(int x, int z) {
        put(x, 1, z, Material.POLISHED_BASALT);
        put(x, 2, z, Material.POLISHED_BASALT);
        put(x, 3, z, Material.OCHRE_FROGLIGHT);
        put(x, 4, z, Material.WAXED_OXIDIZED_COPPER);
    }

    private void put(int x, int elevation, int z, Material material) {
        blocks.put(new ArenaProtection.Cell(x, FLOOR + elevation, z), material);
    }
}
