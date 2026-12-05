package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GameController;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.presentation.TextLayout;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for GUI menu presentation, independence flags, and button controls.
 */
class GuiMenuTest {
    @Test
    void classicRoleStatisticsKeepTheHistoricalTenRolesInOrder() {
        assertEquals(List.of(RoleId.VILLAGER, RoleId.WEREWOLF, RoleId.SEER, RoleId.WITCH,
                RoleId.GUARD, RoleId.HUNTER, RoleId.CUPID, RoleId.RAVEN, RoleId.WHITE_WOLF,
                RoleId.JESTER), PlayerMenu.statRoleIds(RuleProfile.CLASSIC));
    }

    @Test
    void officialRoleStatisticsOnlyOfferPlayableRolesForTheSelectedProfile() {
        var roles = PlayerMenu.statRoleIds(RuleProfile.THIERCELIEUX);
        var registry = new RoleRegistry(RuleProfile.THIERCELIEUX);
        assertFalse(roles.contains(RoleId.JESTER));
        assertTrue(roles.containsAll(List.of(RoleId.ELDER, RoleId.IDIOT, RoleId.SCAPEGOAT)));
        assertTrue(roles.stream().allMatch(registry::playable));
        assertEquals(roles.size(), roles.stream().distinct().count());
    }

    @Test
    void timersKeepTheClassicOrderAndReserveNewRolesForTheOfficialProfile() {
        var classic = List.of("ROLE_REVEAL", "NIGHT_TRANSITION", "CUPID", "GUARD", "SEER", "PACK",
                "WHITE_WOLF", "WITCH", "RAVEN", "DAWN", "MAYOR_ELECTION", "DAY_DISCUSSION",
                "DAY_VOTE", "TIE_BREAK", "HUNTER", "SUCCESSOR", "GAME_END");
        assertEquals(classic, AdminMenu.timerKeys(RuleProfile.CLASSIC));

        var official = AdminMenu.timerKeys(RuleProfile.THIERCELIEUX);
        assertEquals(classic, official.stream()
                .filter(key -> !java.util.Set.of("SCAPEGOAT", "FOX").contains(key)).toList());
        assertEquals(1L, official.stream().filter("SCAPEGOAT"::equals).count());
        assertEquals(1L, official.stream().filter("FOX"::equals).count());
        assertEquals("GAME_END", official.getLast());
    }

    @Test
    void roleHelpKeepsTheClassicCountWithoutLimitingTheOfficialCatalogue() {
        assertEquals("Consulter les dix rôles et leurs pouvoirs.", PlayerMenu.roleHelp(RuleProfile.CLASSIC));
        assertEquals("Consulter les rôles disponibles et leurs pouvoirs.",
                PlayerMenu.roleHelp(RuleProfile.THIERCELIEUX));
    }

    @Test
    void officialAnnouncementsExplainTheIdiotAndKeepAnEmptyBallotNeutral() throws Exception {
        try (var reader = new InputStreamReader(Objects.requireNonNull(
                getClass().getResourceAsStream("/messages_fr.yml")), StandardCharsets.UTF_8)) {
            var messages = YamlConfiguration.loadConfiguration(reader);
            assertEquals("<color:#E8BB77><player> révèle son rôle d’Idiot du Village. Il reste en vie, mais ne vote plus.</color>",
                    messages.getString("events.idiot-revealed"));
            assertEquals("<gray>Aucun joueur ne peut prendre part à ce scrutin.</gray>",
                    messages.getString("events.no-electorate"));
        }
    }

    @Test
    void foxConfirmationNamesEveryLivingTargetWithoutTheirRoles() {
        var game = seatingSession();
        var choice = List.of(new UUID(0, 2));
        assertEquals("Flairer : Aube, Brume, Cèdre.",
                PlayerMenu.confirmationText(game, ActionType.FOX_SNIFF, choice));

        game.participants().get(new UUID(0, 1)).assign(RoleId.WHITE_WOLF);
        game.participants().get(new UUID(0, 2)).assign(RoleId.SEER);
        game.participants().get(new UUID(0, 3)).assign(RoleId.WITCH);
        assertEquals("Flairer : Aube, Brume, Cèdre.",
                PlayerMenu.confirmationText(game, ActionType.FOX_SNIFF, choice));
        assertEquals(List.of(new UUID(0, 2)), choice);
    }

    @Test
    void foxConfirmationListsOnlyDistinctSurvivorsInSmallCircles() {
        var game = seatingSession();
        var choice = List.of(new UUID(0, 2));
        for (int index = 3; index <= 6; index++) {
            game.participants().get(new UUID(0, index)).die();
        }
        assertEquals("Flairer : Aube, Brume.",
                PlayerMenu.confirmationText(game, ActionType.FOX_SNIFF, choice));

        game.participants().get(new UUID(0, 1)).die();
        assertEquals("Flairer : Brume.",
                PlayerMenu.confirmationText(game, ActionType.FOX_SNIFF, choice));
    }

    @Test
    void classicConfirmationsKeepTheirExistingWording() {
        var game = seatingSession();
        assertEquals("Aube et Brume", PlayerMenu.confirmationText(game, ActionType.CUPID,
                List.of(new UUID(0, 1), new UUID(0, 2))));
        assertEquals("Annuler les deux voix du Corbeau en renonçant à votre bulletin.",
                PlayerMenu.confirmationText(game, ActionType.DEFY_RAVEN, List.of()));
        assertEquals("Sauver — avec votre potion de vie.",
                PlayerMenu.confirmationText(game, ActionType.HEAL, List.of()));
    }

    @Test
    void newPrivateCluesHaveRecognizableMarkersWithoutChangingExistingOnes() {
        assertEquals(org.bukkit.Material.SWEET_BERRIES, PlayerMenu.clueIcon("fox-result"));
        assertEquals(org.bukkit.Material.OAK_SAPLING, PlayerMenu.clueIcon("siblings"));
        assertEquals(org.bukkit.Material.ENDER_EYE, PlayerMenu.clueIcon("inspect"));
        assertEquals(org.bukkit.Material.PAPER, PlayerMenu.clueIcon("unknown"));
    }

    @Test
    void foxActionExplainsTheCenterSelectionAndThePrivateResult() {
        assertEquals("Flairer un trio", PlayerMenu.label(ActionType.FOX_SNIFF));
        assertEquals(List.of("Choisissez le centre du trio à flairer.", "Vous seul recevez le résultat."),
                PlayerMenu.actionLore(seatingSession(), ActionType.FOX_SNIFF));
    }

    @Test
    void chronicleFiltersDistinguishAnnouncementsFromEliminationsAndCouncilDecisions() {
        var death = fr.marcy.nocturne.game.GameSession.ChronicleEntry.visible(2, "death.announced",
                java.util.Map.of("player", "Clara", "role", "WITCH"));
        var ballot = fr.marcy.nocturne.game.GameSession.ChronicleEntry.visible(2, "chronicle.vote-result",
                java.util.Map.of("result", "Clara : 5", "voter", "Aubin"));
        var distinction = fr.marcy.nocturne.game.GameSession.ChronicleEntry.visible(2, "events.individual",
                java.util.Map.of("player", "Clara"));
        assertTrue(PlayerMenu.ChronicleFilter.DEATHS.includes(death));
        assertFalse(PlayerMenu.ChronicleFilter.DEATHS.includes(ballot));
        assertTrue(PlayerMenu.ChronicleFilter.COUNCIL.includes(ballot));
        assertFalse(PlayerMenu.ChronicleFilter.COUNCIL.includes(death));
        assertFalse(PlayerMenu.ChronicleFilter.COUNCIL.includes(distinction));
        assertTrue(PlayerMenu.ChronicleFilter.ALL.includes(distinction));
        assertEquals(java.util.Set.of("player"), death.values().keySet());
        assertEquals(java.util.Set.of("result"), ballot.values().keySet());
    }


    @Test
    void testGuiMenuWrapLines() {
        String longText = "Vous avez une potion de vie et une potion de mort pour toute la partie. " +
                "Vous pouvez sauver la victime de la meute et empoisonner une autre personne pendant la même nuit.";
        var wrapped = GuiMenu.loreComponents(List.of(longText));
        assertFalse(wrapped.isEmpty());
        assertTrue(wrapped.size() > 1);
        for (var line : wrapped) {
            assertTrue(TextLayout.width(line) <= TextLayout.LORE, "Line exceeds max width: " + line);
        }
    }

    @Test
    void testAdminMenuAndValiditySupplierAreIndependent() throws Exception {
        withMockServer(() -> {
            AtomicBoolean permitted = new AtomicBoolean(true);
            Player adminPlayer = playerProxy(permitted);
            AdminMenu admin = new AdminMenu(null, null, null, null);

            GuiMenu playerMenu = new GuiMenu(27, "Journal de Nocturne");
            assertFalse(playerMenu.independent());

            GuiMenu adminMenu = admin.createMenu(adminPlayer, "NOCTURNE | Administration");
            assertTrue(adminMenu.independent());

            AtomicInteger clicks = new AtomicInteger();
            adminMenu.button(10, (ItemStack) null, event -> clicks.incrementAndGet());
            InventoryClickEvent click = clickEvent(adminMenu, adminPlayer, 10);

            Runnable deferred = adminMenu.deferredClick(click);
            assertNotNull(deferred);
            deferred.run();
            assertEquals(1, clicks.get());

            GuiMenu guarded = new GuiMenu(54, "Confirmation", permitted::get);
            assertTrue(guarded.independent());
            guarded.button(12, (ItemStack) null, event -> clicks.incrementAndGet());
            permitted.set(false);
            Runnable blocked = guarded.deferredClick(clickEvent(guarded, adminPlayer, 12));
            assertNotNull(blocked);
            blocked.run();
            assertEquals(1, clicks.get());
        });
    }

    @Test
    void testBotControlsAndDeferredClicks() throws Exception {
        withMockServer(() -> {
            Player player = playerProxy(new AtomicBoolean(false));
            GuiMenu menu = new GuiMenu(27, "Votre tour").botView("actions");
            assertEquals("actions", menu.botView());
            assertThrows(IllegalArgumentException.class, () -> menu.botControl("ready", 14));

            AtomicInteger count = new AtomicInteger();
            menu.button(14, (ItemStack) null, event -> count.incrementAndGet()).botControl("ready", 14);
            assertEquals(14, menu.botSlot("ready"));
            assertNull(menu.botSlot("unknown"));

            assertNull(menu.deferredClick(clickEvent(menu, player, -1)));
            assertNull(menu.deferredClick(clickEvent(menu, player, 27)));
            assertNull(menu.deferredClick(clickEvent(menu, player, 10)));

            Runnable action = menu.deferredClick(clickEvent(menu, player, 14));
            assertNotNull(action);
            action.run();
            assertEquals(1, count.get());

            menu.clear(14);
            assertNull(menu.deferredClick(clickEvent(menu, player, 14)));
        });
    }

    @Test
    void testPhaseNamesAndActionLabelsCoverAllValues() {
        for (GamePhase phase : GamePhase.values()) {
            assertFalse(GameController.phaseName(phase).isBlank());
        }
        for (ActionType action : ActionType.values()) {
            assertFalse(PlayerMenu.label(action).isBlank());
            assertNotNull(PlayerMenu.icon(action));
        }
        assertEquals("Victoire du Village", GameController.outcomeName("VILLAGE"));
        assertEquals("Victoire de la meute", GameController.outcomeName("WOLVES"));
        assertEquals("Égalité", GameController.outcomeName("DRAW"));
    }

    @Test
    void journalOnlyShowsPotionsForTheWitchAndRemembersTheLover() {
        GameSession session = new GameSession(GameRules.defaults(), 18L);
        UUID actor = UUID.randomUUID(), partner = UUID.randomUUID();
        session.join(actor, "Aube");
        session.join(partner, "Minuit");
        var player = session.participants().get(actor);
        player.assign(RoleId.VILLAGER);
        player.link(partner);
        assertEquals(List.of("Votre rôle", "Vous êtes vivant.", "Votre partenaire : Minuit"),
                PlayerMenu.roleLore(session, player, "Votre rôle"));

        player.assign(RoleId.WITCH);
        player.consumeLife();
        var lore = PlayerMenu.roleLore(session, player, "Votre rôle");
        assertTrue(lore.contains("Potion de vie : épuisée"));
        assertTrue(lore.contains("Potion de mort : disponible"));
    }

    @Test
    void theJournalListsPackNamesOnlyForWolvesAndOmitsTheWhiteWolfsIdentity() {
        GameSession game = new GameSession(GameRules.defaults(), 8L);
        UUID ordinary = new UUID(0, 1), white = new UUID(0, 2), outsider = new UUID(0, 3);
        game.join(ordinary, "Astre");
        game.join(white, "Neige");
        game.join(outsider, "Lanterne");
        var participants = game.participants();
        participants.get(ordinary).assign(RoleId.WEREWOLF);
        participants.get(white).assign(RoleId.WHITE_WOLF);
        participants.get(outsider).assign(RoleId.SEER);
        assertEquals(List.of("Vous êtes vivant.", "Votre meute : Neige"),
                PlayerMenu.roleLore(game, participants.get(ordinary), "Description").subList(1, 3));
        assertEquals(List.of("Description", "Vous êtes vivant."),
                PlayerMenu.roleLore(game, participants.get(outsider), "Description"));
    }

    @Test
    void journalTimerIsPrivateAtNightAndPublicAtTheElection() {
        GameSession game = new GameSession(GameRules.acceleratedDefaults(), 12L);
        UUID wolf = new UUID(0, 1), villager = new UUID(0, 2);
        for (int i = 1; i <= 6; i++) {
            UUID id = new UUID(0, i);
            game.join(id, "Habitant " + i);
            game.ready(id, true);
        }
        game.start(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5), Map.of(wolf, RoleId.WEREWOLF));
        game.tick();
        var waiting = PlayerMenu.statusLore(game, villager, "La nuit tombe");
        game.tick();
        assertEquals(GamePhase.NIGHT_ACTIONS, game.phase());
        assertEquals(waiting, PlayerMenu.statusLore(game, villager, "Pouvoirs nocturnes"));
        assertTrue(PlayerMenu.statusLore(game, wolf, "Pouvoirs nocturnes").stream()
                .anyMatch(text -> text.startsWith("Temps restant")));
        game.pause();
        assertFalse(PlayerMenu.statusLore(game, wolf, "Partie en pause").stream()
                .anyMatch(text -> text.startsWith("Temps restant")));
        game.resume();
        for (int tick = 0; tick < 10 && game.phase() != GamePhase.MAYOR_ELECTION; tick++) game.tick();
        assertEquals(GamePhase.MAYOR_ELECTION, game.phase());
        assertTrue(PlayerMenu.statusLore(game, villager, "Élection du Capitaine").stream()
                .anyMatch(text -> text.startsWith("Temps restant")));
    }

    @Test
    void villageRosterKeepsRustDeathsHiddenUntilDawnWhileOwnRightsUseTheRealStatus() {
        var game = new GameSession(GameRules.acceleratedDefaults()
                .withRuleProfile(RuleProfile.THIERCELIEUX), 9041L);
        UUID knight = new UUID(0, 5), rustedWolf = new UUID(0, 2), otherWolf = new UUID(0, 8);
        for (int seat = 1; seat <= 10; seat++) {
            UUID id = new UUID(0, seat);
            game.join(id, "Habitant " + seat);
            game.ready(id, true);
        }
        game.start(Map.of(RoleId.RUSTY_SWORD_KNIGHT, 1, RoleId.WEREWOLF, 2, RoleId.VILLAGER, 7),
                Map.of(knight, RoleId.RUSTY_SWORD_KNIGHT,
                        rustedWolf, RoleId.WEREWOLF, otherWolf, RoleId.WEREWOLF));
        for (int tick = 0; tick < 300
                && !(game.phase() == GamePhase.NIGHT_ACTIONS && game.turn() == NightTurn.PACK); tick++) {
            game.tick();
        }
        assertEquals(GamePhase.NIGHT_ACTIONS, game.phase());
        assertEquals(NightTurn.PACK, game.turn());
        for (UUID wolf : List.of(rustedWolf, otherWolf)) {
            assertTrue(game.submit(wolf, ActionType.PACK_VOTE, List.of(knight), game.token()));
        }
        for (int tick = 0; tick < 300
                && !(game.night() == 2 && game.phase() == GamePhase.NIGHT_TRANSITION); tick++) {
            game.tick();
        }
        assertEquals(2, game.night());
        assertEquals(GamePhase.NIGHT_TRANSITION, game.phase());
        var participant = game.participants().get(rustedWolf);
        assertFalse(participant.alive());
        assertEquals("Vivant", PlayerMenu.participantStatus(game, participant, false));
        assertEquals("Vous êtes spectateur.", PlayerMenu.roleLore(game, participant, "Votre rôle").get(1));
        assertTrue(game.availableActions(rustedWolf).isEmpty());

        for (int tick = 0; tick < 300
                && !(game.night() == 2 && game.phase() == GamePhase.DAWN); tick++) {
            game.tick();
        }
        assertEquals(2, game.night());
        assertEquals(GamePhase.DAWN, game.phase());
        assertEquals("Spectateur", PlayerMenu.participantStatus(game, participant, false));
    }

    private static GameSession seatingSession() {
        var game = new GameSession(GameRules.defaults().withRuleProfile(RuleProfile.THIERCELIEUX), 23L);
        var names = List.of("Aube", "Brume", "Cèdre", "Dune", "Écume", "Flamme");
        for (int index = 0; index < names.size(); index++) {
            UUID id = new UUID(0, index + 1);
            game.join(id, names.get(index));
            game.ready(id, true);
        }
        game.start(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5),
                Map.of(new UUID(0, 1), RoleId.WEREWOLF));
        return game;
    }

    private static void withMockServer(Runnable test) throws Exception {
        Field serverField = Bukkit.class.getDeclaredField("server");
        serverField.setAccessible(true);
        Object previous = serverField.get(null);
        try {
            serverField.set(null, serverProxy());
            test.run();
        } finally {
            serverField.set(null, previous);
        }
    }

    private static Server serverProxy() {
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
            return switch (method.getName()) {
                case "createInventory" -> inventoryProxy((InventoryHolder) args[0], (int) args[1]);
                case "getLogger" -> Logger.getAnonymousLogger();
                default -> defaultReturn(method.getReturnType());
            };
        };
        return (Server) Proxy.newProxyInstance(Server.class.getClassLoader(), new Class<?>[]{Server.class}, handler);
    }

    private static Inventory inventoryProxy(InventoryHolder holder, int size) {
        ItemStack[] items = new ItemStack[size];
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
            return switch (method.getName()) {
                case "getSize" -> size;
                case "getHolder" -> holder;
                case "setItem" -> { items[(int) args[0]] = (ItemStack) args[1]; yield null; }
                case "getItem" -> items[(int) args[0]];
                case "clear" -> {
                    if (args != null && args.length == 1) items[(int) args[0]] = null;
                    else java.util.Arrays.fill(items, null);
                    yield null;
                }
                default -> defaultReturn(method.getReturnType());
            };
        };
        return (Inventory) Proxy.newProxyInstance(Inventory.class.getClassLoader(), new Class<?>[]{Inventory.class}, handler);
    }

    private static Player playerProxy(AtomicBoolean adminPermission) {
        UUID id = UUID.randomUUID();
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
            return switch (method.getName()) {
                case "hasPermission" -> "nocturne.admin".equals(args[0]) && adminPermission.get();
                case "getUniqueId" -> id;
                case "getName" -> "AdminTester";
                default -> defaultReturn(method.getReturnType());
            };
        };
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class}, handler);
    }

    private static InventoryClickEvent clickEvent(GuiMenu menu, Player player, int rawSlot) {
        InvocationHandler viewHandler = (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
            return switch (method.getName()) {
                case "getTopInventory" -> menu.getInventory();
                case "getPlayer" -> player;
                case "convertSlot" -> args[0];
                case "getType" -> InventoryType.CHEST;
                default -> defaultReturn(method.getReturnType());
            };
        };
        InventoryView view = (InventoryView) Proxy.newProxyInstance(
                InventoryView.class.getClassLoader(), new Class<?>[]{InventoryView.class}, viewHandler);
        return new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER, rawSlot, ClickType.LEFT, InventoryAction.PICKUP_ALL);
    }

    private static Object objectMethod(Object proxy, String name, Object[] args) {
        return switch (name) {
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> proxy.getClass().getName() + "@" + Integer.toHexString(System.identityHashCode(proxy));
            default -> null;
        };
    }

    private static Object defaultReturn(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        if (type == double.class) return 0d;
        if (type == char.class) return '\0';
        return null;
    }
}
