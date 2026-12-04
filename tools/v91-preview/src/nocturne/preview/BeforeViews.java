
package nocturne.preview;

import fr.marcy.nocturne.config.ConfigService;
import fr.marcy.nocturne.game.ActionToken;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GameController;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.gui.GuiMenu;
import fr.marcy.nocturne.gui.PlayerMenu;
import fr.marcy.nocturne.persistence.StatsService;
import fr.marcy.nocturne.presentation.MessageService;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.world.ArenaManager.Landmark;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Uses the unchanged V9 renderer, with a detached game for each private or public example. */
final class BeforeViews {
    private static final List<String> ACTORS = List.of(
            "Agathe", "Alix", "Amaury", "Anselme", "Aubin", "Basile", "Céleste", "Clément",
            "Éloi", "Émilie", "Estelle", "Gaspard", "Héloïse", "Isabeau", "Jehan", "Lina",
            "Maëlle", "Marceau", "Martin", "Ninon", "Odile", "Rosalie", "Théodore", "Ysée");
    private final V91Preview plugin;
    private final GameController controller;
    private final MessageService messages;
    private final Method village;
    private final Method chronicle;
    private final Method targets;

    BeforeViews(V91Preview plugin) {
        this.plugin = plugin;
        var nocturne = (JavaPlugin) Objects.requireNonNull(Bukkit.getPluginManager().getPlugin("Nocturne"));
        messages = new MessageService(nocturne);
        try {
            var field = nocturne.getClass().getDeclaredField("controller");
            field.setAccessible(true);
            controller = (GameController) field.get(nocturne);
            village = method("villageMap", Player.class);
            Class<?> filter = Class.forName(PlayerMenu.class.getName() + "$ChronicleFilter", false,
                    PlayerMenu.class.getClassLoader());
            chronicle = method("publicChronicle", Player.class, GameSession.class, int.class, filter);
            targets = method("targets", Player.class, GameSession.class, ActionToken.class, ActionType.class, List.class);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Le comparateur attend le plugin Nocturne V9 063c813.", error);
        }
    }

    private static Method method(String name, Class<?>... parameters) throws ReflectiveOperationException {
        var method = PlayerMenu.class.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }

    boolean open(Player player, String page) {
        if ("admin".equals(page) || "essai".equals(page) || "diagnostics".equals(page)) {
            if (!player.hasPermission("nocturne.admin")) return false;
            if ("diagnostics".equals(page)) {
                try {
                    var nocturne = Bukkit.getPluginManager().getPlugin("Nocturne");
                    var field = nocturne.getClass().getDeclaredField("simulation");
                    field.setAccessible(true);
                    ((fr.marcy.nocturne.gui.SimulationMenu) field.get(nocturne)).open(player);
                    return true;
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException("Diagnostic V9 indisponible.", error);
                }
            }
            return player.performCommand("nocturne " + ("admin".equals(page) ? "admin" : "test"));
        }

        if (!List.of("journal", "vote", "cibles", "nuit", "spectateur", "chronique", "regles", "plan", "bilan").contains(page)) {
            return false;
        }
        var fixture = new Fixture(player, page);
        var view = new PlayerMenu(fixture);
        try {
            switch (page) {
                case "journal", "spectateur" -> view.open(player);
                case "vote", "nuit" -> view.actions(player);
                case "cibles" -> targets.invoke(view, player, fixture.game, fixture.game.token(), ActionType.VOTE, List.of());
                case "chronique" -> chronicle.invoke(view, player, fixture.game, 0,
                        chronicle.getParameterTypes()[3].getEnumConstants()[0]);
                case "regles" -> view.rules(player);
                case "plan" -> village.invoke(view, player);
                case "bilan" -> view.results(player);
                default -> throw new IllegalStateException(page);
            }
            return true;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Écran V9 indisponible dans le comparateur : " + page, error);
        }
    }

    private final class Fixture implements PlayerMenu.Context {
        private final UUID viewer;
        private final GameSession game = new GameSession(GameRules.acceleratedDefaults(), 91L);
        private final boolean visitor;
        private final ConfigService fixtureConfig;

        Fixture(Player player, String page) {
            viewer = player.getUniqueId();
            visitor = "spectateur".equals(page);
            fixtureConfig = memoryConfig();
            int size = List.of("vote", "cibles").contains(page) ? 24 : 8;
            var cast = new ArrayList<UUID>(size);
            if (!visitor) {
                cast.add(viewer);
                game.join(viewer, "Vous");
            }
            for (int index = 0; cast.size() < size; index++) {
                UUID id = sampleId(index);
                game.join(id, ACTORS.get(index));
                cast.add(id);
            }
            if (List.of("journal", "regles", "plan").contains(page)) return;

            var wolves = List.of(cast.get(1), cast.get(2));
            cast.forEach(id -> game.ready(id, true));
            var composition = Map.of(RoleId.WEREWOLF, 2, RoleId.WITCH, 1, RoleId.VILLAGER, size - 3);
            game.start(composition, Map.of(wolves.get(0), RoleId.WEREWOLF, wolves.get(1), RoleId.WEREWOLF,
                    cast.getFirst(), RoleId.WITCH));
            BooleanSupplier reached = switch (page) {
                case "nuit" -> () -> game.phase() == GamePhase.NIGHT_ACTIONS && game.turn() == NightTurn.WITCH;
                case "bilan" -> () -> game.phase() == GamePhase.GAME_END;
                default -> () -> game.phase() == GamePhase.DAY_VOTE;
            };
            for (int step = 0; step < 700 && !reached.getAsBoolean(); step++) {
                if (("nuit".equals(page) || "bilan".equals(page)) && game.turn() == NightTurn.PACK) {
                    var victim = game.eligibleTargets(wolves.getFirst(), ActionType.PACK_VOTE).stream()
                            .filter(id -> !id.equals(viewer)).findFirst().orElse(null);
                    if (victim != null) {
                        for (UUID wolf : wolves) game.submit(wolf, ActionType.PACK_VOTE, List.of(victim), game.token());
                    }
                }
                tick();
            }
            if (!reached.getAsBoolean()) throw new IllegalStateException("Exemple V9 non atteint : " + page);
        }

        private void tick() {
            game.tick();
            game.drainEvents();
        }

        @Override public GameSession session() { return game; }
        @Override public String phaseName() { return GameController.phaseName(game.phase()); }
        @Override public MessageService messages() { return messages; }
        @Override public ConfigService config() { return fixtureConfig; }
        @Override public boolean current(GameSession expected, ActionToken token) {
            return game == expected && game.token().equals(token) && plugin.allowed(Bukkit.getPlayer(viewer));
        }
        @Override public boolean lobby() { return game.phase() == GamePhase.LOBBY; }
        @Override public boolean packLoaded(Player player) { return controller.packLoaded(player); }
        @Override public boolean submit(Player player, ActionType action, List<UUID> selected, ActionToken token) {
            if (!viewer.equals(player.getUniqueId()) || !current(game, token)) return false;
            boolean accepted = game.submit(viewer, action, selected, token);
            if (accepted) plugin.status(player, "Action simulée dans l’exemple V9.");
            return accepted;
        }
        @Override public void flush() { game.drainEvents(); }
        @Override public boolean genericHead(UUID id) { return true; }
        @Override public StatsService stats() { return controller.stats(); }
        @Override public boolean canVisitPanorama(Player player) { return visitor; }
        @Override public void visitPanorama(Player player) { plugin.status(player, "Le panorama est hors périmètre de la comparaison."); }
        @Override public boolean canExploreVillage(Player player) { return lobby(); }
        @Override public List<Landmark> landmarks() { return controller.arena().landmarks(); }
        @Override public GuiMenu inventory(int size, String title) {
            return new GuiMenu(size, title, () -> plugin.allowed(Bukkit.getPlayer(viewer)));
        }
    }

    private ConfigService memoryConfig() {
        var config = new YamlConfiguration();
        config.set("public-vote", controller.config().bool("public-vote", true));
        config.set("reveal-dead-roles", controller.config().bool("reveal-dead-roles", true));
        try {
            var constructor = ConfigService.class.getDeclaredConstructor(YamlConfiguration.class, YamlConfiguration.class);
            constructor.setAccessible(true);
            return constructor.newInstance(config, new YamlConfiguration());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Configuration fictive V9 indisponible.", error);
        }
    }

    private static UUID sampleId(int index) {
        return UUID.nameUUIDFromBytes(("nocturne-v91-sample-" + index).getBytes(StandardCharsets.UTF_8));
    }
}
