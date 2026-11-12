package fr.marcy.nocturne.presentation;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.time.Duration;
import java.util.Map;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;

/** All dynamic placeholders are plain text, so player names cannot inject MiniMessage tags. */
public final class MessageService {
    private final JavaPlugin plugin;
    private final MiniMessage mini = MiniMessage.miniMessage();
    private final RoleRegistry roleRegistry = new RoleRegistry();
    private YamlConfiguration messages;

    public MessageService(JavaPlugin plugin) { this.plugin = plugin; reload(); }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "messages_fr.yml");
        if (!file.exists()) plugin.saveResource("messages_fr.yml", false);
        messages = YamlConfiguration.loadConfiguration(file);
    }

    public String roleName(RoleId role) {
        return messages.getString("roles." + role.name() + ".name", roleRegistry.get(role).frenchName());
    }
    public String roleDescription(RoleId role) {
        return messages.getString("roles." + role.name() + ".description", roleRegistry.get(role).description());
    }
    public Component text(String key) { return text(key, Map.of()); }
    public Component text(String key, Map<String, ?> variables) {
        String template = messages.getString(key, "<gray>" + mini.escapeTags(key) + "</gray>");
        TagResolver.Builder resolver = TagResolver.builder();
        variables.forEach((name, value) -> resolver.resolver(Placeholder.unparsed(name, String.valueOf(value))));
        try { return mini.deserialize(template, resolver.build()); }
        catch (RuntimeException error) { return Component.text(template); }
    }
    public Component raw(String source) {
        try { return mini.deserialize(source); }
        catch (RuntimeException error) { return Component.text(source); }
    }
    public void send(Player player, String key) { player.sendMessage(text(key)); }
    public void send(Player player, String key, Map<String, ?> variables) { player.sendMessage(text(key, variables)); }
    public void title(Player player, String titleKey, String subtitleKey, Map<String, ?> variables) {
        player.showTitle(Title.title(text(titleKey, variables), text(subtitleKey, variables),
                Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(3), Duration.ofMillis(700))));
    }
}
