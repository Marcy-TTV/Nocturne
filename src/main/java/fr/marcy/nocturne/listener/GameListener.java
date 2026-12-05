package fr.marcy.nocturne.listener;

import fr.marcy.nocturne.game.GameController;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.gui.GuiMenu;
import fr.marcy.nocturne.player.Participant;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

public final class GameListener implements Listener {
    private static final double WHISPER_RANGE_SQUARED = 12 * 12;
    private final GameController controller;
    private final Predicate<Player> practiceJournal;
    private final Consumer<Player> practiceQuit;
    public GameListener(GameController controller, Predicate<Player> practiceJournal, Consumer<Player> practiceQuit) {
        this.controller = controller;
        this.practiceJournal = practiceJournal;
        this.practiceQuit = practiceQuit;
    }
    @EventHandler public void join(PlayerJoinEvent event) { controller.onPlayerJoin(event.getPlayer()); }
    @EventHandler public void quit(PlayerQuitEvent event) {
        practiceQuit.accept(event.getPlayer());
        controller.quit(event.getPlayer());
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void click(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getView().getTopInventory().getHolder() instanceof GuiMenu menu) {
            event.setCancelled(true);
            // Inventory replacement is forbidden inside InventoryClickEvent by Bukkit.
            // Check that the same owned view is still open before invoking its callback.
            if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getView().getTopInventory().getSize()) return;
            boolean adminShortcut = menu.independent() && player.hasPermission("nocturne.admin")
                    && (event.getClick() == ClickType.SHIFT_LEFT || event.getClick() == ClickType.SHIFT_RIGHT);
            if (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT && !adminShortcut) return;
            Runnable action = menu.deferredClick(event);
            if (action == null) return;
            var game = controller.session(); var token = game.token();
            Bukkit.getScheduler().runTask(controller.plugin(), () -> {
                if (player.isOnline() && player.getOpenInventory().getTopInventory() == menu.getInventory()
                    && (menu.independent() || controller.current(game,token))) action.run();
            });
        } else if (controller.managed(player.getUniqueId()) && (!controller.lobby()
                || controller.isJournal(event.getCurrentItem())
                || controller.isJournal(event.getCursor())
                || (event.getHotbarButton() >= 0 && controller.isJournal(player.getInventory().getItem(event.getHotbarButton()))))) {
            event.setCancelled(true);
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof GuiMenu
                || controller.managed(event.getWhoClicked().getUniqueId()) && (!controller.lobby() || controller.isJournal(event.getOldCursor()))) {
            event.setCancelled(true);
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void journal(PlayerInteractEvent event) {
        Player player = event.getPlayer(); if (!controller.managed(player.getUniqueId())) return;
        if (controller.isJournal(event.getItem()) && event.getAction().isRightClick()) {
            event.setCancelled(true);
            if (!practiceJournal.test(player)) controller.menu().open(player);
            return;
        }
        if (event.getAction().isLeftClick() && controller.canPublicVote(player.getUniqueId())) {
            var hit = player.getWorld().rayTraceEntities(player.getEyeLocation(),player.getEyeLocation().getDirection(),35,0.5,
                entity -> entity instanceof Player target
                    && !target.getUniqueId().equals(player.getUniqueId())
                    && controller.managed(target.getUniqueId())
                    && controller.seated(target.getUniqueId())
                    && target.getGameMode() != GameMode.SPECTATOR
                    && player.canSee(target));
            if (hit != null && hit.getHitEntity() instanceof Player target) controller.publicVote(player,target.getUniqueId());
        }
        if (protectedPlayer(player)) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void attack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player attacker && controller.managed(attacker.getUniqueId())) {
            if (event.getEntity() instanceof Player target
                    && controller.managed(target.getUniqueId())
                    && controller.seated(target.getUniqueId())
                    && target.getGameMode() != GameMode.SPECTATOR
                    && attacker.canSee(target)) {
                controller.publicVote(attacker,target.getUniqueId());
            }
            if (protectedPlayer(attacker)) event.setCancelled(true);
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void damage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && protectedPlayer(player)) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void interactEntity(PlayerInteractEntityEvent event) { if (protectedPlayer(event.getPlayer())) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST) public void interactEntityAt(PlayerInteractAtEntityEvent event) { if (protectedPlayer(event.getPlayer())) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST) public void move(PlayerMoveEvent event) {
        if (event.getTo() == null) return;
        if (!controller.seated(event.getPlayer().getUniqueId())) {
            if (controller.managed(event.getPlayer().getUniqueId())) {
                var recovery = controller.arena().fallRecovery(event.getTo(), event.getPlayer().getGameMode());
                if (recovery != null) {
                    event.getPlayer().setFallDistance(0);
                    event.setTo(recovery);
                }
            }
            return;
        }
        Location seat = controller.seat(event.getPlayer().getUniqueId()); if (seat == null) return;
        Location to = event.getTo();
        if (!(event instanceof PlayerTeleportEvent) && controller.debateOpen()) {
            if (controller.canWalkDuringDebate(to)) return;
            if (controller.canWalkDuringDebate(event.getFrom())) {
                event.setCancelled(true);
                return;
            }
        }
        if (to.getWorld() != seat.getWorld() || to.distanceSquared(seat) > 0.01) {
            Location corrected = seat.clone(); corrected.setYaw(to.getYaw()); corrected.setPitch(to.getPitch()); event.setTo(corrected);
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void teleport(PlayerTeleportEvent event) {
        if (!controller.seated(event.getPlayer().getUniqueId()) || event.getTo() == null) return;
        Location seat = controller.seat(event.getPlayer().getUniqueId());
        if (seat != null && (event.getTo().getWorld() != seat.getWorld() || event.getTo().distanceSquared(seat) > 0.01)) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void breakBlock(BlockBreakEvent event) { if (protectedPlayer(event.getPlayer())) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST) public void placeBlock(BlockPlaceEvent event) { if (protectedPlayer(event.getPlayer())) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST) public void drop(PlayerDropItemEvent event) { if (controller.managed(event.getPlayer().getUniqueId())) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST) public void swap(PlayerSwapHandItemsEvent event) { if (controller.managed(event.getPlayer().getUniqueId())) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST) public void pickup(EntityPickupItemEvent event) { if (event.getEntity() instanceof Player player && protectedPlayer(player)) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST) public void hunger(FoodLevelChangeEvent event) { if (event.getEntity() instanceof Player player && protectedPlayer(player)) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true) public void chat(AsyncChatEvent event) {
        Player sender = event.getPlayer(); if (!controller.managed(sender.getUniqueId())) return;
        event.setCancelled(true); Component message = event.message();
        GameController.ChatContext context = controller.chatContext();
        // Read every mutable rules property on the server thread, never on chat's async thread.
        Bukkit.getScheduler().runTask(controller.plugin(), () -> {
            if (context != null && controller.current(context.game(),context.token())) routeChat(sender,message);
        });
    }
    private void routeChat(Player sender, Component message) {
        if (!sender.isOnline() || !controller.managed(sender.getUniqueId())) return;
        var session = controller.session(); Participant source = session.participants().get(sender.getUniqueId());
        if (!canSendManagedChat(session, sender.getUniqueId())) {
            controller.messages().send(sender, "chat.puppet-silenced");
            return;
        }
        String body = PlainTextComponentSerializer.plainText().serialize(message);
        if (body.equals("~") || body.startsWith("~ ")) {
            whisper(sender, source, body.substring(1).strip());
            return;
        }
        boolean dead = spectatorChat(session, sender.getUniqueId());
        boolean wolves = packChat(session.phase(), session.turn(), source);
        if (session.phase() == GamePhase.DAY_DEFENSE && !dead && !session.canPlead(sender.getUniqueId())) {
            controller.messages().send(sender, "chat.defense-floor");
            return;
        }
        boolean publicChat = controller.lobby() || session.phase() == GamePhase.DAY_DISCUSSION
                || session.phase() == GamePhase.DAY_NOMINATION || session.phase() == GamePhase.DAY_DEFENSE
                || session.phase() == GamePhase.DAY_VOTE
                || session.phase() == GamePhase.MAYOR_ELECTION || session.phase() == GamePhase.TIE_BREAK
                || session.phase() == GamePhase.GAME_END;
        if (!dead && !wolves && !publicChat) { controller.messages().send(sender,"chat.muted"); return; }
        Component text = controller.messages().text(
                dead ? "chat.spectator" : wolves ? "chat.wolves" : "chat.village",
                java.util.Map.of("player", dead || wolves ? sender.getName() : controller.villageChatName(sender),
                        "message", body));
        for (Player recipient : Bukkit.getOnlinePlayers()) {
            if (!controller.managed(recipient.getUniqueId())) continue;
            Participant target = session.participants().get(recipient.getUniqueId());
            if (dead && !spectatorChat(session, recipient.getUniqueId())) continue;
            if (wolves && !livingWolf(target)) continue;
            controller.messages().send(recipient, text);
        }
    }
    private void whisper(Player sender, Participant source, String body) {
        Location origin = sender.getLocation();
        var messages = controller.messages();
        if (!livingConnected(source) || !controller.canWalkDuringDebate(origin)) {
            messages.send(sender, "chat.whisper-closed");
            return;
        }
        if (body.isEmpty()) {
            messages.send(sender, "chat.whisper-hint");
            return;
        }
        Component text = messages.text("chat.whisper", java.util.Map.of("player", sender.getName(), "message", body));
        var participants = controller.session().participants();
        boolean delivered = false;
        for (Player recipient : Bukkit.getOnlinePlayers()) {
            if (sender.equals(recipient) || !controller.managed(recipient.getUniqueId())) continue;
            Location destination = recipient.getLocation();
            if (canHearWhisper(participants.get(recipient.getUniqueId()), origin, destination)
                    && controller.canWalkDuringDebate(destination)) {
                messages.send(recipient, text);
                delivered = true;
            }
        }
        if (delivered) messages.send(sender, text);
        else messages.send(sender, "chat.whisper-alone");
    }

    static boolean canHearWhisper(Participant recipient, Location origin, Location destination) {
        return livingConnected(recipient) && origin.getWorld() == destination.getWorld()
                && origin.toVector().distanceSquared(destination.toVector()) <= WHISPER_RANGE_SQUARED;
    }

    static boolean packChat(GamePhase phase, NightTurn turn, Participant source) {
        return phase == GamePhase.NIGHT_ACTIONS && turn == NightTurn.PACK && livingWolf(source);
    }

    static boolean spectatorChat(GameSession game, UUID player) {
        return game.phase() != GamePhase.IDLE && game.phase() != GamePhase.LOBBY
                && !game.publiclyAlive(player);
    }

    static boolean canSendManagedChat(GameSession game, UUID player) {
        return game.phase() == GamePhase.IDLE || game.phase() == GamePhase.LOBBY
                || game.phase() == GamePhase.GAME_END || spectatorChat(game, player) || game.canSpeak(player);
    }

    private static boolean livingWolf(Participant player) {
        return livingConnected(player) && player.wolfAligned();
    }
    private static boolean livingConnected(Participant player) {
        return player != null && player.connected() && player.alive();
    }
    private boolean protectedPlayer(Player player) {
        return controller.managed(player.getUniqueId()) && (controller.seated(player.getUniqueId()) || controller.arena().world() != null && player.getWorld() == controller.arena().world());
    }
    @EventHandler public void packStatus(PlayerResourcePackStatusEvent event) {
        if (!controller.isNocturnePack(event.getID()) || !controller.managed(event.getPlayer().getUniqueId())) return;
        String status = event.getStatus().name();
        controller.packLoaded(event.getPlayer(),status.equals("SUCCESSFULLY_LOADED"));
        if ((status.equals("DECLINED") || status.equals("FAILED_DOWNLOAD") || status.equals("INVALID_URL") || status.equals("FAILED_RELOAD")) && controller.requiresPack()) {
            event.getPlayer().kick(Component.text("Ce serveur demande le pack Nocturne. Activez les packs du serveur pour revenir."));
        }
    }
}
