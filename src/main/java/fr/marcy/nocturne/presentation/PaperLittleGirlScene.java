package fr.marcy.nocturne.presentation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * D06 optical prototype. Register this listener only with its owning game integration, close it on disable,
 * and do not approve the human recipe programmatically by default. All calls run on Paper's server thread.
 * No teleport, player visibility, world block, audio, inventory or potion state is changed.
 */
public final class PaperLittleGirlScene implements LittleGirlPeek.Scene, Listener, AutoCloseable {
    public enum Signal { PEEK_OPENED, PEEK_CLOSED, GIRL_FOUND, WOLF_FOUND, REPLACEMENT_REQUESTED }

    private static final double RANGE = 36;
    private static final double FRAME_COSINE = Math.cos(Math.toRadians(8));
    private static final double CLUE_RADIUS = 0.34;
    private final JavaPlugin plugin;
    private final LittleGirlPeek.Access access;
    private final LittleGirlPeek peek;
    private final BiConsumer<Player, Signal> feedback;
    private final NamespacedKey displayKey;
    private final List<Display> displays = new ArrayList<>();
    private final Set<UUID> clueViewers = new HashSet<>();
    private Location origin;
    private Location clue;
    private ItemDisplay clueDisplay;
    private UUID visibleFace;
    private BukkitTask task;

    public PaperLittleGirlScene(JavaPlugin plugin, LittleGirlPeek.Access access,
                               BiConsumer<Player, Signal> feedback) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.access = Objects.requireNonNull(access, "access");
        this.feedback = Objects.requireNonNull(feedback, "feedback");
        this.displayKey = new NamespacedKey(plugin, "little_girl_peek");
        this.peek = new LittleGirlPeek(access, this);
    }

    public void approveHumanRecipe() { peek.approveHumanRecipe(); }

    /** Revokes the temporary D06 allowance and removes every client-side scene entity. */
    public void endHumanRecipe() {
        peek.revokeHumanRecipe();
        if (task != null) task.cancel();
        task = null;
        clear();
    }

    public boolean openPackWindow(LittleGirlPeek.Window window) {
        close();
        if (!peek.openPackWindow(window)) return false;
        scheduleTicks();
        return true;
    }

    /** Reopens after the observer reconnects, preserving a still-active window for other reconnecting players. */
    public boolean ensurePackWindow(LittleGirlPeek.Window window) {
        if (!peek.ensurePackWindow(window)) {
            close();
            return false;
        }
        scheduleTicks();
        return true;
    }

    /** Hides temporary displays on pause or disconnect without discarding the current wake. */
    public void suspendPackWindow() {
        peek.suspendWindow();
    }

    public boolean hasPackWindow(LittleGirlPeek.Window window) {
        return peek.window().filter(window::equals).isPresent();
    }

    private void scheduleTicks() {
        if (task != null) return;
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            peek.tick();
            if (peek.window().isEmpty()) close();
        }, 1, 1);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void swap(PlayerSwapHandItemsEvent event) {
        var window = peek.window().orElse(null);
        if (window == null) return;
        var result = peek.toggle(event.getPlayer().getUniqueId(), window.token());
        if (result == LittleGirlPeek.PeekResult.REFUSED) return;
        event.setCancelled(true);
        feedback.accept(event.getPlayer(), result == LittleGirlPeek.PeekResult.OPENED
                ? Signal.PEEK_OPENED : Signal.PEEK_CLOSED);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void swing(PlayerAnimationEvent event) {
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        var window = peek.window().orElse(null);
        if (window == null) return;
        var result = peek.discover(event.getPlayer().getUniqueId(), window.token());
        if (result == LittleGirlPeek.Discovery.NONE) return;
        feedback.accept(event.getPlayer(), result == LittleGirlPeek.Discovery.REPLACEMENT_REQUESTED
                ? Signal.REPLACEMENT_REQUESTED : Signal.WOLF_FOUND);
        Player girl = Bukkit.getPlayer(window.girl());
        if (girl != null) feedback.accept(girl, Signal.GIRL_FOUND);
    }

    @EventHandler public void quit(PlayerQuitEvent event) { participantLeft(event.getPlayer().getUniqueId()); }
    @EventHandler public void worldChanged(PlayerChangedWorldEvent event) { participantLeft(event.getPlayer().getUniqueId()); }

    private void participantLeft(UUID actor) {
        var window = peek.window().orElse(null);
        if (window == null) return;
        if (window.girl().equals(actor) || window.wolves().contains(actor)) peek.participantDisconnected();
    }

    @EventHandler public void entitiesUnload(EntitiesUnloadEvent event) {
        if (event.getEntities().stream().anyMatch(displays::contains)) peek.endPeek();
    }

    @Override public boolean show(LittleGirlPeek.Window window) {
        clear();
        Player girl = Bukkit.getPlayer(window.girl());
        if (girl == null || !girl.isOnline()) return false;
        origin = girl.getEyeLocation();
        clue = origin.clone().add(0, 0.18, 0);
        try {
            var eye = item(clue, new ItemStack(Material.ENDER_EYE), 0.38f);
            clueDisplay = eye;
            for (UUID id : window.wolves()) {
                Player wolf = Bukkit.getPlayer(id);
                if (wolf != null && access.wolfPresent(window, id) && wolf.getWorld() == girl.getWorld()) {
                    wolf.showEntity(plugin, eye);
                    clueViewers.add(id);
                }
            }
            // Pick a single optical fragment before creating any profile-bearing client entity.
            Player face = window.wolves().stream().map(Bukkit::getPlayer)
                    .filter(Objects::nonNull).filter(Player::isOnline)
                    .filter(wolf -> access.wolfPresent(window, wolf.getUniqueId()))
                    .filter(wolf -> inFrame(origin, wolf.getEyeLocation()))
                    .filter(wolf -> unobstructed(origin, wolf.getEyeLocation()))
                    .min(Comparator.comparingDouble(wolf -> angleError(origin, wolf.getEyeLocation())))
                    .orElse(null);
            if (face != null && !face.getPlayerProfile().getTextures().isEmpty()) {
                visibleFace = face.getUniqueId();
                showFragment(girl, face);
            }
            return true;
        } catch (RuntimeException error) {
            clear();
            throw error;
        }
    }

    private void showFragment(Player girl, Player source) {
        var head = new ItemStack(Material.PLAYER_HEAD);
        var meta = (SkullMeta) head.getItemMeta();
        // Copy already-loaded vanilla skin textures only, never the owner's name/UUID or all pack profiles.
        var anonymous = Bukkit.createPlayerProfile(UUID.randomUUID());
        anonymous.setTextures(source.getPlayerProfile().getTextures());
        meta.setOwnerProfile(anonymous);
        head.setItemMeta(meta);
        Location at = source.getEyeLocation();
        var fragment = item(at, head, 0.65f);
        var mask = at.getWorld().spawn(at, BlockDisplay.class, display -> {
            prepare(display);
            display.setBlock(Material.BLACK_CONCRETE.createBlockData());
            var transform = display.getTransformation();
            transform.getTranslation().set(-0.24f, -0.25f, 0.19f);
            transform.getScale().set(0.48f, 0.32f, 0.06f);
            display.setTransformation(transform);
        });
        displays.add(mask);
        girl.showEntity(plugin, mask);
        girl.showEntity(plugin, fragment);
    }

    private ItemDisplay item(Location at, ItemStack stack, float scale) {
        var display = at.getWorld().spawn(at, ItemDisplay.class, entity -> {
            prepare(entity);
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            entity.setItemStack(stack);
            var transform = entity.getTransformation();
            transform.getScale().set(scale);
            entity.setTransformation(transform);
        });
        displays.add(display);
        return display;
    }

    private void prepare(Display display) {
        display.setVisibleByDefault(false);
        display.setPersistent(false);
        display.setInvulnerable(true);
        display.setBillboard(Display.Billboard.CENTER);
        display.setBrightness(new Display.Brightness(10, 10));
        display.setViewRange(0.75f);
        display.getPersistentDataContainer().set(displayKey, PersistentDataType.BYTE, (byte) 1);
    }

    @Override public boolean valid(LittleGirlPeek.Window window) {
        for (UUID id : List.copyOf(clueViewers)) {
            Player viewer = Bukkit.getPlayer(id);
            if (viewer == null || !viewer.isOnline() || !access.wolfPresent(window, id)) {
                clueViewers.remove(id);
                if (viewer != null && clueDisplay != null) viewer.hideEntity(plugin, clueDisplay);
            }
        }
        Player girl = Bukkit.getPlayer(window.girl());
        Player face = visibleFace == null ? null : Bukkit.getPlayer(visibleFace);
        return girl != null && girl.isOnline() && origin != null && origin.getWorld() == girl.getWorld()
                && origin.distanceSquared(girl.getEyeLocation()) <= 0.25 * 0.25
                && (visibleFace == null || face != null && face.isOnline() && access.wolfPresent(window, visibleFace))
                && !displays.isEmpty() && displays.stream().allMatch(Display::isValid);
    }

    @Override public boolean lookingAtClue(UUID id) {
        Player wolf = Bukkit.getPlayer(id);
        return wolf != null && wolf.isOnline() && clue != null && clueViewers.contains(id)
                && aimsAt(wolf.getEyeLocation(), clue) && unobstructed(wolf.getEyeLocation(), clue);
    }

    @Override public void refreshConnectedWolves(LittleGirlPeek.Window window) {
        if (clueDisplay == null || !clueDisplay.isValid()) return;
        Player girl = Bukkit.getPlayer(window.girl());
        if (girl == null || !girl.isOnline()) return;
        for (UUID id : window.wolves()) {
            if (clueViewers.contains(id)) continue;
            Player wolf = Bukkit.getPlayer(id);
            if (wolf == null || !wolf.isOnline() || wolf.getWorld() != girl.getWorld()
                    || !access.wolfPresent(window, id)) continue;
            wolf.showEntity(plugin, clueDisplay);
            clueViewers.add(id);
        }
    }

    static boolean inFrame(Location eye, Location target) {
        if (eye.getWorld() != target.getWorld()) return false;
        var offset = target.toVector().subtract(eye.toVector());
        double distance = offset.lengthSquared();
        return distance >= 0.25 && distance <= RANGE * RANGE
                && eye.getDirection().dot(offset.normalize()) >= FRAME_COSINE;
    }

    static boolean aimsAt(Location eye, Location target) {
        if (eye.getWorld() != target.getWorld()) return false;
        var offset = target.toVector().subtract(eye.toVector());
        double projection = offset.dot(eye.getDirection());
        return projection > 0 && offset.lengthSquared() <= RANGE * RANGE
                && offset.lengthSquared() - projection * projection <= CLUE_RADIUS * CLUE_RADIUS;
    }

    private static double angleError(Location eye, Location target) {
        return 1 - eye.getDirection().dot(target.toVector().subtract(eye.toVector()).normalize());
    }

    private static boolean unobstructed(Location eye, Location target) {
        if (eye.getWorld() == null || eye.getWorld() != target.getWorld()) return false;
        var offset = target.toVector().subtract(eye.toVector());
        return offset.lengthSquared() > 0 && eye.getWorld().rayTraceBlocks(eye, offset.clone().normalize(),
                offset.length(), FluidCollisionMode.NEVER, true) == null;
    }

    @Override public void clear() {
        var expired = List.copyOf(displays);
        displays.clear();
        clueViewers.clear();
        origin = null;
        clue = null;
        clueDisplay = null;
        visibleFace = null;
        expired.forEach(Display::remove);
    }

    @Override public void close() {
        peek.closeWindow();
        if (task != null) task.cancel();
        task = null;
    }
}
