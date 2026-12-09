package fr.marcy.nocturne.gui;

import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.ActionToken;
import fr.marcy.nocturne.game.GameController;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.game.RuleProfile;
import fr.marcy.nocturne.game.village.VillageBuilding;
import fr.marcy.nocturne.presentation.PhaseStatus;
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
    void classicCompositionAndAlmanacKeepTheHistoricalTenRolesDespiteTheVillageFlag() {
        var expected = List.of(RoleId.VILLAGER, RoleId.WEREWOLF, RoleId.SEER, RoleId.WITCH,
                RoleId.GUARD, RoleId.HUNTER, RoleId.CUPID, RoleId.RAVEN, RoleId.WHITE_WOLF,
                RoleId.JESTER);
        for (boolean village : List.of(false, true)) {
            assertEquals(List.of(expected), AdminMenu.compositionRolePages(RuleProfile.CLASSIC, village));
            assertEquals(expected, PlayerMenu.almanacRoleIds(GameRules.defaults().withVillageModule(village)));
        }
    }

    @Test
    void officialCompositionPagesCoverEveryPlayableRoleOnceWithoutUsingTheControlRows() {
        var reservedSlots = java.util.Set.of(22, 27, 28, 29, 30, 31, 32, 33, 34, 35, 45, 47, 51, 53);
        for (boolean village : List.of(false, true)) {
            var expected = new RoleRegistry(RuleProfile.THIERCELIEUX, village).all().stream()
                    .map(role -> role.id()).toList();
            var pages = AdminMenu.compositionRolePages(RuleProfile.THIERCELIEUX, village);
            var actual = pages.stream().flatMap(List::stream).toList();
            assertTrue(pages.size() > 1, "Les rôles officiels doivent rester accessibles sur plusieurs pages.");
            assertEquals(expected, actual, "Aucune carte ne doit disparaître pendant la pagination.");
            assertEquals(actual.size(), actual.stream().distinct().count());
            for (var page : pages) {
                assertFalse(page.isEmpty());
                assertTrue(page.size() <= 21, "Les cartes restent avant le récapitulatif et les présélections.");
                for (int slot = 0; slot < page.size(); slot++) {
                    assertFalse(reservedSlots.contains(slot), "Une commande masquerait " + page.get(slot));
                }
            }
        }
    }

    @Test
    void officialMenusOfferTheRavenAndPyromaniacOnlyWhenTheVillageModuleIsEnabled() {
        var ordinaryRules = GameRules.defaults().withRuleProfile(RuleProfile.THIERCELIEUX);
        var villageRules = ordinaryRules.withVillageModule(true);
        var ordinaryComposition = AdminMenu.compositionRolePages(RuleProfile.THIERCELIEUX, false).stream()
                .flatMap(List::stream).toList();
        var villageComposition = AdminMenu.compositionRolePages(RuleProfile.THIERCELIEUX, true).stream()
                .flatMap(List::stream).toList();
        var ordinaryAlmanac = PlayerMenu.almanacRoleIds(ordinaryRules);
        var villageAlmanac = PlayerMenu.almanacRoleIds(villageRules);
        assertEquals(ordinaryComposition, ordinaryAlmanac);
        assertEquals(villageComposition, villageAlmanac);
        for (RoleId role : List.of(RoleId.RAVEN, RoleId.PYROMANIAC)) {
            assertFalse(ordinaryComposition.contains(role), role.name());
            assertTrue(villageComposition.contains(role), role.name());
        }
        assertEquals(java.util.Set.of(RoleId.RAVEN, RoleId.PYROMANIAC), villageComposition.stream()
                .filter(role -> !ordinaryComposition.contains(role)).collect(java.util.stream.Collectors.toSet()));
        assertEquals(ordinaryComposition, villageComposition.stream()
                .filter(role -> role != RoleId.RAVEN && role != RoleId.PYROMANIAC).toList());
    }

    @Test
    void officialCompositionAndAlmanacExcludeLockedCardsAndTheClassicJester() {
        for (boolean village : List.of(false, true)) {
            var composition = AdminMenu.compositionRolePages(RuleProfile.THIERCELIEUX, village).stream()
                    .flatMap(List::stream).toList();
            var almanac = PlayerMenu.almanacRoleIds(GameRules.defaults()
                    .withRuleProfile(RuleProfile.THIERCELIEUX).withVillageModule(village));
            for (var menu : List.of(composition, almanac)) {
                assertFalse(menu.contains(RoleId.LITTLE_GIRL), "D06 reste verrouillé avant sa recette humaine.");
                assertFalse(menu.contains(RoleId.GYPSY), "La Gitane exige l’activation des variantes Nocturne.");
                assertFalse(menu.contains(RoleId.JESTER), "Le Bouffon original appartient au Classique.");
            }
        }
    }

    @Test
    void lateCatalogueCardsRemainSelectableAfterTheFirstCompositionPage() {
        var tailRoles = List.of(RoleId.DEVOTED_SERVANT, RoleId.COMEDIAN, RoleId.WILD_CHILD,
                RoleId.WOLF_DOG, RoleId.ANGEL, RoleId.ABOMINABLE_SECTARIAN, RoleId.COLOSSUS,
                RoleId.SAVANT_MONKEY, RoleId.PUPPET_MASTER, RoleId.POWERFUL_WOLF_MOTHER);
        for (boolean village : List.of(false, true)) {
            var pages = AdminMenu.compositionRolePages(RuleProfile.THIERCELIEUX, village);
            for (RoleId role : tailRoles) {
                var containingPages = pages.stream().filter(page -> page.contains(role)).toList();
                assertEquals(1, containingPages.size(), "Carte absente ou dupliquée : " + role);
                int slot = containingPages.getFirst().indexOf(role);
                assertTrue(slot >= 0 && slot < 21, "Carte masquée par les contrôles : " + role);
                assertFalse(pages.getFirst().contains(role), "La fin du catalogue doit atteindre une autre page.");
            }
            assertEquals(RoleId.POWERFUL_WOLF_MOTHER, pages.getLast().getLast());
        }
    }

    @Test
    void classicRoleStatisticsKeepTheHistoricalTenRolesInOrder() {
        assertEquals(List.of(RoleId.VILLAGER, RoleId.WEREWOLF, RoleId.SEER, RoleId.WITCH,
                RoleId.GUARD, RoleId.HUNTER, RoleId.CUPID, RoleId.RAVEN, RoleId.WHITE_WOLF,
                RoleId.JESTER), PlayerMenu.statRoleIds(RuleProfile.CLASSIC));
    }

    @Test
    void officialRoleStatisticsIncludePlayableVillageCardsEvenWhenTheCurrentModuleIsDisabled() {
        var roles = PlayerMenu.statRoleIds(RuleProfile.THIERCELIEUX);
        var registry = new RoleRegistry(RuleProfile.THIERCELIEUX, true);
        assertFalse(roles.contains(RoleId.JESTER));
        assertTrue(roles.containsAll(List.of(RoleId.ELDER, RoleId.IDIOT, RoleId.SCAPEGOAT,
                RoleId.RAVEN, RoleId.PYROMANIAC)));
        assertTrue(roles.stream().allMatch(registry::playable));
        assertEquals(registry.all().stream().map(role -> role.id()).toList(), roles);
        assertEquals(roles.size(), roles.stream().distinct().count());
    }

    @Test
    void timersKeepTheClassicOrderAndReserveNewRolesForTheOfficialProfile() {
        var classic = List.of("ROLE_REVEAL", "NIGHT_TRANSITION", "CUPID", "GUARD", "SEER", "PACK",
                "WHITE_WOLF", "WITCH", "RAVEN", "DAWN", "MAYOR_ELECTION", "DAY_DISCUSSION",
                "DAY_VOTE", "TIE_BREAK", "HUNTER", "SUCCESSOR", "GAME_END");
        assertEquals(classic, AdminMenu.timerKeys(RuleProfile.CLASSIC));

        var official = AdminMenu.timerKeys(RuleProfile.THIERCELIEUX);
        var additions = java.util.Set.of("THIEF", "COMEDIAN", "WOLF_DOG", "WILD_CHILD", "FOX",
                "BIG_BAD_WOLF", "INFECTED_WOLF", "FLUTE_PLAYER", "SCAPEGOAT", "SERVANT",
                "SAVANT_MONKEY", "POWERFUL_WOLF_MOTHER", "COLOSSUS", "BAKER", "PYROMANIAC", "VILLAGE_VERDICT", "GYPSY");
        assertEquals(classic, official.stream()
                .filter(key -> !additions.contains(key)).toList());
        for (String key : additions) assertEquals(1L, official.stream().filter(key::equals).count(), key);
        assertTrue(official.size() < 45, "Les durées doivent laisser les commandes de navigation libres.");
        assertEquals(34, official.size());
        assertEquals(official.indexOf("COMEDIAN") + 1, official.indexOf("SAVANT_MONKEY"));
        assertTrue(official.indexOf("POWERFUL_WOLF_MOTHER") < official.indexOf("WITCH"));
        assertEquals(official.indexOf("WITCH") + 1, official.indexOf("COLOSSUS"));
        assertEquals("GAME_END", official.getLast());
    }

    @Test
    void everyOfficialTimerUsesAnExistingEngineDefaultAndItsOwnReadableLabel() {
        var keys = AdminMenu.timerKeys(RuleProfile.THIERCELIEUX);
        assertEquals(GameRules.defaults().timers().keySet(),
                keys.stream().map(AdminMenu::timerConfigKey).collect(java.util.stream.Collectors.toSet()));
        assertEquals("shoot", AdminMenu.timerConfigKey("HUNTER"));
        assertEquals("Infection", AdminMenu.timerLabel("INFECTED_WOLF"));
        assertEquals("Joueur de Flûte", AdminMenu.timerLabel("FLUTE_PLAYER"));
        assertEquals("Singe Savant", AdminMenu.timerLabel("SAVANT_MONKEY"));
        assertEquals("Puissante Mère des Loups", AdminMenu.timerLabel("POWERFUL_WOLF_MOTHER"));
        assertEquals("Colosse", AdminMenu.timerLabel("COLOSSUS"));
        assertEquals("Gitane (variante Nocturne)", AdminMenu.timerLabel("GYPSY"));
        assertEquals("Boulanger", AdminMenu.timerLabel("BAKER"));
        assertEquals("Pyromane", AdminMenu.timerLabel("PYROMANIAC"));
        assertEquals("Grâce du Châtelain", AdminMenu.timerLabel("VILLAGE_VERDICT"));
        for (String key : keys) {
            assertFalse(AdminMenu.timerLabel(key).isBlank(), key);
            assertTrue(GameRules.defaults().duration(AdminMenu.timerConfigKey(key)) > 0, key);
        }
    }

    @Test
    void changingSimulationTimersPreservesTheSelectedProfileAndAllRuleFlags() {
        var rules = new GameRules(Map.of("day-vote", 2), 8, 9, true, true, true, true, true,
                RuleProfile.THIERCELIEUX, true);
        for (var timers : List.of(Map.of("day-vote", 3), GameRules.defaults().timers(),
                fr.marcy.nocturne.simulation.preset.SimulationPreset.minimalRules().timers())) {
            var changed = SimulationMenu.withTimers(rules, timers);
            assertEquals(8, changed.minimumPlayers());
            assertEquals(9, changed.reconnectGraceSeconds());
            assertTrue(changed.accelerated());
            assertTrue(changed.devMode());
            assertTrue(changed.nightTactics());
            assertTrue(changed.tribunal());
            assertTrue(changed.councilEvents());
            assertEquals(RuleProfile.THIERCELIEUX, changed.ruleProfile());
            assertTrue(changed.villageModule());
        }
    }

    @Test
    void villageActionsHaveReadableWarningsAndTheVerdictKeepsAPublicCountdown() {
        var game = seatingSession();
        assertEquals("Ne retirer aucune voix aujourd’hui.", PlayerMenu.confirmationText(game, ActionType.TEACH, List.of()));
        assertTrue(PlayerMenu.actionLore(game, ActionType.SHAVE).stream().anyMatch(text -> text.contains("mourrez")));
        assertTrue(PlayerMenu.confirmationText(game, ActionType.SHAVE, List.of(new UUID(0, 2))).contains("mourrez"));
        assertEquals("Accepter le logement", PlayerMenu.label(ActionType.ACCEPT_HOUSING));
        assertTrue(PhaseStatus.publicCountdown(GamePhase.VILLAGE_VERDICT));
        assertFalse(PhaseStatus.privateWindow(GamePhase.VILLAGE_VERDICT));
    }

    @Test
    void actionSlotsKeepSeveralDayPowersInsideTheMainRow() {
        assertEquals(13, PlayerMenu.actionSlot(0, 1, false));
        assertEquals(11, PlayerMenu.actionSlot(0, 2, false));
        assertEquals(15, PlayerMenu.actionSlot(1, 2, false));
        assertEquals(List.of(9, 10, 11, 12, 13, 14, 15, 16, 17),
                java.util.stream.IntStream.range(0, 9).mapToObj(index -> PlayerMenu.actionSlot(index, 9, false)).toList());
    }

    @Test
    void teacherConfirmationAcceptsZeroToTwoEligibleResidentsAndRejectsStaleOrVagabondChoices() {
        UUID teacher = new UUID(0, 1), first = new UUID(0, 2), second = new UUID(0, 3), vagabond = new UUID(0, 6);
        var game = villageDay(Map.of(teacher, VillageBuilding.TEACHER,
                first, VillageBuilding.FARM_1, second, VillageBuilding.FARM_2));
        ActionToken token = game.token();
        assertTrue(PlayerMenu.selectionAvailable(game, teacher, ActionType.TEACH, List.of(), token));
        assertTrue(PlayerMenu.selectionAvailable(game, teacher, ActionType.TEACH, List.of(first), token));
        assertTrue(PlayerMenu.selectionAvailable(game, teacher, ActionType.TEACH, List.of(first, second), token));
        assertFalse(PlayerMenu.selectionAvailable(game, teacher, ActionType.TEACH, List.of(first, first), token));
        assertFalse(PlayerMenu.selectionAvailable(game, teacher, ActionType.TEACH, List.of(vagabond), token));
        assertFalse(PlayerMenu.selectionAvailable(game, teacher, ActionType.TEACH, List.of(first),
                new ActionToken(token.sessionId(), token.revision() + 1)));
        game.disconnect(teacher);
        assertFalse(PlayerMenu.selectionAvailable(game, teacher, ActionType.TEACH, List.of(), token));
    }

    @Test
    void housingConfirmationRequiresAVacantBuildingAndTheChosenVagabond() {
        UUID bailiff = new UUID(0, 1), resident = new UUID(0, 2), vagabond = new UUID(0, 6);
        var game = villageDay(Map.of(bailiff, VillageBuilding.BAILIFF, resident, VillageBuilding.FARM_1));
        ActionToken token = game.token();
        assertTrue(PlayerMenu.buildingSelectionAvailable(game, bailiff, ActionType.OFFER_HOUSING,
                VillageBuilding.BARBER, vagabond, token));
        assertFalse(PlayerMenu.buildingSelectionAvailable(game, bailiff, ActionType.OFFER_HOUSING,
                VillageBuilding.FARM_1, vagabond, token));
        assertFalse(PlayerMenu.buildingSelectionAvailable(game, bailiff, ActionType.OFFER_HOUSING,
                VillageBuilding.BARBER, resident, token));
        assertFalse(PlayerMenu.buildingSelectionAvailable(game, bailiff, ActionType.OFFER_HOUSING,
                VillageBuilding.BARBER, null, token));
        assertFalse(PlayerMenu.selectionAvailable(game, bailiff, ActionType.OFFER_HOUSING, List.of(vagabond), token));
        assertFalse(PlayerMenu.buildingSelectionAvailable(game, bailiff, ActionType.OFFER_HOUSING,
                VillageBuilding.BARBER, vagabond, new ActionToken(token.sessionId(), token.revision() + 1)));
    }

    private static GameSession villageDay(Map<UUID, VillageBuilding> homes) {
        var game = new GameSession(GameRules.acceleratedDefaults().withRuleProfile(RuleProfile.THIERCELIEUX)
                .withVillageModule(true), 53L);
        var fixed = new java.util.LinkedHashMap<UUID, RoleId>();
        for (int index = 1; index <= 6; index++) {
            UUID id = new UUID(0, index);
            assertTrue(game.join(id, "Habitant " + index));
            assertTrue(game.ready(id, true));
            fixed.put(id, index == 2 ? RoleId.WEREWOLF : RoleId.VILLAGER);
        }
        game.start(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5), fixed, homes);
        for (int tick = 0; tick < 300 && game.phase() != GamePhase.DAY_DISCUSSION; tick++) game.tick();
        assertEquals(GamePhase.DAY_DISCUSSION, game.phase());
        return game;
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
    void conversionAndBlindPowersExplainTheirConsequencesWithoutNamingASecretVictim() {
        var game = seatingSession();
        assertEquals("Rejoindre définitivement le camp de la meute.",
                PlayerMenu.confirmationText(game, ActionType.WOLF_JOIN, List.of()));
        assertEquals("Rester définitivement dans le camp du Village.",
                PlayerMenu.confirmationText(game, ActionType.WOLF_STAY, List.of()));
        assertEquals("Employer votre unique infection à la place de la morsure de la meute.",
                PlayerMenu.confirmationText(game, ActionType.INFECT, List.of()));
        assertEquals("Vous révéler et prendre la carte cachée du condamné avant sa révélation.",
                PlayerMenu.confirmationText(game, ActionType.SERVE, List.of()));
        assertEquals(List.of("Remplacez la morsure de la meute par une infection.", "Ce pouvoir ne sert qu’une fois."),
                PlayerMenu.actionLore(game, ActionType.INFECT));
        assertEquals(List.of("Prenez la carte cachée du condamné.", "Vous découvrez votre nouvelle carte après ce choix."),
                PlayerMenu.actionLore(game, ActionType.SERVE));
        assertEquals(List.of("Si votre modèle disparaît, vous rejoindrez la meute."),
                PlayerMenu.actionLore(game, ActionType.MODEL));
    }

    @Test
    void solitaryPowersConfirmTheSelectedNamesAndKeepTheSecondBallotButtonNeutral() {
        var game = seatingSession();
        UUID first = new UUID(0, 2), second = new UUID(0, 3);
        assertEquals("Dévorer Brume lors de votre seconde attaque.",
                PlayerMenu.confirmationText(game, ActionType.BIG_BAD_WOLF, List.of(first)));
        assertEquals("Charmer Brume.", PlayerMenu.confirmationText(game, ActionType.CHARM, List.of(first)));
        assertEquals("Charmer Brume et Cèdre.",
                PlayerMenu.confirmationText(game, ActionType.CHARM, List.of(first, second)));
        assertEquals(List.of("Choisissez une ou deux nouvelles personnes à charmer.", "Elles conservent leurs pouvoirs."),
                PlayerMenu.actionLore(game, ActionType.CHARM));
        assertEquals("Prévoir un second vote", PlayerMenu.label(ActionType.SECOND_VOTE));
        assertEquals("Prévoir un second scrutin après les suites du premier verdict.",
                PlayerMenu.confirmationText(game, ActionType.SECOND_VOTE, List.of()));
        assertEquals(org.bukkit.Material.PAPER, PlayerMenu.icon(ActionType.SECOND_VOTE));
        assertEquals(org.bukkit.Material.IRON_AXE, PlayerMenu.icon(ActionType.BIG_BAD_WOLF));
        assertEquals(org.bukkit.Material.NOTE_BLOCK, PlayerMenu.icon(ActionType.CHARM));
    }

    @Test
    void charmConfirmationAcceptsOneOrTwoCurrentTargetsAndRejectsStaleOrForeignChoices() {
        var game = officialActionSession(RoleId.FLUTE_PLAYER, ActionType.CHARM);
        UUID actor = new UUID(0, 1), first = new UUID(0, 3), second = new UUID(0, 4), third = new UUID(0, 5);
        ActionToken token = game.token();
        assertTrue(PlayerMenu.selectionAvailable(game, actor, ActionType.CHARM, List.of(first), token));
        assertTrue(PlayerMenu.selectionAvailable(game, actor, ActionType.CHARM, List.of(first, second), token));
        assertFalse(PlayerMenu.selectionAvailable(game, actor, ActionType.CHARM, List.of(), token));
        assertFalse(PlayerMenu.selectionAvailable(game, actor, ActionType.CHARM, List.of(first, second, third), token));
        assertFalse(PlayerMenu.selectionAvailable(game, actor, ActionType.CHARM, List.of(first, first), token));
        assertFalse(PlayerMenu.selectionAvailable(game, actor, ActionType.CHARM, List.of(actor), token));
        assertFalse(PlayerMenu.selectionAvailable(game, actor, ActionType.CHARM, List.of(new UUID(0, 99)), token));
        assertFalse(PlayerMenu.selectionAvailable(game, first, ActionType.CHARM, List.of(second), token));
        assertFalse(PlayerMenu.selectionAvailable(game, actor, ActionType.CHARM, List.of(first),
                new ActionToken(UUID.randomUUID(), token.revision())));
        assertFalse(PlayerMenu.selectionAvailable(game, actor, ActionType.CHARM, List.of(first),
                new ActionToken(token.sessionId(), token.revision() - 1)));
        game.participants().get(first).die();
        assertFalse(PlayerMenu.selectionAvailable(game, actor, ActionType.CHARM, List.of(first), token));
        assertTrue(PlayerMenu.selectionAvailable(game, actor, ActionType.CHARM, List.of(second), token));
        assertTrue(game.submit(actor, ActionType.CHARM, List.of(second), token));
        assertFalse(PlayerMenu.selectionAvailable(game, actor, ActionType.CHARM, List.of(third), game.token()));
    }

    @Test
    void secondAttackAndSecondBallotKeepTheirOwnTargetCounts() {
        UUID actor = new UUID(0, 1), packmate = new UUID(0, 2), target = new UUID(0, 3);
        var wolf = officialActionSession(RoleId.BIG_BAD_WOLF, ActionType.BIG_BAD_WOLF);
        assertTrue(PlayerMenu.selectionAvailable(wolf, actor, ActionType.BIG_BAD_WOLF, List.of(target), wolf.token()));
        assertFalse(PlayerMenu.selectionAvailable(wolf, actor, ActionType.BIG_BAD_WOLF, List.of(), wolf.token()));
        assertFalse(PlayerMenu.selectionAvailable(wolf, actor, ActionType.BIG_BAD_WOLF, List.of(packmate), wolf.token()));
        assertFalse(PlayerMenu.selectionAvailable(wolf, actor, ActionType.BIG_BAD_WOLF,
                List.of(target, new UUID(0, 4)), wolf.token()));

        var judge = officialActionSession(RoleId.STUTTERING_JUDGE, ActionType.SECOND_VOTE);
        assertEquals(GamePhase.DAY_VOTE, judge.phase());
        assertTrue(PlayerMenu.selectionAvailable(judge, actor, ActionType.SECOND_VOTE, List.of(), judge.token()));
        assertFalse(PlayerMenu.selectionAvailable(judge, actor, ActionType.SECOND_VOTE, List.of(target), judge.token()));
        assertFalse(PlayerMenu.selectionAvailable(judge, target, ActionType.SECOND_VOTE, List.of(), judge.token()));
    }

    @Test
    void lastNightPowersExplainTheirRisksWithoutRevealingTheTargetsCard() {
        var game = seatingSession();
        UUID target = new UUID(0, 2);
        assertEquals("Riposte du Colosse", PlayerMenu.label(ActionType.COLOSSUS_REVENGE));
        assertEquals("Consulter une carte", PlayerMenu.label(ActionType.MONKEY_INSPECT));
        assertEquals("Retirer les pouvoirs", PlayerMenu.label(ActionType.MOTHER_SUPPRESS));
        assertEquals("Éliminer Brume en riposte à l’attaque de la meute.",
                PlayerMenu.confirmationText(game, ActionType.COLOSSUS_REVENGE, List.of(target)));
        assertEquals("Consulter la carte de Brume. Découvrir un Loup vous élimine immédiatement.",
                PlayerMenu.confirmationText(game, ActionType.MONKEY_INSPECT, List.of(target)));
        assertEquals("Retirer les pouvoirs de Brume si cette personne appartient au Village.",
                PlayerMenu.confirmationText(game, ActionType.MOTHER_SUPPRESS, List.of(target)));
        assertEquals(List.of("Choisissez un membre de la meute.", "Votre cible reste secrète pour le Village."),
                PlayerMenu.actionLore(game, ActionType.COLOSSUS_REVENGE));
        assertEquals(List.of("Après chaque carte du Village, poursuivez ou arrêtez.",
                        "Un Loup découvert vous élimine immédiatement.", "Une seule nuit dans la partie."),
                PlayerMenu.actionLore(game, ActionType.MONKEY_INSPECT));
        assertEquals(List.of("Désignez secrètement une personne.",
                        "Si elle appartient au Village, elle perd ses pouvoirs.", "Sa carte ne vous est pas révélée."),
                PlayerMenu.actionLore(game, ActionType.MOTHER_SUPPRESS));
        assertEquals(org.bukkit.Material.IRON_SWORD, PlayerMenu.icon(ActionType.COLOSSUS_REVENGE));
        assertEquals(org.bukkit.Material.BOOK, PlayerMenu.icon(ActionType.MONKEY_INSPECT));
        assertEquals(org.bukkit.Material.SHEARS, PlayerMenu.icon(ActionType.MOTHER_SUPPRESS));
        game.participants().get(target).assign(RoleId.SEER);
        assertEquals("Retirer les pouvoirs de Brume si cette personne appartient au Village.",
                PlayerMenu.confirmationText(game, ActionType.MOTHER_SUPPRESS, List.of(target)));
    }

    @Test
    void monkeyAndMotherConfirmationsRequireOneCurrentTargetAndTheCurrentActor() {
        for (var entry : Map.of(RoleId.SAVANT_MONKEY, ActionType.MONKEY_INSPECT,
                RoleId.POWERFUL_WOLF_MOTHER, ActionType.MOTHER_SUPPRESS).entrySet()) {
            var game = officialActionSession(entry.getKey(), entry.getValue());
            UUID actor = new UUID(0, 1), first = new UUID(0, 3), second = new UUID(0, 4);
            ActionType action = entry.getValue();
            ActionToken token = game.token();
            assertTrue(PlayerMenu.selectionAvailable(game, actor, action, List.of(first), token));
            assertFalse(PlayerMenu.selectionAvailable(game, actor, action, List.of(), token));
            assertFalse(PlayerMenu.selectionAvailable(game, actor, action, List.of(first, second), token));
            assertFalse(PlayerMenu.selectionAvailable(game, actor, action, List.of(first, first), token));
            assertFalse(PlayerMenu.selectionAvailable(game, actor, action, List.of(new UUID(0, 99)), token));
            assertFalse(PlayerMenu.selectionAvailable(game, first, action, List.of(second), token));
            assertFalse(PlayerMenu.selectionAvailable(game, actor, action, List.of(first),
                    new ActionToken(UUID.randomUUID(), token.revision())));
            assertFalse(PlayerMenu.selectionAvailable(game, actor, action, List.of(first),
                    new ActionToken(token.sessionId(), token.revision() - 1)));
            game.participants().get(first).die();
            assertFalse(PlayerMenu.selectionAvailable(game, actor, action, List.of(first), token));
            assertTrue(PlayerMenu.selectionAvailable(game, actor, action, List.of(second), token));
        }
    }

    @Test
    void monkeyCannotConfirmTheSameCardAgainAfterItsPrivateResult() {
        var game = officialActionSession(RoleId.SAVANT_MONKEY, ActionType.MONKEY_INSPECT);
        UUID monkey = new UUID(0, 1), first = new UUID(0, 3), next = new UUID(0, 4);
        ActionToken token = game.token();
        assertTrue(game.submit(monkey, ActionType.MONKEY_INSPECT, List.of(first), token));
        assertTrue(game.participants().get(monkey).alive());
        assertFalse(PlayerMenu.selectionAvailable(game, monkey, ActionType.MONKEY_INSPECT,
                List.of(first), game.token()));
        assertTrue(PlayerMenu.selectionAvailable(game, monkey, ActionType.MONKEY_INSPECT,
                List.of(next), game.token()));
    }

    @Test
    void colossusConfirmationOnlyAcceptsOneCurrentPackTargetAndKeepsTheVillageTimerPrivate() {
        var game = officialRoleSession(RoleId.COLOSSUS);
        UUID colossus = new UUID(0, 1), wolf = new UUID(0, 2), villager = new UUID(0, 3);
        for (int tick = 0; tick < 300
                && !(game.phase() == GamePhase.NIGHT_ACTIONS && game.turn() == NightTurn.PACK); tick++) game.tick();
        assertEquals(NightTurn.PACK, game.turn());
        assertTrue(game.submit(wolf, ActionType.PACK_VOTE, List.of(colossus), game.token()));
        for (int tick = 0; tick < 300
                && !game.availableActions(colossus).contains(ActionType.COLOSSUS_REVENGE); tick++) game.tick();
        assertTrue(game.availableActions(colossus).contains(ActionType.COLOSSUS_REVENGE));
        ActionToken token = game.token();
        assertTrue(PlayerMenu.selectionAvailable(game, colossus, ActionType.COLOSSUS_REVENGE, List.of(wolf), token));
        assertFalse(PlayerMenu.selectionAvailable(game, colossus, ActionType.COLOSSUS_REVENGE, List.of(), token));
        assertFalse(PlayerMenu.selectionAvailable(game, colossus, ActionType.COLOSSUS_REVENGE,
                List.of(wolf, villager), token));
        assertFalse(PlayerMenu.selectionAvailable(game, colossus, ActionType.COLOSSUS_REVENGE, List.of(villager), token));
        assertFalse(PlayerMenu.selectionAvailable(game, wolf, ActionType.COLOSSUS_REVENGE, List.of(colossus), token));
        assertFalse(PlayerMenu.selectionAvailable(game, colossus, ActionType.COLOSSUS_REVENGE, List.of(wolf),
                new ActionToken(token.sessionId(), token.revision() - 1)));
        assertTrue(PlayerMenu.statusLore(game, colossus, "Pouvoirs nocturnes").stream()
                .anyMatch(line -> line.startsWith("Temps restant :")));
        assertEquals(List.of("Le village dort.", "Nuit 1"),
                PlayerMenu.statusLore(game, villager, "Pouvoirs nocturnes"));
    }

    @Test
    void villageRosterOnlyShowsThePuppetsPublicCardAfterItsBiteResistance() {
        var game = officialRoleSession(RoleId.PUPPET_MASTER);
        UUID puppet = new UUID(0, 1), wolf = new UUID(0, 2);
        var participant = game.participants().get(puppet);
        assertEquals(List.of("Vivant", "Connecté"),
                PlayerMenu.participantLore(game, participant, false, ignored -> "Marionnettiste"));
        for (int tick = 0; tick < 300
                && !(game.phase() == GamePhase.NIGHT_ACTIONS && game.turn() == NightTurn.PACK); tick++) game.tick();
        assertEquals(NightTurn.PACK, game.turn());
        assertTrue(game.submit(wolf, ActionType.PACK_VOTE, List.of(puppet), game.token()));
        for (int tick = 0; tick < 300 && game.canSpeak(puppet); tick++) game.tick();
        assertTrue(participant.alive());
        assertFalse(game.canSpeak(puppet));
        assertEquals(List.of("Vivant", "Connecté", "Carte révélée : Marionnettiste",
                        "Sans parole · vote et gestes conservés"),
                PlayerMenu.participantLore(game, participant, false, ignored -> "Marionnettiste"));
        assertEquals(List.of("Description", "Vous êtes vivant.",
                        "Votre carte est révélée. Vous ne pouvez plus parler dans les chats de Nocturne.",
                        "Vous conservez votre vote et vos gestes."),
                PlayerMenu.roleLore(game, participant, "Description"));
        assertTrue(PlayerMenu.participantLore(game, participant, true, ignored -> "Marionnettiste").stream()
                .noneMatch(line -> line.contains("Carte révélée") || line.contains("Sans parole")));
    }

    @Test
    void aCardConfirmationOnlyAcceptsTheCurrentActorsCurrentOptions() {
        var game = thiefChoiceSession(false);
        UUID thief = new UUID(0, 1), outsider = new UUID(0, 2);
        ActionToken token = game.token();
        assertEquals(java.util.Set.of(RoleId.SEER, RoleId.VILLAGER), java.util.Set.copyOf(game.roleChoices(thief)));
        assertTrue(PlayerMenu.roleChoiceAvailable(game, thief, RoleId.SEER, token));
        assertFalse(PlayerMenu.roleChoiceAvailable(game, outsider, RoleId.SEER, token));
        assertFalse(PlayerMenu.roleChoiceAvailable(game, thief, RoleId.WEREWOLF, token));
        assertFalse(PlayerMenu.roleChoiceAvailable(game, thief, RoleId.SEER,
                new ActionToken(UUID.randomUUID(), token.revision())));
        assertFalse(PlayerMenu.roleChoiceAvailable(game, thief, RoleId.SEER,
                new ActionToken(token.sessionId(), token.revision() - 1)));
        assertEquals(List.of("Consultez les cartes proposées.", "Vous pouvez aussi passer."),
                PlayerMenu.roleChoiceLore(game, thief));
        assertTrue(PlayerMenu.statusLore(game, thief, GameController.phaseName(game.phase())).stream()
                .anyMatch(line -> line.startsWith("Temps restant :")));
        assertFalse(PlayerMenu.statusLore(game, outsider, GameController.phaseName(game.phase())).stream()
                .anyMatch(line -> line.startsWith("Temps restant :")));
        assertTrue(game.chooseRole(thief, RoleId.SEER, token));
        assertFalse(PlayerMenu.roleChoiceAvailable(game, thief, RoleId.SEER, token));
        assertFalse(PlayerMenu.roleChoiceAvailable(game, thief, RoleId.VILLAGER, game.token()));
    }

    @Test
    void mandatoryThiefCardsAreExplainedWithoutOfferingAnOptionalPass() {
        var game = thiefChoiceSession(true);
        UUID thief = new UUID(0, 1);
        assertTrue(game.roleChoiceRequired(thief));
        assertEquals(List.of("Les deux cartes sont des Loups.", "Vous devez prendre l’une de ces cartes."),
                PlayerMenu.roleChoiceLore(game, thief));
        assertTrue(PlayerMenu.roleChoiceAvailable(game, thief, RoleId.WEREWOLF, game.token()));
        assertFalse(game.pass(thief, game.token()));
        assertTrue(game.pendingRoleChoice(thief));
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
    void theJournalUsesActiveCampsAndNeverRevealsTheOriginalOrAnotherPlayersCard() {
        var game = new GameSession(GameRules.defaults(), 8L);
        UUID infected = new UUID(0, 1), converted = new UUID(0, 2), formerWolf = new UUID(0, 3);
        game.join(infected, "Astre");
        game.join(converted, "Neige");
        game.join(formerWolf, "Lanterne");
        var participants = game.participants();
        participants.get(infected).assign(RoleId.SEER);
        participants.get(infected).infect();
        participants.get(infected).replaceRole(RoleId.WITCH);
        participants.get(converted).assign(RoleId.WOLF_DOG);
        participants.get(converted).joinWolves();
        participants.get(formerWolf).assign(RoleId.WEREWOLF);
        participants.get(formerWolf).replaceRole(RoleId.VILLAGER);
        assertEquals(List.of("Description", "Vous êtes vivant.", "Potion de vie : disponible",
                        "Potion de mort : disponible", "Votre meute : Neige"),
                PlayerMenu.roleLore(game, participants.get(infected), "Description"));
        assertEquals(List.of("Description", "Vous êtes vivant.", "Votre meute : Astre"),
                PlayerMenu.roleLore(game, participants.get(converted), "Description"));
        assertEquals(List.of("Description", "Vous êtes vivant."),
                PlayerMenu.roleLore(game, participants.get(formerWolf), "Description"));
        assertEquals(RoleId.SEER, participants.get(infected).initialRole());
    }

    @Test
    void aBorrowedWitchPowerShowsItsPotionsWhileTheComedianKeepsItsCard() {
        var game = new GameSession(GameRules.defaults(), 8L);
        UUID id = new UUID(0, 1);
        game.join(id, "Astre");
        var comedian = game.participants().get(id);
        comedian.assign(RoleId.COMEDIAN);
        comedian.borrowPower(RoleId.WITCH, 2);
        comedian.consumeLife();
        assertEquals(List.of("Description", "Vous êtes vivant.", "Potion de vie : épuisée", "Potion de mort : disponible"),
                PlayerMenu.roleLore(game, comedian, "Description"));
        assertEquals(RoleId.COMEDIAN, comedian.role());
        comedian.expireBorrowedPower(2);
        assertEquals(List.of("Description", "Vous êtes vivant."), PlayerMenu.roleLore(game, comedian, "Description"));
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

    private static GameSession officialActionSession(RoleId role, ActionType action) {
        var game = officialRoleSession(role);
        UUID actor = new UUID(0, 1);
        for (int tick = 0; tick < 300 && !game.availableActions(actor).contains(action); tick++) game.tick();
        assertTrue(game.availableActions(actor).contains(action), "Le pouvoir doit être proposé à son détenteur.");
        return game;
    }

    private static GameSession officialRoleSession(RoleId role) {
        var game = new GameSession(GameRules.acceleratedDefaults().withRuleProfile(RuleProfile.THIERCELIEUX), 53L);
        var fixed = new java.util.LinkedHashMap<UUID, RoleId>();
        for (int index = 1; index <= 6; index++) {
            UUID id = new UUID(0, index);
            assertTrue(game.join(id, "Habitant " + index));
            assertTrue(game.ready(id, true));
            fixed.put(id, index == 1 ? role : index == 2 ? RoleId.WEREWOLF : RoleId.VILLAGER);
        }
        game.start(Map.of(role, 1, RoleId.WEREWOLF, 1, RoleId.VILLAGER, 4), fixed);
        return game;
    }

    private static GameSession thiefChoiceSession(boolean mandatory) {
        var game = new GameSession(GameRules.acceleratedDefaults().withRuleProfile(RuleProfile.THIERCELIEUX), 23L);
        var fixed = new java.util.LinkedHashMap<UUID, RoleId>();
        for (int index = 1; index <= 6; index++) {
            UUID id = new UUID(0, index);
            assertTrue(game.join(id, "Habitant " + index));
            assertTrue(game.ready(id, true));
            fixed.put(id, index == 1 ? RoleId.THIEF : index == 2 ? RoleId.WEREWOLF : RoleId.VILLAGER);
        }
        game.start(mandatory ? Map.of(RoleId.THIEF, 1, RoleId.WEREWOLF, 3, RoleId.VILLAGER, 4)
                : Map.of(RoleId.THIEF, 1, RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5, RoleId.SEER, 1), fixed);
        for (int tick = 0; tick < 100 && !game.pendingRoleChoice(new UUID(0, 1)); tick++) game.tick();
        assertTrue(game.pendingRoleChoice(new UUID(0, 1)));
        return game;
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
