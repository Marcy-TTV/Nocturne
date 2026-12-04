package fr.marcy.nocturne.world;

import java.nio.file.Path;
import java.util.HashSet;
import org.bukkit.Material;
import org.bukkit.GameMode;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArenaProtectionTest {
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
