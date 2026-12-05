package fr.marcy.nocturne.bootstrap;

import fr.marcy.nocturne.command.NocturneCommand;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class NocturnePlugin extends JavaPlugin {
    private fr.marcy.nocturne.presentation.LocalResourcePack localPack;
    private ConfigService configuration;
    private MessageService messages;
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
            messages = new MessageService(this);
            ArenaManager arena = new ArenaManager(this,configuration);
            StatsService stats = new StatsService(this,configuration);
            controller = new GameController(this,configuration,messages,arena,stats);
            if ((Boolean.getBoolean("nocturne.localOfflineBots") || Boolean.getBoolean("nocturne.loopbackPack"))
                    && "127.0.0.1".equals(Bukkit.getIp())
                    && configuration.bool("resource-pack.local-test", true)) {
                try {
                    localPack = new fr.marcy.nocturne.presentation.LocalResourcePack(this);
                    controller.localPack(localPack);
                    getLogger().info("Pack local : " + localPack.url());
                } catch (IOException error) {
                    getLogger().log(Level.WARNING, "Pack de test indisponible.", error);
                }
            }
            AdminMenu admin = new AdminMenu(controller,configuration,arena,messages); controller.admin(admin::open);
            var presetStore = new PresetStore(getDataFolder().toPath(), getLogger());
            reports = new ReportStore(getDataFolder().toPath(), getLogger());
            laboratory = new SimulationLab(this, controller, configuration, messages, reports);
            simulation = new SimulationMenu(this, messages, laboratory, presetStore, reports);
            Path bridgeDescriptor = getDataFolder().toPath().resolve("connected-bots-bridge.json");
            if (configuration.connectedBotsEnabled()) {
                try {
                    connected = new ConnectedBots(this, controller, laboratory::reservesHuman);
                    connectedMenu = new ConnectedBotMenu(this, messages,
                            new ConnectedPresetStore(getDataFolder().toPath(), getLogger()), connected, simulation::open);
                } catch (IOException error) {
                    getLogger().log(Level.SEVERE, "Liaison locale des clients Nocturne indisponible.", error);
                }
            } else {
                try {
                    Files.deleteIfExists(bridgeDescriptor);
                } catch (IOException error) {
                    getLogger().log(Level.WARNING, "Suppression impossible de l'ancien fichier connected-bots-bridge.json.", error);
                }
            }
            controller.practicing(() -> laboratory.reservesHuman() || connected != null && connected.active());
            controller.beforeReset(() -> {
                if (connected != null && connected.active()) connected.abortExternal();
            });
            java.util.function.Consumer<Player> cleanupPlayer = player -> {
                laboratory.quit(player);
                simulation.quit(player);
                if (connectedMenu != null) connectedMenu.quit(player);
            };
            controller.leaveListener(cleanupPlayer);
            laboratory.reserveLobby(() -> connected != null && connected.active());
            Bukkit.getPluginManager().registerEvents(new GameListener(controller, laboratory::openJournal, cleanupPlayer), this);
            if (!Bukkit.getOnlineMode() && !"127.0.0.1".equals(Bukkit.getIp())) {
                getLogger().warning("SÉCURITÉ : online-mode=false détecté sans isolation loopback (server-ip=127.0.0.1). Une whitelist ne protège jamais contre l'usurpation de pseudo ou de compte OP en mode hors ligne.");
            }
            var command = getCommand("nocturne");
            if (command == null) throw new IllegalStateException("La commande nocturne est absente de plugin.yml");
            var nocturneCmd = new NocturneCommand(
                    messages,
                    admin::open,
                    () -> connectedMenu,
                    simulation::open,
                    controller::commandJoin,
                    controller::commandLeave,
                    player -> {
                        if (!controller.managed(player.getUniqueId())) messages.send(player, "lobby.not-in-game");
                        else if (!laboratory.openJournal(player)) controller.menu().open(player);
                    },
                    controller.menu()::closeActionDialog);
            command.setExecutor(nocturneCmd);
            command.setTabCompleter(nocturneCmd);
            boolean interrupted = configuration.config().getBoolean("runtime-session-active",false);
            if (interrupted) getLogger().warning("La précédente session s'est interrompue. Un lobby propre a été recréé ; les statistiques validées sont conservées.");
            configuration.set("runtime-session-active",false); configuration.saveConfig();
            for (Player player : Bukkit.getOnlinePlayers()) controller.onPlayerJoin(player);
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
        if (localPack != null) localPack.close();
        if (messages != null) messages.close();
        if (configuration != null) {
            if (configurationLoaded) { configuration.set("runtime-session-active",false); configuration.saveConfig(); }
            configuration.close();
        }
    }
}
