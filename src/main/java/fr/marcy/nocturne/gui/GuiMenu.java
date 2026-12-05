package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.presentation.TextLayout;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

/** Every action is selected by slot in an owned inventory, never by display name. */
public final class GuiMenu implements InventoryHolder {
    private final Inventory inventory;
    private final String title;
    private final BooleanSupplier valid;
    private final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();
    private final Map<String, Integer> botControls = new HashMap<>();
    private String botView = "";
    private boolean phaseBound;
    public GuiMenu(int size, String title) {
        this(size, title, null);
    }
    public GuiMenu(int size, String title, BooleanSupplier valid) {
        Component visibleTitle = TextLayout.singleLine(Component.text(title, TextColor.color(0x403028)), TextLayout.INVENTORY);
        inventory = Bukkit.createInventory(this, size, visibleTitle);
        this.title = PlainTextComponentSerializer.plainText().serialize(visibleTitle);
        this.valid = valid;
    }
    @Override public Inventory getInventory() { return inventory; }
    public GuiMenu button(int slot, Material material, String name, List<String> lore, Consumer<InventoryClickEvent> action) {
        return button(slot, item(material, name, lore), action);
    }
    public GuiMenu button(int slot, ItemStack item, Consumer<InventoryClickEvent> action) {
        inventory.setItem(slot, item);
        if (action != null) actions.put(slot, action); else actions.remove(slot);
        return this;
    }
    public boolean independent() { return valid != null; }
    public GuiMenu phaseBound() { phaseBound = true; return this; }
    public boolean isPhaseBound() { return phaseBound; }
    public GuiMenu botView(String view) { botView = view; return this; }
    public String botView() { return botView; }
    public String title() { return title; }
    public GuiMenu botControl(String key, int slot) {
        if (!actions.containsKey(slot)) throw new IllegalArgumentException("Ce bouton n’a pas d’action.");
        botControls.put(key, slot);
        return this;
    }
    public Integer botSlot(String key) { return botControls.get(key); }
    public void clear(int slot) { inventory.clear(slot); actions.remove(slot); }
    void updateLore(int slot, List<String> lore) {
        ItemStack item = inventory.getItem(slot);
        if (item == null) return;
        ItemMeta meta = item.getItemMeta();
        meta.lore(loreComponents(lore));
        item.setItemMeta(meta);
        inventory.setItem(slot, item);
    }
    public Runnable deferredClick(InventoryClickEvent event) {
        if (event.getRawSlot() < 0 || event.getRawSlot() >= inventory.getSize()) return null;
        Consumer<InventoryClickEvent> action = actions.get(event.getRawSlot());
        if (action == null) return null;
        return () -> {
            if (valid == null || valid.getAsBoolean()) action.accept(event);
        };
    }
    public void open(Player player) { player.openInventory(inventory); }
    static List<Component> loreComponents(List<String> lore) {
        return lore.stream().flatMap(line -> TextLayout.wrap(Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false), TextLayout.LORE).stream()).toList();
    }

    public static ItemStack item(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        Component heading = Component.text(name, TextColor.color(0xF2D8A0)).decoration(TextDecoration.ITALIC, false);
        meta.displayName(TextLayout.singleLine(heading, TextLayout.ITEM_NAME));
        List<Component> description = new java.util.ArrayList<>();
        if (TextLayout.wrap(heading, TextLayout.ITEM_NAME).size() > 1) description.addAll(TextLayout.wrap(heading, TextLayout.LORE));
        description.addAll(loreComponents(lore));
        meta.lore(description);
        item.setItemMeta(meta); return item;
    }
    public static ItemStack head(java.util.UUID id, String name, List<String> lore) {
        ItemStack item = item(Material.PLAYER_HEAD, name, lore);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(id));
        item.setItemMeta(meta); return item;
    }
}
