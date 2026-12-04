
package nocturne.preview;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.DialogBase.DialogAfterAction;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.java.JavaPlugin;

public final class V91Preview extends JavaPlugin implements Listener {
    private record Comparison(String id, String label, Material icon) {}
    private static final List<Comparison> SCREENS = List.of(
            new Comparison("journal", "Préparation", Material.COMPASS),
            new Comparison("vote", "Vote du conseil", Material.PAPER),
            new Comparison("nuit", "Pouvoir de nuit", Material.ENDER_EYE),
            new Comparison("spectateur", "Spectateur", Material.SPYGLASS),
            new Comparison("chronique", "Chronique", Material.WRITABLE_BOOK),
            new Comparison("bilan", "Bilan de partie", Material.WRITTEN_BOOK),
            new Comparison("admin", "Administration", Material.LECTERN),
            new Comparison("regles", "Règles", Material.BOOK),
            new Comparison("plan", "Plan du village", Material.MAP),
            new Comparison("essai", "Essais avec bots", Material.CHEST),
            new Comparison("diagnostics", "Diagnostics", Material.COMPARATOR));
    private final Map<UUID, UUID> dialogs = new HashMap<>();
    private final Set<UUID> pendingClicks = new HashSet<>();
    private BeforeViews beforeViews;
    private PlayerPreview playerPreview;
    private AdminPreview adminPreview;

    @Override public void onEnable() {
        if (!"127.0.0.1".equals(Bukkit.getIp()) || !Boolean.getBoolean("nocturne.v91.preview")) {
            getLogger().severe("Le comparateur nécessite une instance V9.1 dédiée en boucle locale.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        beforeViews = new BeforeViews(this);
        playerPreview = new PlayerPreview(this);
        adminPreview = new AdminPreview(this);
        Objects.requireNonNull(getCommand("ux")).setTabCompleter((sender, command, alias, args) -> {
            if (!sender.hasPermission("nocturneux.preview")) return List.of();
            if (args.length == 1) return List.of("avant", "apres").stream().filter(s -> s.startsWith(args[0])).toList();
            if (args.length == 2) return SCREENS.stream().map(Comparison::id).filter(s -> s.startsWith(args[1])).toList();
            return List.of();
        });
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("Comparateur V9 / V9.1 prêt. Joueur autorisé : /ux.");
    }

    @Override public void onDisable() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof PreviewMenu) player.closeInventory();
            if (dialogs.containsKey(player.getUniqueId())) player.closeDialog();
        }
        dialogs.clear();
        pendingClicks.clear();
    }

    boolean allowed(Player player) {
        return isEnabled() && player != null && player.isOnline() && player.hasPermission("nocturneux.preview")
                && player.getAddress() != null && player.getAddress().getAddress().isLoopbackAddress();
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Player player;
        if (sender instanceof Player viewer && allowed(viewer)) player = viewer;
        else if (sender instanceof ConsoleCommandSender) {
            var viewers = Bukkit.getOnlinePlayers().stream().filter(this::allowed).toList();
            if (viewers.size() != 1) {
                sender.sendMessage(Component.text("Connectez un seul opérateur à l’instance de comparaison."));
                return true;
            }
            player = viewers.getFirst();
        } else return true;
        if (args.length == 0) compare(player);
        else if (args.length == 2 && "avant".equals(args[0])) before(player, args[1]);
        else if (args.length == 2 && "apres".equals(args[0])) after(player, args[1]);
        else player.sendMessage(Component.text("/ux [avant|apres] <écran>"));
        return true;
    }

    PreviewMenu menu(Player player, int rows, String title) { return new PreviewMenu(this, player, rows, title); }

    void show(Player player, PreviewMenu menu) {
        cancelDialog(player);
        player.openInventory(menu.getInventory());
    }

    private void cancelDialog(Player player) {
        if (dialogs.remove(player.getUniqueId()) != null) player.closeDialog();
    }

    void compare(Player player) {
        if (!allowed(player)) return;
        var menu = menu(player, 4, "Comparer les interfaces");
        for (int i = 0; i < SCREENS.size(); i++) {
            var screen = SCREENS.get(i);
            menu.button(9 + i, screen.icon(), screen.label(), () -> compare(player, screen));
        }
        menu.open();
    }

    private void compare(Player player, Comparison screen) {
        var menu = menu(player, 3, screen.label());
        menu.button(11, Material.BOOK, "V9", () -> before(player, screen.id()), "Interface livrée");
        menu.button(15, Material.WRITABLE_BOOK, "V9.1", () -> after(player, screen.id()), "Prototype");
        menu.button(18, Material.ARROW, "Retour", () -> compare(player));
        menu.open();
    }

    private void before(Player player, String page) {
        if (!allowed(player)) return;
        cancelDialog(player);
        if (beforeViews.open(player, page)) getLogger().info("UX_SHOW AVANT " + page);
        else status(player, "Écran de comparaison inconnu.");
    }

    void after(Player player, String page) {
        if (!allowed(player)) return;
        cancelDialog(player);
        if (adminPreview.open(player, page) || playerPreview.open(player, page)) getLogger().info("UX_SHOW APRES " + page);
        else status(player, "Prototype inconnu.");
    }

    void status(Player player, String feedback) {
        if (!allowed(player)) return;
        player.sendActionBar(Component.text(feedback, TextColor.color(0xE5B95B)));
    }

    void confirm(Player player, String title, String body, Runnable cancel, Runnable confirm) {
        if (!allowed(player)) return;
        cancelDialog(player);
        player.closeInventory();
        UUID owner = player.getUniqueId();
        UUID ticket = UUID.randomUUID();
        dialogs.put(owner, ticket);
        var back = dialogButton(owner, ticket, "Annuler", cancel);
        var accept = dialogButton(owner, ticket, "Confirmer", confirm);
        var base = DialogBase.builder(Component.text(title))
                .canCloseWithEscape(true).pause(false).afterAction(DialogAfterAction.CLOSE)
                .body(body.isBlank() ? List.of() : List.of(DialogBody.plainMessage(Component.text(body)))).build();
        var type = DialogType.multiAction(List.of(back, accept)).columns(2)
                .exitAction(dialogButton(owner, ticket, "Retour", cancel)).build();
        player.showDialog(Dialog.create(builder -> builder.empty().base(base).type(type)));
    }

    private ActionButton dialogButton(UUID owner, UUID ticket, String label, Runnable action) {
        return ActionButton.builder(Component.text(label, NamedTextColor.WHITE)).width(110)
                .action(DialogAction.customClick((response, audience) -> {
                    if (action == null || !(audience instanceof Player player) || !owner.equals(player.getUniqueId())
                            || !isEnabled()) return;
                    try {
                        Bukkit.getScheduler().runTask(this, () -> {
                            if (allowed(Bukkit.getPlayer(owner)) && dialogs.remove(owner, ticket)) action.run();
                        });
                    } catch (IllegalPluginAccessException ignored) {
                        // The preview was disabled between validation and scheduling.
                    }
                }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofSeconds(45)).build())).build();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof PreviewMenu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !allowed(player) || !menu.belongsTo(player)
                || event.getClickedInventory() != menu.getInventory()
                || (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT)) return;
        Runnable action = menu.action(event.getRawSlot());
        UUID owner = player.getUniqueId();
        if (action == null || !pendingClicks.add(owner)) return;
        Bukkit.getScheduler().runTask(this, () -> {
            pendingClicks.remove(owner);
            if (allowed(player) && player.getOpenInventory().getTopInventory().getHolder() == menu) action.run();
        });
    }

    @EventHandler public void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof PreviewMenu) event.setCancelled(true);
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        UUID owner = event.getPlayer().getUniqueId();
        dialogs.remove(owner);
        pendingClicks.remove(owner);
        playerPreview.forget(owner);
        adminPreview.forget(owner);
    }
}
