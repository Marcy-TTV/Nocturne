package fr.marcy.nocturne.presentation;

import fr.marcy.nocturne.gui.RolePresentation;
import fr.marcy.nocturne.role.RoleId;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Short-lived role displays with one explicit viewer per entity. */
public final class RoleRevealStage {
    private record Reveal(ItemDisplay display, BukkitTask animation, BukkitTask expiry) {
        void remove() {
            animation.cancel();
            expiry.cancel();
            display.remove();
        }
    }

    private final JavaPlugin plugin;
    private final Map<UUID, Reveal> active = new HashMap<>();

    public RoleRevealStage(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void play(Player player, RoleId role, boolean packLoaded, int seconds) {
        UUID owner = player.getUniqueId();
        stop(owner);
        var stack = new ItemStack(RolePresentation.icon(role));
        if (packLoaded) {
            var meta = stack.getItemMeta();
            meta.setItemModel(new NamespacedKey("nocturne", role.name().toLowerCase(Locale.ROOT)));
            stack.setItemMeta(meta);
        }
        var eye = player.getEyeLocation();
        var direction = eye.getDirection();
        var position = eye.add(direction.multiply(1.65));
        var card = player.getWorld().spawn(position, ItemDisplay.class, display -> {
            display.setVisibleByDefault(false);
            display.setPersistent(false);
            display.setInvulnerable(true);
            display.setBillboard(Display.Billboard.CENTER);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            display.setItemStack(stack);
            scale(display, 0.16f);
        });
        player.showEntity(plugin, card);
        var animation = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!card.isValid()) return;
            card.setInterpolationDelay(0);
            card.setInterpolationDuration(10);
            scale(card, 0.65f);
        }, 2);
        var expiry = Bukkit.getScheduler().runTaskLater(plugin, () -> stop(owner),
                Math.min(56L, Math.max(8L, seconds * 20L - 1)));
        active.put(owner, new Reveal(card, animation, expiry));
    }

    private static void scale(ItemDisplay display, float value) {
        var transform = display.getTransformation();
        transform.getScale().set(value);
        display.setTransformation(transform);
    }

    public void stop(UUID owner) {
        var reveal = active.remove(owner);
        if (reveal != null) reveal.remove();
    }

    public void clear() {
        active.values().forEach(Reveal::remove);
        active.clear();
    }
}
