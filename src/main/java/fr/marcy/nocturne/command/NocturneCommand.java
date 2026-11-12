package fr.marcy.nocturne.command;

import fr.marcy.nocturne.gui.AdminMenu;
import fr.marcy.nocturne.gui.ConnectedBotMenu;
import fr.marcy.nocturne.presentation.MessageService;
import fr.marcy.nocturne.simulation.SimulationLab;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/**
 * Handles the main {@code /nocturne} (and alias {@code /lg}) command and tab-completions.
 */
public final class NocturneCommand implements CommandExecutor, TabCompleter {
    private final MessageService messages;
    private final Consumer<Player> adminOpener;
    private final Supplier<ConnectedBotMenu> connectedMenuSupplier;

    public NocturneCommand(MessageService messages, Consumer<Player> adminOpener, Supplier<ConnectedBotMenu> connectedMenuSupplier) {
        this.messages = Objects.requireNonNull(messages);
        this.adminOpener = Objects.requireNonNull(adminOpener);
        this.connectedMenuSupplier = Objects.requireNonNull(connectedMenuSupplier);
    }

    public NocturneCommand(MessageService messages, AdminMenu adminMenu, Supplier<ConnectedBotMenu> connectedMenuSupplier) {
        this(messages, adminMenu::open, connectedMenuSupplier);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Ouvrez /nocturne admin ou /nocturne test depuis Minecraft.");
            return true;
        }
        if (!player.hasPermission(SimulationLab.PERMISSION)) {
            messages.send(player, "admin.denied");
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("admin")) {
            adminOpener.accept(player);
        } else if (args.length == 1 && args[0].equalsIgnoreCase("test")) {
            ConnectedBotMenu menu = connectedMenuSupplier.get();
            if (menu != null) {
                menu.open(player);
            } else {
                player.sendMessage(Component.text("Le lanceur de clients Nocturne est indisponible. Consultez le journal du serveur."));
            }
        } else {
            player.sendMessage(Component.text("Utilisation : /nocturne <admin|test>"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(SimulationLab.PERMISSION) || args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return List.of("admin", "test").stream()
                .filter(name -> name.startsWith(prefix))
                .toList();
    }
}
