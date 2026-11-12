package fr.marcy.nocturne.bootstrap;

import fr.marcy.nocturne.config.ConfigService;
import fr.marcy.nocturne.connected.ConnectedBots;
import fr.marcy.nocturne.connected.preset.ConnectedPresetStore;
import fr.marcy.nocturne.game.GameController;
import fr.marcy.nocturne.gui.AdminMenu;
import fr.marcy.nocturne.gui.ConnectedBotMenu;
import fr.marcy.nocturne.gui.SimulationMenu;
import fr.marcy.nocturne.listener.GameListener;
import fr.marcy.nocturne.persistence.StatsService;
import fr.marcy.nocturne.presentation.MessageService;
import fr.marcy.nocturne.simulation.SimulationLab;
import fr.marcy.nocturne.simulation.preset.PresetStore;
import fr.marcy.nocturne.simulation.report.ReportStore;
import fr.marcy.nocturne.world.ArenaManager;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class NocturnePlugin extends JavaPlugin {
    private ConfigService configuration;
    private GameController controller;
    private SimulationLab laboratory;
    private SimulationMenu simulation;
    private ReportStore reports;
    private ConnectedBots connected;
    private ConnectedBotMenu connectedMenu;
    private boolean configurationLoaded;
    @Override public void onEnable() {
        try {
            configuration = new ConfigService(this); configuration.load(); configurationLoaded = true;
            MessageService messages = new MessageService(this); messages.reload();
            ArenaManager arena = new ArenaManager(this,configuration);
            StatsService stats = new StatsService(this,configuration);
            controller = new GameController(this,configuration,messages,arena,stats);
            AdminMenu admin = new AdminMenu(controller,configuration,arena,messages); controller.admin(admin::open);
            var presetStore = new PresetStore(getDataFolder().toPath(), getLogger());
            reports = new ReportStore(getDataFolder().toPath(), getLogger());
            laboratory = new SimulationLab(this, controller, configuration, messages, reports);
            simulation = new SimulationMenu(this, messages, laboratory, presetStore, reports);
            try {
                connected = new ConnectedBots(this, controller, laboratory::reservesHuman);
                connectedMenu = new ConnectedBotMenu(this, messages,
                        new ConnectedPresetStore(getDataFolder().toPath(), getLogger()), connected, simulation::open);
            } catch (IOException error) {
                getLogger().log(Level.SEVERE, "Liaison locale des clients Nocturne indisponible.", error);
            }
            controller.practicing(() -> laboratory.reservesHuman() || connected != null && connected.active());
            laboratory.reserveLobby(() -> connected != null && connected.active());
            Bukkit.getPluginManager().registerEvents(new GameListener(controller, laboratory::openJournal, player -> {
                laboratory.quit(player);
                simulation.quit(player);
                if (connectedMenu != null) connectedMenu.quit(player);
            }), this);
            var command = getCommand("nocturne");
            if (command == null) throw new IllegalStateException("La commande nocturne est absente de plugin.yml");
            command.setExecutor((sender, cmd, label, args) -> {
                if (!(sender instanceof Player player)) { sender.sendMessage("Ouvrez /nocturne admin ou /nocturne test depuis Minecraft."); return true; }
                if (!player.hasPermission(SimulationLab.PERMISSION)) { messages.send(player, "admin.denied"); return true; }
                if (args.length == 1 && args[0].equalsIgnoreCase("admin")) admin.open(player);
                else if (args.length == 1 && args[0].equalsIgnoreCase("test")) {
                    if (connectedMenu != null) connectedMenu.open(player);
                    else player.sendMessage(Component.text("Le lanceur de clients Nocturne est indisponible. Consultez le journal du serveur."));
                }
                else player.sendMessage(Component.text("Utilisation : /nocturne <admin|test>"));
                return true;
            });
            command.setTabCompleter((sender,cmd,label,args) -> sender.hasPermission(SimulationLab.PERMISSION) && args.length == 1
                    ? List.of("admin", "test").stream().filter(name -> name.startsWith(args[0].toLowerCase(Locale.ROOT))).toList()
                    : List.of());
            boolean interrupted = configuration.config().getBoolean("runtime-session-active",false);
            if (interrupted) getLogger().warning("La précédente session s'est interrompue. Un lobby propre a été recréé ; les statistiques validées sont conservées.");
            configuration.set("runtime-session-active",false); configuration.saveConfig();
            for (Player player : Bukkit.getOnlinePlayers()) controller.join(player);
            getLogger().info("NOCTURNE | LOUP-GAROU — lobby disponible. /nocturne admin pour préparer la soirée.");
        } catch (RuntimeException error) {
            getLogger().severe("Démarrage de Nocturne impossible : " + error.getMessage());
            Bukkit.getPluginManager().disablePlugin(this);
        }
    }
    @Override public void onDisable() {
        if (connectedMenu != null) connectedMenu.close();
        if (connected != null) connected.close();
        if (simulation != null) simulation.close();
        if (laboratory != null) laboratory.close();
        if (reports != null) reports.close();
        if (controller != null) controller.shutdown();
        if (configuration != null) {
            if (configurationLoaded) { configuration.set("runtime-session-active",false); configuration.saveConfig(); }
            configuration.close();
        }
    }
}
