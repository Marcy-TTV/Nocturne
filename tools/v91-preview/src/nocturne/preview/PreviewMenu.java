
package nocturne.preview;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

final class PreviewMenu implements InventoryHolder {
    private static final TextColor INK = TextColor.color(0x403028);
    private static final TextColor PARCHMENT = TextColor.color(0xF2D8A0);
    private static final TextColor SELECTED = TextColor.color(0x91DDAC);
    private final V91Preview plugin;
    private final UUID owner;
    private final Inventory inventory;
    private final Map<Integer, Runnable> actions = new HashMap<>();

    PreviewMenu(V91Preview plugin, Player player, int rows, String title) {
        this.plugin = plugin;
        owner = player.getUniqueId();
        inventory = Bukkit.createInventory(this, rows * 9, Component.text(title, INK));
    }

    PreviewMenu button(int slot, Material material, String label, Runnable action, String... lore) {
        return icon(slot, material, label, action, false, lore);
    }

    PreviewMenu selected(int slot, Material material, String label, Runnable action, String... lore) {
        return icon(slot, material, label, action, true, lore);
    }

    private PreviewMenu icon(int slot, Material material, String label, Runnable action, boolean selected, String[] lore) {
        var item = ItemStack.of(material);
        // Potion tooltips can derive their name from the contents unless a custom name is present.
        item.setData(DataComponentTypes.CUSTOM_NAME, Component.text(label, selected ? SELECTED : PARCHMENT)
                .decoration(TextDecoration.ITALIC, false));
        if (lore.length > 0) {
            item.setData(DataComponentTypes.LORE, ItemLore.lore(Arrays.stream(lore)
                    .map(line -> (Component) Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false))
                    .toList()));
        }
        if (selected) item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        item.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                .addHiddenComponents(DataComponentTypes.ATTRIBUTE_MODIFIERS, DataComponentTypes.ENCHANTMENTS,
                        DataComponentTypes.STORED_ENCHANTMENTS, DataComponentTypes.POTION_CONTENTS,
                        DataComponentTypes.UNBREAKABLE, DataComponentTypes.TRIM)
                .build());
        inventory.setItem(slot, item);
        if (action != null) actions.put(slot, action);
        else actions.remove(slot);
        return this;
    }

    void open() {
        var player = Bukkit.getPlayer(owner);
        if (plugin.allowed(player)) plugin.show(player, this);
    }

    boolean belongsTo(Player player) { return owner.equals(player.getUniqueId()); }
    Runnable action(int slot) { return actions.get(slot); }
    @Override public Inventory getInventory() { return inventory; }
}
