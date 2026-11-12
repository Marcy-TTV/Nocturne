package fr.marcy.nocturne.gui;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
    public GuiMenu(int size, String title) {
        this(size, title, null);
    }
    public GuiMenu(int size, String title, BooleanSupplier valid) {
        inventory = Bukkit.createInventory(this, size, Component.text(title, NamedTextColor.DARK_PURPLE));
        this.title = title;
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
    public Runnable deferredClick(InventoryClickEvent event) {
        if (event.getRawSlot() < 0 || event.getRawSlot() >= inventory.getSize()) return null;
        Consumer<InventoryClickEvent> action = actions.get(event.getRawSlot());
        if (action == null) return null;
        return () -> {
            if (valid == null || valid.getAsBoolean()) action.accept(event);
        };
    }
    public void open(Player player) { player.openInventory(inventory); }
    /** Splits long lore lines into wrapped segments of at most {@code maxWidth} characters. */
    public static List<String> wrapLines(List<String> lore, int maxWidth) {
        List<String> wrapped = new java.util.ArrayList<>();
        for (String line : lore) {
            if (line.length() <= maxWidth) { wrapped.add(line); continue; }
            int cursor = 0;
            while (cursor < line.length()) {
                int end = Math.min(cursor + maxWidth, line.length());
                if (end < line.length()) {
                    int space = line.lastIndexOf(' ', end);
                    if (space > cursor) end = space;
                }
                wrapped.add(line.substring(cursor, end).stripLeading());
                cursor = end;
                if (cursor < line.length() && line.charAt(cursor) == ' ') cursor++;
            }
        }
        return wrapped;
    }

    private static final int LORE_LINE_WIDTH = 42;

    public static ItemStack item(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, NamedTextColor.GOLD));
        meta.lore(wrapLines(lore, LORE_LINE_WIDTH).stream().map(line -> Component.text(line, NamedTextColor.GRAY)).toList());
        item.setItemMeta(meta); return item;
    }
    public static ItemStack head(java.util.UUID id, String name, List<String> lore) {
        ItemStack item = item(Material.PLAYER_HEAD, name, lore);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(id));
        item.setItemMeta(meta); return item;
    }
}
