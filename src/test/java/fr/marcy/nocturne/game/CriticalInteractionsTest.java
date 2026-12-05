package fr.marcy.nocturne.game;

import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/** Cross-role examples for the INT obligations; the complete evidence index is in docs/v10. */
@Tag("critical-interactions")
class CriticalInteractionsTest {
    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private GameSession game(Map<Integer, RoleId> seats) {
        GameRules rules = new GameRules(Map.of(), 6, 60, false, false,
                false, false, false, RuleProfile.THIERCELIEUX);
        GameSession game = new GameSession(rules, 9052);
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (int seat = 1; seat <= 12; seat++) {
            RoleId role = seats.getOrDefault(seat, RoleId.VILLAGER);
            assertTrue(game.join(id(seat), "Joueur" + seat));
            assertTrue(game.ready(id(seat), true));
            pinned.put(id(seat), role);
            composition.merge(role, 1, Integer::sum);
        }
        game.start(composition, pinned);
        return game;
    }

    private Participant player(GameSession game, int seat) {
        return game.participants().get(id(seat));
    }

    private void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 8_000; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
    }

    private void phase(GameSession game, GamePhase phase) {
        until(game, current -> current.phase() == phase);
    }

    private void turn(GameSession game, NightTurn turn) {
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == turn);
    }

    private void turn(GameSession game, int night, NightTurn turn) {
        until(game, current -> current.night() == night
                && current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == turn);
    }

    private boolean act(GameSession game, int seat, ActionType action, UUID... targets) {
        return game.submit(id(seat), action, List.of(targets), game.token());
    }

    private void attack(GameSession game, int seat) {
        turn(game, NightTurn.PACK);
        for (Participant wolf : game.alive().stream().filter(Participant::wolfAligned).toList()) {
            assertTrue(game.submit(wolf.id(), ActionType.PACK_VOTE, List.of(id(seat)), game.token()));
        }
    }

    private void voteFor(GameSession game, int target) {
        phase(game, GamePhase.DAY_VOTE);
        for (Participant voter : game.alive()) {
            if (game.availableActions(voter.id()).contains(ActionType.VOTE)) {
                assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(target)), game.token()));
            }
        }
    }

    private List<GameEvent> events(List<GameEvent> source, String key) {
        return source.stream().filter(event -> key.equals(event.key())).toList();
    }

    private long deaths(List<GameEvent> source, int seat) {
        return source.stream().filter(event -> "death".equals(event.key())
                && id(seat).toString().equals(event.values().get("uuid"))).count();
    }

    @Test
    @DisplayName("INT-003 — un clic périmé ne change pas la mémoire du Salvateur")
    void staleGuardClickCannotChangeTheConsecutiveTargetMemory() {
        GameSession game = game(Map.of(1, RoleId.GUARD, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.GUARD);
        ActionToken old = game.token();
        assertTrue(act(game, 1, ActionType.PROTECT, id(1)));
        turn(game, 2, NightTurn.GUARD);
        assertFalse(game.submit(id(1), ActionType.PROTECT, List.of(id(4)), old));
        assertFalse(act(game, 1, ActionType.PROTECT, id(1)));
        assertFalse(game.eligibleTargets(id(1), ActionType.PROTECT).contains(id(1)));
        assertTrue(game.pass(id(1), game.token()));
        turn(game, 3, NightTurn.GUARD);
        assertTrue(act(game, 1, ActionType.PROTECT, id(1)));
    }

    @Test
    @DisplayName("INT-004 — une morsure protégée n'use pas la résistance de l'Ancien")
    void guardingTheElderPreservesItsFirstEffectiveBiteResistance() {
        GameSession game = game(Map.of(1, RoleId.ELDER, 2, RoleId.WEREWOLF,
                3, RoleId.GUARD, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.GUARD);
        assertTrue(act(game, 3, ActionType.PROTECT, id(1)));
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 1).alive());
        assertEquals(0, player(game, 1).resistedWolfAttacks());
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 1).alive());
        assertEquals(1, player(game, 1).resistedWolfAttacks());
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 1).alive());
        assertTrue(player(game, 3).powersActive(), "Une mort lupine seule ne supprime pas les pouvoirs du Village");
    }

    @Test
    @DisplayName("INT-004/006 — soigner une première morsure conserve la résistance sans la doubler")
    void healingAnUnwoundedElderPreservesExactlyOneResistance() {
        GameSession game = game(Map.of(1, RoleId.ELDER, 2, RoleId.WEREWOLF,
                3, RoleId.WITCH, 8, RoleId.WEREWOLF));
        attack(game, 1);
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, 3, ActionType.HEAL));
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 3).lifePotion());
        assertEquals(0, player(game, 1).resistedWolfAttacks());
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 1).alive());
        assertEquals(1, player(game, 1).resistedWolfAttacks());
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 1).alive());
    }

    @Test
    @DisplayName("INT-006 — le soin d'un Ancien déjà blessé ne recrée pas sa résistance")
    void healingAWoundedElderDoesNotRearmItsConsumedResistance() {
        GameSession game = game(Map.of(1, RoleId.ELDER, 2, RoleId.WEREWOLF,
                3, RoleId.WITCH, 8, RoleId.WEREWOLF));
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        assertEquals(1, player(game, 1).resistedWolfAttacks());
        attack(game, 1);
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, 3, ActionType.HEAL));
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 1).alive());
        assertEquals(1, player(game, 1).resistedWolfAttacks());
        assertFalse(player(game, 3).lifePotion());
        attack(game, 1);
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 1).alive());
    }

    @Test
    @DisplayName("INT-001/005/006 — morsure et poison sur Ancien : une mort, poison dépensé, suppression")
    void poisonKeepsItsCauseAndChargeWhenTheElderResistsTheSimultaneousBite() {
        GameSession game = game(Map.of(1, RoleId.ELDER, 2, RoleId.WEREWOLF,
                3, RoleId.WITCH, 4, RoleId.SEER, 8, RoleId.WEREWOLF));
        attack(game, 1);
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, 3, ActionType.POISON, id(1)));
        game.drainEvents();
        phase(game, GamePhase.DAWN);
        List<GameEvent> resolved = game.drainEvents();
        assertEquals(1, deaths(resolved, 1));
        assertEquals("POISON", events(resolved, "death").getFirst().values().get("cause"));
        assertEquals(1, player(game, 1).resistedWolfAttacks());
        assertFalse(player(game, 3).deathPotion());
        assertTrue(player(game, 3).lifePotion());
        assertFalse(player(game, 4).powersActive());
        assertEquals(1, events(resolved, "village-powers-lost").size());
    }

    @Test
    @DisplayName("INT-007/009 — une Voyante protégée est infectée et garde ses deux accès privés")
    void infectionBypassesGuardWithoutRemovingTheSeersCardOrNightPower() {
        GameSession game = game(Map.of(1, RoleId.INFECTED_WOLF, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 4, RoleId.GUARD));
        turn(game, NightTurn.GUARD);
        assertTrue(act(game, 4, ActionType.PROTECT, id(3)));
        attack(game, 3);
        turn(game, NightTurn.INFECTED_WOLF);
        game.drainEvents();
        assertTrue(act(game, 1, ActionType.INFECT));
        assertTrue(player(game, 3).infected());
        assertTrue(player(game, 3).wolfAligned());
        assertEquals(RoleId.SEER, player(game, 3).role());
        assertEquals(RoleId.SEER, player(game, 3).powerRole());
        assertTrue(game.drainEvents().stream().filter(event -> Set.of("pack", "infected", "infection-used").contains(event.key()))
                .allMatch(event -> event.recipient() != null));
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 3).alive());
        turn(game, 2, NightTurn.SEER);
        assertTrue(act(game, 3, ActionType.INSPECT, id(1)));
        turn(game, NightTurn.PACK);
        assertTrue(game.availableActions(id(3)).contains(ActionType.PACK_VOTE));
        assertFalse(game.eligibleTargets(id(2), ActionType.PACK_VOTE).contains(id(3)));
    }

    @Test
    @DisplayName("INT-027 — l'Ours infecté grogne sans voisin Loup sans en révéler la cause")
    void anInfectedBearGrowlsWithoutAWolfNeighborAndWithoutPublishingTheReason() {
        GameSession game = game(Map.of(1, RoleId.BEAR_TAMER, 4, RoleId.INFECTED_WOLF, 8, RoleId.WEREWOLF));
        attack(game, 1);
        turn(game, NightTurn.INFECTED_WOLF);
        game.drainEvents();
        assertTrue(act(game, 4, ActionType.INFECT));
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 2).wolfAligned());
        assertFalse(player(game, 12).wolfAligned());
        List<GameEvent> growls = events(game.drainEvents(), "bear-growl");
        assertEquals(1, growls.size());
        assertNull(growls.getFirst().recipient());
        assertTrue(growls.getFirst().values().isEmpty());
        game.disconnect(id(1));
        assertTrue(game.join(id(1), "Ours de retour"));
        game.drainEvents();
        until(game, current -> current.night() == 2 && current.phase() == GamePhase.DAWN);
        assertEquals(1, events(game.drainEvents(), "bear-growl").size());
    }

    @Test
    @DisplayName("INT-017 — une Servante amoureuse n'ouvre aucune prise de carte")
    void aServantInLoveCannotInterruptTheVerdictOrAcquireItsCard() {
        GameSession game = game(Map.of(1, RoleId.CUPID, 2, RoleId.WEREWOLF,
                3, RoleId.DEVOTED_SERVANT, 4, RoleId.SEER, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.CUPID);
        assertTrue(act(game, 1, ActionType.CUPID, id(3), id(5)));
        voteFor(game, 4);
        game.drainEvents();
        until(game, current -> !player(current, 4).alive() || current.phase() == GamePhase.SERVANT_CHOICE);
        assertFalse(player(game, 4).alive());
        assertNotEquals(GamePhase.SERVANT_CHOICE, game.phase());
        assertEquals(RoleId.DEVOTED_SERVANT, player(game, 3).role());
        assertTrue(events(game.drainEvents(), "servant-turn").isEmpty());
    }

    @Test
    @DisplayName("INT-017 — un lien créé après ouverture invalide la confirmation de la Servante")
    void servantEligibilityIsRecheckedAfterItsConfirmationWasOpened() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 8, RoleId.WEREWOLF));
        voteFor(game, 3);
        phase(game, GamePhase.SERVANT_CHOICE);
        ActionToken confirmation = game.token();
        // Arrange an intervening personal-state change; the command must revalidate, not trust its menu.
        player(game, 1).link(id(4));
        player(game, 4).link(id(1));
        assertFalse(game.submit(id(1), ActionType.SERVE, List.of(), confirmation));
        assertEquals(RoleId.DEVOTED_SERVANT, player(game, 1).role());
        assertEquals(RoleId.SEER, player(game, 3).role());
        until(game, current -> !player(current, 3).alive());
        assertTrue(player(game, 1).alive());
    }

    @Test
    @DisplayName("INT-018 — la carte héritée ne transporte pas infection, charme ni amour du condamné")
    void servantDoesNotCopyTheCondemnedPersonsInfectionCharmOrLovers() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.INFECTED_WOLF,
                3, RoleId.SEER, 4, RoleId.CUPID, 5, RoleId.FLUTE_PLAYER, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.CUPID);
        assertTrue(act(game, 4, ActionType.CUPID, id(3), id(6)));
        attack(game, 3);
        turn(game, NightTurn.INFECTED_WOLF);
        assertTrue(act(game, 2, ActionType.INFECT));
        turn(game, NightTurn.FLUTE_PLAYER);
        assertTrue(act(game, 5, ActionType.CHARM, id(3)));
        voteFor(game, 3);
        phase(game, GamePhase.SERVANT_CHOICE);
        assertTrue(player(game, 3).infected());
        assertTrue(player(game, 3).charmed());
        assertEquals(Set.of(id(6)), player(game, 3).lovers());
        game.drainEvents();
        assertTrue(act(game, 1, ActionType.SERVE));
        assertEquals(RoleId.SEER, player(game, 1).role());
        assertFalse(player(game, 1).infected());
        assertFalse(player(game, 1).charmed());
        assertTrue(player(game, 1).lovers().isEmpty());
        assertFalse(player(game, 1).wolfAligned());
        assertFalse(player(game, 3).alive());
        assertFalse(player(game, 6).alive());
        List<GameEvent> resolved = game.drainEvents();
        assertEquals(1, deaths(resolved, 3));
        assertEquals(1, deaths(resolved, 6));
    }

    @Test
    @DisplayName("INT-019 — la Servante conserve son charme personnel après héritage")
    void servantKeepsItsOwnCharmWhenItAcquiresANewCard() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 5, RoleId.FLUTE_PLAYER, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.FLUTE_PLAYER);
        assertTrue(act(game, 5, ActionType.CHARM, id(1)));
        voteFor(game, 3);
        phase(game, GamePhase.SERVANT_CHOICE);
        assertTrue(act(game, 1, ActionType.SERVE));
        assertTrue(player(game, 1).charmed());
        assertEquals(RoleId.SEER, player(game, 1).role());
        assertFalse(player(game, 1).infected());
    }

    @Test
    @DisplayName("INT-020 — Cupidon hérité crée un lien supplémentaire sans effacer le premier couple")
    void anInheritedCupidCreatesANewOverlappingPairWithoutRemovingOldLinks() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                3, RoleId.CUPID, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.CUPID);
        assertTrue(act(game, 3, ActionType.CUPID, id(4), id(5)));
        voteFor(game, 3);
        phase(game, GamePhase.SERVANT_CHOICE);
        assertTrue(act(game, 1, ActionType.SERVE));
        assertEquals(RoleId.CUPID, player(game, 1).role());
        turn(game, 2, NightTurn.CUPID);
        ActionToken inheritedChoice = game.token();
        game.drainEvents();
        assertTrue(act(game, 1, ActionType.CUPID, id(5), id(6)));
        assertEquals(Set.of(id(5)), player(game, 4).lovers());
        assertEquals(Set.of(id(4), id(6)), player(game, 5).lovers());
        assertEquals(Set.of(id(5)), player(game, 6).lovers());
        assertFalse(game.submit(id(1), ActionType.CUPID, List.of(id(7), id(9)), inheritedChoice));
        assertTrue(player(game, 7).lovers().isEmpty());
        List<GameEvent> disclosures = events(game.drainEvents(), "lovers");
        assertEquals(2, disclosures.size());
        assertTrue(disclosures.stream().allMatch(event -> Set.of(id(5), id(6)).contains(event.recipient())));
        voteFor(game, 6);
        game.drainEvents();
        until(game, current -> !player(current, 4).alive()
                && !player(current, 5).alive() && !player(current, 6).alive());
        List<GameEvent> resolved = game.drainEvents();
        assertEquals(1, deaths(resolved, 4));
        assertEquals(1, deaths(resolved, 5));
        assertEquals(1, deaths(resolved, 6));
    }

    @Test
    @DisplayName("INT-021 — la Sorcière héritée reçoit des potions neuves, pas l'historique du condamné")
    void servantAcquiringASpentWitchRenewsBothPotionResources() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                3, RoleId.WITCH, 8, RoleId.WEREWOLF));
        attack(game, 5);
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, 3, ActionType.HEAL));
        assertTrue(act(game, 3, ActionType.POISON, id(6)));
        voteFor(game, 3);
        phase(game, GamePhase.SERVANT_CHOICE);
        assertFalse(player(game, 3).lifePotion());
        assertFalse(player(game, 3).deathPotion());
        assertTrue(act(game, 1, ActionType.SERVE));
        assertTrue(player(game, 1).lifePotion());
        assertTrue(player(game, 1).deathPotion());
        attack(game, 5);
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, 1, ActionType.HEAL));
        assertTrue(act(game, 1, ActionType.POISON, id(7)));
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 5).alive());
        assertFalse(player(game, 7).alive());
        assertFalse(player(game, 1).lifePotion());
        assertFalse(player(game, 1).deathPotion());
    }

    @Test
    @DisplayName("INT-022 — hériter de l'Infect ne permet pas une seconde infection réussie")
    void anInheritedInfectedWolfCannotRepeatAnAlreadySuccessfulGameInfection() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.INFECTED_WOLF,
                3, RoleId.SEER, 8, RoleId.WEREWOLF));
        attack(game, 3);
        turn(game, NightTurn.INFECTED_WOLF);
        assertTrue(act(game, 2, ActionType.INFECT));
        voteFor(game, 2);
        phase(game, GamePhase.SERVANT_CHOICE);
        assertTrue(act(game, 1, ActionType.SERVE));
        assertEquals(RoleId.INFECTED_WOLF, player(game, 1).role());
        attack(game, 4);
        until(game, current -> {
            assertFalse(current.night() == 2 && current.phase() == GamePhase.NIGHT_ACTIONS
                    && current.turn() == NightTurn.INFECTED_WOLF);
            return current.night() == 2 && current.phase() == GamePhase.DAWN;
        });
        assertFalse(player(game, 4).alive());
        assertFalse(player(game, 4).infected());
        assertTrue(player(game, 3).infected());
    }

    @Test
    @DisplayName("INT-023 — l'Enfant hérité choisit son modèle et ne copie pas celui du mort")
    void anInheritedChildChoosesANewModelInsteadOfCloningTheOldPrivateChoice() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                3, RoleId.WILD_CHILD, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.WILD_CHILD);
        assertTrue(act(game, 3, ActionType.MODEL, id(4)));
        voteFor(game, 3);
        phase(game, GamePhase.SERVANT_CHOICE);
        assertTrue(act(game, 1, ActionType.SERVE));
        turn(game, 2, NightTurn.WILD_CHILD);
        assertTrue(game.availableActions(id(1)).contains(ActionType.MODEL));
        assertTrue(act(game, 1, ActionType.MODEL, id(5)));
        attack(game, 4);
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 1).wolfAligned());
        voteFor(game, 5);
        until(game, current -> !player(current, 5).alive());
        assertTrue(player(game, 1).wolfAligned());
        assertFalse(player(game, 1).infected());
    }

    @Test
    @DisplayName("INT-023 — le Chien hérité fait son propre choix de camp définitif")
    void anInheritedWolfDogMakesANewDefinitiveCampChoice() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                3, RoleId.WOLF_DOG, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.WOLF_DOG);
        assertTrue(act(game, 3, ActionType.WOLF_STAY));
        voteFor(game, 3);
        phase(game, GamePhase.SERVANT_CHOICE);
        assertTrue(act(game, 1, ActionType.SERVE));
        turn(game, 2, NightTurn.WOLF_DOG);
        assertTrue(act(game, 1, ActionType.WOLF_JOIN));
        assertTrue(player(game, 1).wolfAligned());
        turn(game, NightTurn.PACK);
        assertTrue(game.availableActions(id(1)).contains(ActionType.PACK_VOTE));
        until(game, current -> {
            assertFalse(current.night() == 3 && current.phase() == GamePhase.NIGHT_ACTIONS
                    && current.turn() == NightTurn.WOLF_DOG);
            return current.night() == 3 && current.phase() == GamePhase.NIGHT_ACTIONS
                    && current.turn() == NightTurn.PACK;
        });
        assertTrue(player(game, 1).wolfAligned());
    }

    @Test
    @DisplayName("INT-023 — l'héritage d'une Sœur avertit les deux membres en privé")
    void anInheritedSisterGetsFreshRecognitionWithoutCloningTheCondemnedDiary() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                3, RoleId.TWO_SISTERS, 4, RoleId.TWO_SISTERS, 8, RoleId.WEREWOLF));
        voteFor(game, 3);
        phase(game, GamePhase.SERVANT_CHOICE);
        game.drainEvents();
        assertTrue(act(game, 1, ActionType.SERVE));
        List<GameEvent> recognition = events(game.drainEvents(), "siblings");
        assertTrue(recognition.stream().anyMatch(event -> id(1).equals(event.recipient())
                && "Joueur4".equals(event.values().get("members"))));
        assertTrue(recognition.stream().anyMatch(event -> id(4).equals(event.recipient())
                && "Joueur1".equals(event.values().get("members"))));
        assertTrue(recognition.stream().allMatch(event -> Set.of(id(1), id(4)).contains(event.recipient())));
        assertTrue(game.nightClues(id(1)).stream().noneMatch(clue ->
                "siblings".equals(clue.event().key()) && "Joueur3".equals(clue.event().values().get("members"))));
    }

    @Test
    @DisplayName("INT-031 — l'amour interdit la morsure mais permet une information Voyante")
    void loversCannotDirectlyAttackOneAnotherButCanInspectOneAnother() {
        GameSession game = game(Map.of(1, RoleId.CUPID, 2, RoleId.WEREWOLF,
                3, RoleId.SEER, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.CUPID);
        assertTrue(act(game, 1, ActionType.CUPID, id(2), id(3)));
        turn(game, NightTurn.SEER);
        assertTrue(act(game, 3, ActionType.INSPECT, id(2)));
        turn(game, NightTurn.PACK);
        assertFalse(game.eligibleTargets(id(2), ActionType.PACK_VOTE).contains(id(3)));
        assertFalse(act(game, 2, ActionType.PACK_VOTE, id(3)));
        assertTrue(game.eligibleTargets(id(8), ActionType.PACK_VOTE).contains(id(3)));
        assertTrue(act(game, 2, ActionType.PACK_VOTE, id(4)));
    }

    @Test
    @DisplayName("INT-031 — refuser le poison vers l'aimé ne consomme pas la potion")
    void rejectedPoisonAgainstALoverDoesNotConsumeTheWitchsPotion() {
        GameSession game = game(Map.of(1, RoleId.CUPID, 2, RoleId.WEREWOLF,
                3, RoleId.WITCH, 8, RoleId.WEREWOLF));
        turn(game, NightTurn.CUPID);
        assertTrue(act(game, 1, ActionType.CUPID, id(3), id(4)));
        turn(game, NightTurn.WITCH);
        assertFalse(act(game, 3, ActionType.POISON, id(4)));
        assertTrue(player(game, 3).deathPotion());
        assertTrue(act(game, 3, ActionType.POISON, id(5)));
        assertFalse(player(game, 3).deathPotion());
        phase(game, GamePhase.DAWN);
        assertTrue(player(game, 4).alive());
        assertFalse(player(game, 5).alive());
    }
}
