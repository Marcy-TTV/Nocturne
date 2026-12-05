package fr.marcy.nocturne.world;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.ArrayDeque;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.GameMode;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArenaProtectionTest {
    @Test void openDebateIncludesTheVillageAndStopsAtItsHorizontalAndVerticalLimits() {
        int floor = ArenaProtection.FLOOR, radius = VillageLayout.RADIUS;
        assertTrue(ArenaManager.inDebateArea(0, floor - 1, 0, radius));
        assertTrue(ArenaManager.inDebateArea(-radius, floor + 30, 0, radius));
        assertFalse(ArenaManager.inDebateArea(1, floor + 1, radius, radius));
        assertFalse(ArenaManager.inDebateArea(0, floor - 1.01, 0, radius));
        assertFalse(ArenaManager.inDebateArea(0, floor + 30.01, 0, radius));
        assertFalse(ArenaManager.inDebateArea(Integer.MAX_VALUE, floor, Integer.MIN_VALUE, radius));
        assertTrue(ArenaManager.inDebateArea(0, floor + 10, 60, VillageLayout.FORTIFIED_RADIUS));
    }

    @Test void theVillageConnectsItsInteriorsWithoutChangingTheSeatRing() {
        var blocks = VillageLayout.blocks();
        var visited = new HashSet<ObservatoryLayout.Seat>();
        var queue = new ArrayDeque<ObservatoryLayout.Seat>();
        queue.add(new ObservatoryLayout.Seat(0, 0));
        for (var point = queue.poll(); point != null; point = queue.poll()) {
            if (!visited.add(point)) continue;
            for (var direction : List.of(new ObservatoryLayout.Seat(1, 0), new ObservatoryLayout.Seat(-1, 0),
                    new ObservatoryLayout.Seat(0, 1), new ObservatoryLayout.Seat(0, -1))) {
                var next = new ObservatoryLayout.Seat(point.x() + direction.x(), point.z() + direction.z());
                int x = next.x(), z = next.z(), y = ArenaProtection.FLOOR;
                if (!visited.contains(next) && blocks.containsKey(new ArenaProtection.Cell(x, y, z))
                        && !blocks.containsKey(new ArenaProtection.Cell(x, y + 1, z))
                        && !blocks.containsKey(new ArenaProtection.Cell(x, y + 2, z))) {
                    queue.add(next);
                }
            }
        }
        for (var target : List.of(new ObservatoryLayout.Seat(40, 0), new ObservatoryLayout.Seat(0, -35),
                new ObservatoryLayout.Seat(-41, 0), new ObservatoryLayout.Seat(-44, 12),
                new ObservatoryLayout.Seat(-11, 34), new ObservatoryLayout.Seat(12, 34))) {
            assertTrue(visited.contains(target), () -> "Accès obstrué : " + target);
        }
        for (int i = 0; i < ObservatoryLayout.SEATS; i++) assertTrue(visited.contains(ObservatoryLayout.seat(i)));
        for (var landmark : ArenaManager.Landmark.values()) {
            if (landmark.elevation != 0) continue;
            assertTrue(visited.contains(new ObservatoryLayout.Seat(landmark.x, landmark.z)), landmark.title);
        }
        assertTrue(blocks.keySet().stream().allMatch(cell -> ArenaProtection.inside(cell.x(), cell.z(), VillageLayout.RADIUS)));
        assertTrue(blocks.values().stream().noneMatch(ArenaManager::isHazard));
    }

    @Test void theFortifiedValKeepsTheSeatRingAndConnectsTheRampartAndBothPosterns() {
        var blocks = VillageLayout.fortifiedBlocks();
        var origin = VillageLayout.blocks();
        int floor = ArenaProtection.FLOOR;
        for (int i = 0; i < ObservatoryLayout.SEATS; i++) {
            var seat = ObservatoryLayout.seat(i);
            for (int y = floor; y <= floor + 2; y++) {
                var cell = new ArenaProtection.Cell(seat.x(), y, seat.z());
                assertEquals(origin.get(cell), blocks.get(cell));
            }
        }
        for (int z = 30; z <= 58; z++) {
            int rise = Math.clamp((z - 31) / 2, 0, VillageLayout.RAMPART_ELEVATION);
            assertPathCell(blocks, 0, floor + rise, z);
        }
        for (int side : new int[]{-1, 1}) {
            for (int z = 43; z <= 56; z++) assertPathCell(blocks, side * 17, floor, z);
            for (int x = 0; x <= 17; x++) assertPathCell(blocks, side * x, floor, 56);
            for (int x = 0; x <= 11; x++) assertPathCell(blocks, side * x, floor + VillageLayout.RAMPART_ELEVATION, 56);
        }
        assertTrue(blocks.keySet().stream().allMatch(cell -> ArenaProtection.inside(cell.x(), cell.z(), VillageLayout.FORTIFIED_RADIUS)));
        assertTrue(blocks.values().stream().noneMatch(ArenaManager::isHazard));
    }

    private static void assertPathCell(java.util.Map<ArenaProtection.Cell, Material> blocks, int x, int floor, int z) {
        var support = new ArenaProtection.Cell(x, floor, z);
        assertTrue(blocks.containsKey(support), support::toString);
        assertFalse(blocks.containsKey(new ArenaProtection.Cell(x, floor + 1, z)), support::toString);
        assertFalse(blocks.containsKey(new ArenaProtection.Cell(x, floor + 2, z)), support::toString);
    }
    @Test void observatorySeatsAndSquareStayClearUnderTheMonuments() {
        var blocks = ObservatoryLayout.blocks();
        int floor = ObservatoryLayout.FLOOR;
        var seats = new HashSet<ObservatoryLayout.Seat>();
        for (int index = 0; index < ObservatoryLayout.SEATS; index++) {
            var seat = ObservatoryLayout.seat(index);
            assertTrue(seats.add(seat));
            assertEquals(Material.CHISELED_TUFF, blocks.get(new ArenaProtection.Cell(seat.x(), floor, seat.z())));
        }
        assertEquals(24, seats.size());
        for (int x = -16; x <= 16; x++) {
            for (int z = -16; z <= 16; z++) {
                if (x * x + z * z > 16 * 16) continue;
                assertTrue(blocks.containsKey(new ArenaProtection.Cell(x, floor, z)));
                assertFalse(blocks.containsKey(new ArenaProtection.Cell(x, floor + 1, z)));
                assertFalse(blocks.containsKey(new ArenaProtection.Cell(x, floor + 2, z)));
            }
        }
        assertTrue(blocks.keySet().stream().allMatch(cell -> ArenaProtection.inside(cell.x(), cell.z())));
        assertTrue(blocks.values().stream().noneMatch(ArenaManager::isHazard));
        assertEquals(blocks, ObservatoryLayout.blocks());
    }

    @Test void includesEveryEdgeAndDiagonalWithoutObstructingSeats() {
        var cells = new HashSet<>(ArenaProtection.cells());
        assertEquals(cells.size(), ArenaProtection.cells().size());
        for (int x = -22; x <= 22; x++) for (int z = -22; z <= 22; z++) {
            if (!ArenaProtection.inside(x, z)) continue;
            assertTrue(cells.contains(new ArenaProtection.Cell(x, 64, z)));
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (!ArenaProtection.inside(x + dx, z + dz)) for (int y = 64; y <= 74; y++) {
                    assertTrue(cells.contains(new ArenaProtection.Cell(x + dx, y, z + dz)));
                }
            }
        }
        for (int seat = 0; seat < 24; seat++) {
            double angle = 2 * Math.PI * seat / 24;
            int x = (int) Math.round(15 * Math.cos(angle)), z = (int) Math.round(15 * Math.sin(angle));
            assertFalse(cells.contains(new ArenaProtection.Cell(x, 65, z)));
            assertFalse(cells.contains(new ArenaProtection.Cell(x, 66, z)));
        }
    }

    @Test void repairPreservesStructuresAndExistingBarriers() {
        assertTrue(ArenaManager.canPlaceBarrier(Material.AIR));
        assertTrue(ArenaManager.canPlaceBarrier(Material.VOID_AIR));
        for (var type : new Material[]{Material.BARRIER, Material.WATER, Material.SPRUCE_LEAVES,
                Material.CHEST, Material.COBBLESTONE_WALL, Material.LODESTONE}) {
            assertFalse(ArenaManager.canPlaceBarrier(type));
        }
        assertEquals(Path.of("custom-world", "dimensions", "minecraft", "nocturne_arena"),
                ArenaManager.dimensionPath(Path.of("custom-world")));
        assertTrue(ArenaManager.isHazard(Material.MAGMA_BLOCK));
        assertTrue(ArenaManager.isHazard(Material.LAVA));
        assertFalse(ArenaManager.isHazard(Material.CHEST));
    }

    @Test void rescueStartsOnlyBelowTheVillageAndDoesNotRestrictCreativeOrSpectators() {
        assertFalse(ArenaManager.needsFallRecovery(60, GameMode.ADVENTURE));
        assertTrue(ArenaManager.needsFallRecovery(59.9, GameMode.ADVENTURE));
        assertTrue(ArenaManager.needsFallRecovery(59.9, GameMode.SURVIVAL));
        assertFalse(ArenaManager.needsFallRecovery(59, GameMode.CREATIVE));
        assertFalse(ArenaManager.needsFallRecovery(59, GameMode.SPECTATOR));
    }
}
