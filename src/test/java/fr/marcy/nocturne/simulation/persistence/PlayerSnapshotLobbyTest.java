package fr.marcy.nocturne.player;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlayerSnapshotLobbyTest {
    @Test void missingLobbyNeverTeleportsOrMutatesThePlayer() {
        var teleports = new AtomicInteger();
        Player player = player(false, teleports);
        var snapshot = PlayerSnapshot.capture(player);
        var original = snapshot.serialize();
        assertThrows(IllegalStateException.class, () -> snapshot.restoreForLobby(player, null));
        assertThrows(IllegalStateException.class, () -> snapshot.restoreForLobby(player, new Location(null, 0, 64, 0)));
        assertEquals(0, teleports.get());
        assertEquals(original, snapshot.serialize());
    }

    @Test void rejectedLobbyTeleportKeepsTheOriginalCaptureAndInventoryUntouched() {
        var teleports = new AtomicInteger();
        Player player = player(false, teleports);
        var snapshot = PlayerSnapshot.capture(player);
        var original = snapshot.serialize();
        assertThrows(IllegalStateException.class, () -> snapshot.restoreForLobby(player, player.getLocation()));
        assertEquals(1, teleports.get());
        assertEquals(original, snapshot.serialize());
        // A retry uses the same capture; capture itself never calls a setter.
        assertThrows(IllegalStateException.class, () -> snapshot.restoreForLobby(player, player.getLocation()));
        assertEquals(2, teleports.get());
        assertEquals(original, snapshot.serialize());
    }

    private static Player player(boolean acceptTeleport, AtomicInteger teleports) {
        var world = (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> "maison";
                    default -> throw new AssertionError(method.getName());
                });
        var inventory = (PlayerInventory) Proxy.newProxyInstance(PlayerInventory.class.getClassLoader(), new Class<?>[]{PlayerInventory.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getStorageContents" -> new ItemStack[36];
                    case "getArmorContents" -> new ItemStack[4];
                    case "getExtraContents" -> new ItemStack[1];
                    case "getHeldItemSlot" -> 3;
                    default -> throw new AssertionError("Mutation avant téléportation : " + method.getName());
                });
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> new UUID(0, 1);
                    case "getLocation" -> new Location(world, 10.5, 65, 20.5);
                    case "getWorld" -> world;
                    case "getInventory" -> inventory;
                    case "getGameMode" -> GameMode.SURVIVAL;
                    case "getActivePotionEffects" -> List.of();
                    case "getWalkSpeed", "getFlySpeed", "getExhaustion", "getExp", "getSaturation" -> 0.2f;
                    case "getAllowFlight", "isFlying", "isInvulnerable", "isCollidable" -> false;
                    case "getFoodLevel", "getLevel", "getFireTicks", "getTotalExperience" -> 1;
                    case "getHealth" -> 20.0;
                    case "teleport" -> { teleports.incrementAndGet(); yield acceptTeleport; }
                    default -> throw new AssertionError("Mutation avant téléportation : " + method.getName());
                });
    }
}
