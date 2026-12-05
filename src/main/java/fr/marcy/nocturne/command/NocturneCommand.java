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
import net.kyori.adventure.text.format.NamedTextColor;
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
    private final Consumer<Player> simulationOpener;
    private final Consumer<Player> joinHandler;
    private final Consumer<Player> leaveHandler;
    private final Consumer<Player> journalHandler;
    private final Consumer<Player> closeActionDialog;

    public NocturneCommand(MessageService messages, Consumer<Player> adminOpener, Supplier<ConnectedBotMenu> connectedMenuSupplier) {
        this(messages, adminOpener, connectedMenuSupplier, null, null, null);
    }

    public NocturneCommand(MessageService messages, AdminMenu adminMenu, Supplier<ConnectedBotMenu> connectedMenuSupplier) {
        this(messages, Objects.requireNonNull(adminMenu)::open, connectedMenuSupplier, null, null, null);
    }

    public NocturneCommand(
            MessageService messages,
            AdminMenu adminMenu,
            Supplier<ConnectedBotMenu> connectedMenuSupplier,
            Consumer<Player> simulationOpener,
            Consumer<Player> joinHandler,
            Consumer<Player> leaveHandler) {
        this(messages, Objects.requireNonNull(adminMenu)::open, connectedMenuSupplier, simulationOpener, joinHandler, leaveHandler);
    }

    public NocturneCommand(
            MessageService messages,
            Consumer<Player> adminOpener,
            Supplier<ConnectedBotMenu> connectedMenuSupplier,
            Consumer<Player> simulationOpener,
            Consumer<Player> joinHandler,
            Consumer<Player> leaveHandler) {
        this(messages, adminOpener, connectedMenuSupplier, simulationOpener, joinHandler, leaveHandler, null, player -> {});
    }

    public NocturneCommand(
            MessageService messages,
            Consumer<Player> adminOpener,
            Supplier<ConnectedBotMenu> connectedMenuSupplier,
            Consumer<Player> simulationOpener,
            Consumer<Player> joinHandler,
            Consumer<Player> leaveHandler,
            Consumer<Player> journalHandler,
            Consumer<Player> closeActionDialog) {
        this.messages = Objects.requireNonNull(messages);
        this.adminOpener = Objects.requireNonNull(adminOpener);
        this.connectedMenuSupplier = Objects.requireNonNull(connectedMenuSupplier);
        this.simulationOpener = simulationOpener;
        this.joinHandler = joinHandler;
        this.leaveHandler = leaveHandler;
        this.journalHandler = journalHandler;
        this.closeActionDialog = Objects.requireNonNull(closeActionDialog);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Ouvrez /nocturne depuis Minecraft.");
            return true;
        }
        if (args.length == 1) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "join" -> {
                    if (joinHandler != null) {
                        joinHandler.accept(player);
                    } else {
                        messages.send(player, Component.text("L’entrée manuelle n’est pas disponible."));
                    }
                    return true;
                }
                case "leave" -> {
                    if (leaveHandler != null) {
                        leaveHandler.accept(player);
                    } else {
                        messages.send(player, Component.text("La sortie manuelle n’est pas disponible."));
                    }
                    return true;
                }
                case "journal" -> {
                    if (journalHandler != null) journalHandler.accept(player);
                    else messages.send(player, "lobby.not-in-game");
                    return true;
                }
                case "admin" -> {
                    if (!player.hasPermission(SimulationLab.PERMISSION)) {
                        messages.send(player, "admin.denied");
                        return true;
                    }
                    closeActionDialog.accept(player);
                    adminOpener.accept(player);
                    return true;
                }
                case "test" -> {
                    if (!player.hasPermission(SimulationLab.PERMISSION)) {
                        messages.send(player, "admin.denied");
                        return true;
                    }
                    closeActionDialog.accept(player);
                    ConnectedBotMenu menu = connectedMenuSupplier.get();
                    if (menu != null) {
                        menu.open(player);
                    } else if (simulationOpener != null) {
                        messages.send(player, Component.text(
                                "Pont externe de bots connectés désactivé (connected-bots.enabled: false dans config.yml) — ouverture des diagnostics du moteur.",
                                NamedTextColor.GOLD));
                        simulationOpener.accept(player);
                    } else {
                        messages.send(player, Component.text("Le lanceur de clients Nocturne est indisponible. Consultez le journal du serveur."));
                    }
                    return true;
                }
                default -> { }
            }
        }
        if (player.hasPermission(SimulationLab.PERMISSION)) {
            messages.send(player, Component.text("Utilisation : /nocturne <join|leave|journal|admin|test>"));
        } else {
            messages.send(player, Component.text("Utilisation : /nocturne <join|leave|journal>"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> subcommands = sender.hasPermission(SimulationLab.PERMISSION)
                ? List.of("join", "leave", "journal", "admin", "test")
                : List.of("join", "leave", "journal");
        return subcommands.stream()
                .filter(name -> name.startsWith(prefix))
                .toList();
    }
}
