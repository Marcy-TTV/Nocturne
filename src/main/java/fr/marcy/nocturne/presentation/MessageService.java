package fr.marcy.nocturne.presentation;

import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** All dynamic placeholders are plain text, so player names cannot inject MiniMessage tags. */
public final class MessageService implements AutoCloseable {
    private final JavaPlugin plugin;
    private java.util.function.Predicate<Player> reducedMotion = player -> false;

    public void reducedMotion(java.util.function.Predicate<Player> preference) { reducedMotion = preference; }
    private final MiniMessage mini = MiniMessage.miniMessage();
    private final RoleRegistry roleRegistry = new RoleRegistry();
    private YamlConfiguration messages;
    private final Map<UUID, Announcement> announcements = new HashMap<>();

    private static final class Announcement {
        final TitleSequence sequence = new TitleSequence();
        BukkitTask task;
    }

    public MessageService(JavaPlugin plugin) { this.plugin = plugin; reload(); }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "messages_fr.yml");
        if (!file.exists()) plugin.saveResource("messages_fr.yml", false);
        messages = YamlConfiguration.loadConfiguration(file);
        var resource = plugin.getResource("messages_fr.yml");
        if (resource != null) {
            try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
                var defaults = YamlConfiguration.loadConfiguration(reader);
                messages.setDefaults(defaults);
                PanoramaMessages.upgrade(messages, defaults);
            } catch (java.io.IOException error) {
                plugin.getLogger().warning("Lecture des messages intégrés impossible : " + error.getMessage());
            }
        }
    }

    public String roleName(RoleId role) {
        return Objects.requireNonNullElse(messages.getString("roles." + role.name() + ".name"), roleRegistry.get(role).frenchName());
    }
    public String roleDescription(RoleId role) {
        return Objects.requireNonNullElse(messages.getString("roles." + role.name() + ".description"), roleRegistry.get(role).description());
    }
    public Component text(String key) { return text(key, Map.of()); }
    public Component text(String key, Map<String, ?> variables) {
        String template = messages.getString(key);
        if (template == null) template = "<gray>" + mini.escapeTags(key) + "</gray>";
        TagResolver.Builder resolver = TagResolver.builder();
        variables.forEach((name, value) -> resolver.resolver(Placeholder.unparsed(name, String.valueOf(value))));
        try { return mini.deserialize(template, resolver.build()); }
        catch (RuntimeException error) { return Component.text(template); }
    }
    public Component raw(String source) {
        try { return mini.deserialize(source); }
        catch (RuntimeException error) { return Component.text(source); }
    }
    public void send(Player player, String key) { send(player, text(key)); }
    public void send(Player player, String key, Map<String, ?> variables) { send(player, text(key, variables)); }
    public void send(Player player, Component message) {
        TextLayout.wrap(message, TextLayout.CHAT).forEach(player::sendMessage);
    }

    public Component status(String label, int seconds) {
        var suffix = Component.text(" · " + seconds + " s");
        return TextLayout.singleLine(Component.text(label), TextLayout.STATUS - TextLayout.width(suffix)).append(suffix);
    }

    public void revealRole(Player player, RoleId role) {
        if (reducedMotion.test(player)) { remindRole(player, role); return; }
        var values = Map.of("role", roleName(role), "description", roleDescription(role));
        Component heading = text("role.title", values);
        String subtitle = messages.getString("role.subtitle");
        if (!"<gray><description></gray>".equals(subtitle)) {
            show(player, heading, text("role.subtitle", values));
        } else if (TextLayout.width(heading) <= TextLayout.TITLE) {
            show(player, heading, text("role.hint"));
        } else {
            show(player, text("role.label"), heading);
        }
        remindRole(player, role);
    }

    public void remindRole(Player player, RoleId role) {
        send(player, "role.assigned", Map.of("role", roleName(role), "description", roleDescription(role)));
    }

    public void title(Player player, String titleKey, String subtitleKey, Map<String, ?> variables) {
        show(player, text(titleKey, variables), text(subtitleKey, variables));
    }

    /** Phase changes replace the previous cinematic. Long custom text remains available in chat. */
    public void cinematic(Player player, String titleKey, String subtitleKey, Map<String, ?> variables, int availableSeconds) {
        finishTitles(player);
        clearTitles(player);
        Component heading = text(titleKey, variables), caption = text(subtitleKey, variables);
        if (reducedMotion.test(player)) {
            send(player, heading);
            send(player, caption);
            return;
        }
        var pages = TitleSequence.pages(heading, caption);
        if (pages.size() > 1) {
            send(player, heading);
            send(player, caption);
        }
        UUID id = player.getUniqueId();
        var current = new Announcement();
        announcements.put(id, current);
        var times = TitleSequence.cinematicTimes(availableSeconds);
        Component title = TextLayout.singleLine(heading, TextLayout.TITLE);
        Component subtitle = TextLayout.singleLine(caption, TextLayout.SUBTITLE);
        if (TextLayout.width(heading) > TextLayout.TITLE) {
            title = TextLayout.singleLine(text("cinematic.label"), TextLayout.TITLE);
            subtitle = TextLayout.singleLine(heading, TextLayout.SUBTITLE);
        }
        player.showTitle(Title.title(title, subtitle, times));
        long milliseconds = times.fadeIn().plus(times.stay()).plus(times.fadeOut()).toMillis();
        current.task = Bukkit.getScheduler().runTaskLater(plugin, () -> displayNext(id, current), milliseconds / 50L);
    }

    public void turnStatus(Player player, int seconds) {
        player.sendActionBar(TextLayout.singleLine(text("game.turn-status", Map.of("seconds", seconds)), TextLayout.STATUS));
    }

    private void show(Player player, Component heading, Component caption) {
        if (reducedMotion.test(player)) {
            send(player, heading);
            send(player, caption);
            return;
        }
        UUID id = player.getUniqueId();
        var pages = TitleSequence.pages(heading, caption);
        var current = announcements.get(id);
        // In a busy sequence keep the entire announcement together in chat.
        if (current != null) {
            if (!current.sequence.enqueue(pages)) { send(player, heading); send(player, caption); }
            return;
        }
        current = new Announcement();
        announcements.put(id, current);
        if (!current.sequence.enqueue(pages)) {
            send(player, heading);
            send(player, caption);
            current.sequence.enqueue(pages.subList(0, 1));
        }
        displayNext(id, current);
    }

    private void displayNext(UUID id, Announcement current) {
        Player player = Bukkit.getPlayer(id);
        var page = current.sequence.next();
        if (player == null || !player.isOnline() || page == null) {
            announcements.remove(id, current);
            return;
        }
        player.showTitle(Title.title(page.title(), page.subtitle(),
                Title.Times.times(Duration.ofMillis(350), Duration.ofMillis(3000), Duration.ofMillis(450))));
        current.task = Bukkit.getScheduler().runTaskLater(plugin, () -> displayNext(id, current), TitleSequence.PAGE_TICKS);
    }

    public void clearTitles(Player player) {
        var current = announcements.remove(player.getUniqueId());
        if (current != null) {
            if (current.task != null) current.task.cancel();
            if (player.isOnline()) player.clearTitle();
        }
    }

    public void finishTitles(Player player) {
        var current = announcements.get(player.getUniqueId());
        if (current == null) return;
        for (var page = current.sequence.next(); page != null; page = current.sequence.next()) {
            send(player, page.title());
            if (!page.subtitle().equals(Component.empty())) send(player, page.subtitle());
        }
    }

    @Override public void close() {
        for (UUID id : List.copyOf(announcements.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) clearTitles(player);
            else {
                var current = announcements.remove(id);
                if (current.task != null) current.task.cancel();
            }
        }
    }
}
