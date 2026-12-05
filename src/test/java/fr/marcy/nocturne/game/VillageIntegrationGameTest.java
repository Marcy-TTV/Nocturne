package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.village.VillageBuilding;
import fr.marcy.nocturne.game.village.VillageHousing;
import fr.marcy.nocturne.game.village.VillageProfession;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import static fr.marcy.nocturne.game.village.VillageBuilding.*;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the public Village module through the real game phase chain. */
@Tag("critical-interactions")
class VillageIntegrationGameTest {
    private UUID id(int seat) { return new UUID(0, seat); }

    private GameSession game(Map<Integer, RoleId> roles, Map<Integer, VillageBuilding> homes) {
        return game(RuleProfile.THIERCELIEUX, true, roles, homes);
    }

    private GameSession game(RuleProfile profile, boolean enabled,
                             Map<Integer, RoleId> roles, Map<Integer, VillageBuilding> homes) {
        GameRules rules = new GameRules(Map.of(), 6, 60, false, false,
                false, false, false, profile, enabled);
        GameSession game = new GameSession(rules, 9060);
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        Map<UUID, VillageBuilding> placements = new LinkedHashMap<>();
        for (int seat = 1; seat <= 12; seat++) {
            RoleId role = roles.getOrDefault(seat, RoleId.VILLAGER);
            assertTrue(game.join(id(seat), "Joueur" + seat));
            assertTrue(game.ready(id(seat), true));
            pinned.put(id(seat), role);
            composition.merge(role, 1, Integer::sum);
            if (homes.containsKey(seat)) placements.put(id(seat), homes.get(seat));
        }
        game.start(composition, pinned, placements);
        return game;
    }

    private Map<Integer, RoleId> wolves() {
        return Map.of(2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF);
    }

    private Participant player(GameSession game, int seat) { return game.participants().get(id(seat)); }

    private void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 8_000; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn() + " / nuit " + game.night());
    }

    private void phase(GameSession game, GamePhase target) {
        until(game, current -> current.phase() == target);
    }

    private void turn(GameSession game, NightTurn target) {
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS && current.turn() == target);
    }

    private boolean act(GameSession game, int seat, ActionType action, UUID... targets) {
        return game.submit(id(seat), action, List.of(targets), game.token());
    }

    private boolean building(GameSession game, int seat, ActionType action, VillageBuilding target) {
        if (action == ActionType.ACCEPT_HOUSING || action == ActionType.DECLINE_HOUSING) {
            assertEquals(target, game.pendingHousingOffer(id(seat)).orElseThrow().building());
            return act(game, seat, action);
        }
        return game.submitBuilding(id(seat), action, target, null, game.token());
    }

    private boolean offer(GameSession game, int bailiff, int applicant, VillageBuilding target) {
        return game.submitBuilding(id(bailiff), ActionType.OFFER_HOUSING, target, id(applicant), game.token());
    }

    private VillageHousing.BuildingSnapshot snapshot(GameSession game, VillageBuilding building) {
        return game.villageBuildings().stream().filter(place -> place.building() == building)
                .findFirst().orElseThrow();
    }

    private void attack(GameSession game, int victim) {
        turn(game, NightTurn.PACK);
        for (Participant wolf : game.alive().stream().filter(Participant::wolfAligned).toList()) {
            assertTrue(game.submit(wolf.id(), ActionType.PACK_VOTE, List.of(id(victim)), game.token()));
        }
    }

    private void voteFor(GameSession game, int target) {
        phase(game, GamePhase.DAY_VOTE);
        // The immune Innkeeper declares before the other public voters.
        for (VillageHousing.BuildingSnapshot home : game.villageBuildings()) {
            if (home.innkeeperImmunity() && home.occupant().isPresent()) {
                UUID innkeeper = home.occupant().orElseThrow();
                if (game.availableActions(innkeeper).contains(ActionType.VOTE)) {
                    assertTrue(game.submit(innkeeper, ActionType.VOTE, List.of(id(target)), game.token()));
                }
            }
        }
        for (Participant voter : game.alive()) {
            if (game.availableActions(voter.id()).contains(ActionType.VOTE)) {
                assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(target)), game.token()));
            }
        }
    }

    private long deaths(List<GameEvent> events, int seat) {
        return events.stream().filter(event -> "death".equals(event.key())
                && id(seat).toString().equals(event.values().get("uuid"))).count();
    }

    @Test
    void classicAndDisabledOfficialSessionsIgnoreLogicalHousingAndPublicPowers() {
        for (RuleProfile profile : RuleProfile.values()) {
            GameSession game = game(profile, profile == RuleProfile.CLASSIC, wolves(),
                    Map.of(1, TEACHER, 3, INNKEEPER));
            assertFalse(game.villageEnabled());
            assertTrue(game.villageBuildings().isEmpty());
            assertTrue(game.villageProfession(id(1)).isEmpty());
            phase(game, GamePhase.DAY_VOTE);
            assertTrue(game.availableActions(id(1)).contains(ActionType.VOTE));
            assertTrue(game.eligibleTargets(id(2), ActionType.VOTE).contains(id(3)));
            assertFalse(act(game, 1, ActionType.TEACH));
            assertFalse(building(game, 1, ActionType.IGNITE, FARM_1));
        }
    }

    @Test
    void confessionRevealsTheCurrentCardOnlyToTheConfessorAndRechargeTouchesOnlyTheBuilding() {
        GameSession game = game(Map.of(1, RoleId.WITCH, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                Map.of(1, CONFESSOR, 3, BONESETTER));
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, 1, ActionType.POISON, id(12)));
        phase(game, GamePhase.DAY_DISCUSSION);
        assertFalse(player(game, 1).deathPotion());
        game.drainEvents();
        assertTrue(act(game, 1, ActionType.CONFESS, id(2)));
        List<GameEvent> information = game.drainEvents().stream()
                .filter(event -> event.values().containsValue(RoleId.WEREWOLF.name())).toList();
        assertFalse(information.isEmpty());
        assertTrue(information.stream().allMatch(event -> id(1).equals(event.recipient())));
        assertTrue(game.revealedRole(id(2)).isEmpty());
        assertFalse(snapshot(game, CONFESSOR).singleUsePowerAvailable());
        assertTrue(building(game, 3, ActionType.RESTORE_BUILDING, CONFESSOR));
        assertTrue(snapshot(game, CONFESSOR).singleUsePowerAvailable());
        assertFalse(snapshot(game, BONESETTER).singleUsePowerAvailable());
        assertFalse(player(game, 1).deathPotion());
        assertTrue(act(game, 1, ActionType.CONFESS, id(4)), "Le Confesseur peut viser un Vagabond vivant");
    }

    @Test
    void anImmuneInnkeeperVotesFirstAndLosesImmunityEvenWhenTheCondemnedIsPardoned() {
        GameSession game = game(wolves(), Map.of(1, INNKEEPER, 3, CASTELLAN));
        turn(game, NightTurn.PACK);
        assertFalse(game.eligibleTargets(id(2), ActionType.PACK_VOTE).contains(id(1)));
        assertFalse(act(game, 2, ActionType.PACK_VOTE, id(1)));
        phase(game, GamePhase.DAY_VOTE);
        assertFalse(game.eligibleTargets(id(2), ActionType.VOTE).contains(id(1)));
        assertFalse(act(game, 2, ActionType.VOTE, id(4)));
        assertTrue(act(game, 1, ActionType.VOTE, id(4)));
        voteFor(game, 4);
        phase(game, GamePhase.VILLAGE_VERDICT);
        assertFalse(snapshot(game, INNKEEPER).innkeeperImmunity());
        assertTrue(act(game, 4, ActionType.REQUEST_PARDON));
        assertTrue(act(game, 3, ActionType.PARDON));
        until(game, current -> current.phase() != GamePhase.VILLAGE_VERDICT);
        assertTrue(player(game, 4).alive());
        assertFalse(snapshot(game, INNKEEPER).innkeeperImmunity());
        turn(game, NightTurn.PACK);
        assertTrue(game.eligibleTargets(id(2), ActionType.PACK_VOTE).contains(id(1)));
    }

    @Test
    void aPardonClosesTheVerdictBeforeTheServantCanAcquireOrTheCardCanBeRevealed() {
        GameSession game = game(Map.of(1, RoleId.DEVOTED_SERVANT, 2, RoleId.WEREWOLF,
                4, RoleId.SEER, 8, RoleId.WEREWOLF), Map.of(3, CASTELLAN, 5, CONFESSOR));
        voteFor(game, 4);
        phase(game, GamePhase.VILLAGE_VERDICT);
        assertTrue(game.drainEvents().stream().anyMatch(event -> "village-verdict".equals(event.key())
                && "Joueur4".equals(event.values().get("player")) && event.recipient() == null));
        assertFalse(act(game, 3, ActionType.PARDON));
        assertTrue(snapshot(game, CASTELLAN).singleUsePowerAvailable());
        assertFalse(act(game, 5, ActionType.REQUEST_PARDON));
        assertTrue(act(game, 5, ActionType.CONFESS, id(4)));
        assertTrue(act(game, 4, ActionType.REQUEST_PARDON));
        assertTrue(act(game, 3, ActionType.PARDON));
        until(game, current -> current.phase() != GamePhase.VILLAGE_VERDICT);
        assertTrue(player(game, 4).alive());
        assertEquals(RoleId.SEER, player(game, 4).role());
        assertEquals(RoleId.DEVOTED_SERVANT, player(game, 1).role());
        assertFalse(game.availableActions(id(1)).contains(ActionType.SERVE));
        assertTrue(game.revealedRole(id(4)).isEmpty());
        List<GameEvent> events = game.drainEvents();
        assertEquals(0, deaths(events, 4));
        assertTrue(events.stream().noneMatch(event -> "servant-turn".equals(event.key())));
        voteFor(game, 4);
        phase(game, GamePhase.VILLAGE_VERDICT);
        assertFalse(act(game, 3, ActionType.PARDON));
        phase(game, GamePhase.SERVANT_CHOICE);
        assertTrue(act(game, 1, ActionType.SERVE));
        assertEquals(RoleId.SEER, player(game, 1).role());
        assertFalse(player(game, 4).alive());
    }

    @Test
    void aCondemnedCastellanMayRequestAndGrantTheirOwnPardon() {
        GameSession game = game(wolves(), Map.of(1, CASTELLAN));
        voteFor(game, 1);
        phase(game, GamePhase.VILLAGE_VERDICT);
        assertTrue(act(game, 1, ActionType.REQUEST_PARDON));
        assertTrue(act(game, 1, ActionType.PARDON));
        until(game, current -> current.phase() != GamePhase.VILLAGE_VERDICT);
        assertTrue(player(game, 1).alive());
        assertFalse(snapshot(game, CASTELLAN).singleUsePowerAvailable());
    }

    @Test
    void theTeacherMayBeACandidateWithoutVotingAndOnlySilencesUpToTwoResidents() {
        GameSession game = game(wolves(), Map.of(1, TEACHER, 3, CONFESSOR, 4, BARBER, 5, BAKER));
        phase(game, GamePhase.DAY_DISCUSSION);
        assertFalse(act(game, 1, ActionType.TEACH, id(3), id(4), id(5)));
        assertFalse(act(game, 1, ActionType.TEACH, id(6)), "Le Vagabond ne peut être puni");
        assertTrue(act(game, 1, ActionType.TEACH, id(3), id(4)));
        phase(game, GamePhase.DAY_VOTE);
        assertFalse(game.availableActions(id(1)).contains(ActionType.VOTE));
        assertFalse(act(game, 1, ActionType.VOTE, id(2)));
        assertFalse(game.availableActions(id(3)).contains(ActionType.VOTE));
        assertFalse(game.availableActions(id(4)).contains(ActionType.VOTE));
        assertTrue(game.availableActions(id(5)).contains(ActionType.VOTE));
        assertTrue(game.eligibleTargets(id(5), ActionType.VOTE).containsAll(List.of(id(1), id(3), id(4))));
    }

    @Test
    void theTeacherCanChooseNoResidentAndTheChoiceDoesNotRemoveOtherVotes() {
        GameSession game = game(wolves(), Map.of(1, TEACHER, 3, CONFESSOR));
        phase(game, GamePhase.DAY_DISCUSSION);
        assertTrue(act(game, 1, ActionType.TEACH));
        assertTrue(game.drainEvents().stream().anyMatch(event -> "village-teaching-none".equals(event.key())));
        phase(game, GamePhase.DAY_VOTE);
        assertFalse(game.availableActions(id(1)).contains(ActionType.VOTE));
        assertTrue(game.availableActions(id(3)).contains(ActionType.VOTE));
    }

    @Test
    void captainElectionStartsOnTheSecondDayAndOnlyLivingFarmersMayStand() {
        GameSession game = game(wolves(), Map.of(1, FARM_1, 3, FARM_2, 4, TEACHER, 5, BAILIFF));
        until(game, current -> {
            assertNotEquals(GamePhase.MAYOR_ELECTION, current.phase(), "Les Fermiers attendent le second tour");
            return current.phase() == GamePhase.DAY_DISCUSSION;
        });
        assertNull(game.mayor());
        assertTrue(offer(game, 5, 6, FARM_3));
        assertTrue(building(game, 6, ActionType.ACCEPT_HOUSING, FARM_3));
        voteFor(game, 12);
        until(game, current -> current.night() == 2 && current.phase() == GamePhase.MAYOR_ELECTION);
        assertEquals(java.util.Set.of(id(1), id(3), id(6)),
                java.util.Set.copyOf(game.eligibleTargets(id(2), ActionType.VOTE)));
        assertFalse(game.availableActions(id(4)).contains(ActionType.VOTE));
        assertFalse(act(game, 2, ActionType.VOTE, id(4)));
        for (Participant voter : game.alive()) {
            if (game.availableActions(voter.id()).contains(ActionType.VOTE)) {
                assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(6)), game.token()));
            }
        }
        phase(game, GamePhase.DAY_DISCUSSION);
        assertEquals(id(6), game.mayor());
    }

    @Test
    void theBakerObservesImmediatelyAfterThePackWithoutReceivingAnOracle() {
        GameSession game = game(Map.of(1, RoleId.WITCH, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                Map.of(3, BAKER));
        attack(game, 4);
        game.drainEvents();
        turn(game, NightTurn.BAKER);
        assertEquals(id(3), game.bakerObserver().orElseThrow());
        assertEquals(3, game.phaseDuration());
        assertTrue(game.availableActions(id(3)).isEmpty());
        assertTrue(game.bakerObserver().filter(id(2)::equals).isEmpty());
        assertTrue(game.drainEvents().stream().noneMatch(event -> id(3).equals(event.recipient())
                && (event.values().containsValue(RoleId.WEREWOLF.name())
                    || event.values().containsKey("members") || event.values().containsKey("wolves"))));
        turn(game, NightTurn.WITCH);
        assertTrue(game.bakerObserver().isEmpty());
    }

    @Test
    void housingOffersNeedAcceptanceAndCompetingStaleOffersCannotShareOneBuilding() {
        GameSession game = game(wolves(), Map.of(1, BAILIFF));
        phase(game, GamePhase.DAY_DISCUSSION);
        assertTrue(offer(game, 1, 3, CONFESSOR));
        assertTrue(game.villageProfession(id(3)).isEmpty());
        assertEquals(CONFESSOR, game.pendingHousingOffer(id(3)).orElseThrow().building());
        assertTrue(building(game, 3, ActionType.DECLINE_HOUSING, CONFESSOR));
        assertTrue(game.villageProfession(id(3)).isEmpty());
        assertTrue(game.pendingHousingOffer(id(3)).isEmpty());
        assertTrue(offer(game, 1, 3, CONFESSOR));
        assertTrue(offer(game, 1, 4, CONFESSOR));
        assertTrue(building(game, 3, ActionType.ACCEPT_HOUSING, CONFESSOR));
        assertEquals(VillageProfession.CONFESSOR, game.villageProfession(id(3)).orElseThrow());
        assertFalse(building(game, 4, ActionType.ACCEPT_HOUSING, CONFESSOR));
        assertTrue(game.villageProfession(id(4)).isEmpty());
        assertEquals(id(3), snapshot(game, CONFESSOR).occupant().orElseThrow());
        assertTrue(act(game, 3, ActionType.CONFESS, id(4)));
    }

    @Test
    void housingAcceptanceChangesTheActualLogicalNeighborhood() {
        GameSession game = game(wolves(), Map.of(1, FARM_1, 3, FARM_2, 4, BAILIFF));
        phase(game, GamePhase.DAY_DISCUSSION);
        assertEquals(List.of(id(4), id(5), id(6)), game.foxTrio(id(5)));
        assertTrue(offer(game, 4, 5, CONFESSOR));
        assertTrue(building(game, 5, ActionType.ACCEPT_HOUSING, CONFESSOR));
        assertEquals(List.of(id(12), id(5), id(1)), game.foxTrio(id(5)));
        assertEquals(VillageProfession.CONFESSOR, game.villageProfession(id(5)).orElseThrow());
    }

    @Test
    void aDeadBailiffPermanentlyClosesDistributionAndInvalidatesPendingOffers() {
        GameSession game = game(wolves(), Map.of(1, BAILIFF, 3, BARBER));
        phase(game, GamePhase.DAY_DISCUSSION);
        assertTrue(offer(game, 1, 4, CONFESSOR));
        assertTrue(act(game, 3, ActionType.SHAVE, id(1)));
        assertFalse(player(game, 1).alive());
        assertTrue(game.pendingHousingOffer(id(4)).isEmpty());
        assertFalse(act(game, 4, ActionType.ACCEPT_HOUSING));
        assertTrue(game.villageProfession(id(4)).isEmpty());
        assertTrue(snapshot(game, BAILIFF).occupant().isEmpty());
    }

    @Test
    void aBarberCannotShaveTheirLoverAndKeepsTheChargeForALegalTarget() {
        GameSession game = game(Map.of(1, RoleId.CUPID, 2, RoleId.WEREWOLF,
                8, RoleId.WEREWOLF), Map.of(3, BARBER, 4, FARM_1, 2, FARM_2));
        turn(game, NightTurn.CUPID);
        assertTrue(act(game, 1, ActionType.CUPID, id(3), id(4)));
        phase(game, GamePhase.DAY_DISCUSSION);
        assertFalse(game.eligibleTargets(id(3), ActionType.SHAVE).contains(id(4)));
        assertFalse(act(game, 3, ActionType.SHAVE, id(4)));
        assertTrue(player(game, 3).alive());
        assertTrue(player(game, 4).alive());
        assertTrue(snapshot(game, BARBER).singleUsePowerAvailable());
        assertTrue(game.eligibleTargets(id(3), ActionType.SHAVE).contains(id(2)));
        assertTrue(act(game, 3, ActionType.SHAVE, id(2)));
        assertFalse(player(game, 2).alive());
        assertTrue(player(game, 3).alive());
        assertTrue(player(game, 4).alive());
        assertFalse(snapshot(game, BARBER).singleUsePowerAvailable());
    }

    @Test
    void shavingTheElderKillsTheBarberAndRemovesSecretVillagePowers() {
        GameSession game = game(Map.of(1, RoleId.ELDER, 2, RoleId.WEREWOLF,
                4, RoleId.SEER, 8, RoleId.WEREWOLF), Map.of(1, CONFESSOR, 3, BARBER));
        phase(game, GamePhase.DAY_DISCUSSION);
        assertFalse(act(game, 3, ActionType.SHAVE, id(5)), "Un Vagabond n'est pas une cible du Barbier");
        assertTrue(snapshot(game, BARBER).singleUsePowerAvailable());
        game.drainEvents();
        assertTrue(act(game, 3, ActionType.SHAVE, id(1)));
        assertFalse(player(game, 1).alive());
        assertFalse(player(game, 3).alive());
        assertFalse(player(game, 4).powersActive());
        assertEquals(RoleId.SEER, player(game, 4).role());
        assertFalse(player(game, 4).wolfAligned());
        List<GameEvent> events = game.drainEvents();
        assertEquals(1, deaths(events, 1));
        assertEquals(1, deaths(events, 3));
    }

    @Test
    void fireCancelsOnlyTheCollectiveBiteKeepsPoisonAndRetaliatesAgainstTheRightWolf() {
        GameSession game = game(Map.of(1, RoleId.PYROMANIAC, 2, RoleId.WEREWOLF,
                4, RoleId.WITCH, 8, RoleId.WEREWOLF),
                Map.of(3, FARM_1, 8, FARM_2, 2, FARM_3));
        attack(game, 3);
        turn(game, NightTurn.WITCH);
        assertTrue(act(game, 4, ActionType.POISON, id(3)));
        turn(game, NightTurn.PYROMANIAC);
        game.drainEvents();
        assertTrue(building(game, 1, ActionType.IGNITE, FARM_1));
        phase(game, GamePhase.DAWN);
        assertTrue(snapshot(game, FARM_1).destroyed());
        assertFalse(player(game, 3).alive(), "Le poison conserve son effet après l'annulation de PACK");
        assertFalse(player(game, 8).alive(), "La riposte cherche à droite de la victime dans le cercle logique");
        assertTrue(player(game, 2).alive());
        assertFalse(player(game, 4).deathPotion());
        List<GameEvent> events = game.drainEvents();
        assertEquals(1, deaths(events, 3));
        assertEquals(1, deaths(events, 8));
        assertEquals(0, deaths(events, 2));
        assertTrue(events.stream().filter(event -> "death".equals(event.key())
                && id(3).toString().equals(event.values().get("uuid")))
                .noneMatch(event -> event.values().containsValue("PACK")));
    }

    @Test
    void burningAnotherHomeLeavesThePackVictimAndTheResponsibleWolvesUnchanged() {
        GameSession game = game(Map.of(1, RoleId.PYROMANIAC, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                Map.of(3, FARM_1, 4, FARM_2));
        attack(game, 3);
        turn(game, NightTurn.PYROMANIAC);
        assertTrue(building(game, 1, ActionType.IGNITE, FARM_2));
        phase(game, GamePhase.DAWN);
        assertFalse(player(game, 3).alive());
        assertTrue(player(game, 4).alive());
        assertTrue(player(game, 2).alive());
        assertTrue(player(game, 8).alive());
        assertTrue(game.villageProfession(id(4)).isEmpty());
        assertTrue(snapshot(game, FARM_2).destroyed());
        until(game, current -> {
            assertFalse(current.night() == 2 && current.phase() == GamePhase.NIGHT_ACTIONS
                    && current.turn() == NightTurn.PYROMANIAC);
            return current.night() == 2 && current.phase() == GamePhase.DAWN;
        });
    }

    @Test
    void theRavenMarksAnIntactBuildingAndCountsItsCurrentResidentAtTheVerdict() {
        GameSession game = game(Map.of(1, RoleId.RAVEN, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                Map.of(3, BAILIFF));
        turn(game, NightTurn.RAVEN);
        assertFalse(act(game, 1, ActionType.RAVEN, id(4)), "Le Corbeau officiel vise un bâtiment");
        assertTrue(game.eligibleBuildings(id(1), ActionType.RAVEN).contains(CONFESSOR));
        assertTrue(building(game, 1, ActionType.RAVEN, CONFESSOR));
        phase(game, GamePhase.DAY_DISCUSSION);
        assertTrue(offer(game, 3, 4, CONFESSOR));
        assertTrue(building(game, 4, ActionType.ACCEPT_HOUSING, CONFESSOR));
        phase(game, GamePhase.DAY_VOTE);
        assertEquals(2, game.voteCounts().getOrDefault(id(4), 0));
        assertEquals(0, game.voteCounts().getOrDefault(id(5), 0));
        assertTrue(game.voteBallots().isEmpty(), "Les deux voix ne sont pas deux électeurs fictifs");
    }

    @Test
    void theRavenCanMarkTheTavernDespiteItsOrdinaryImmunity() {
        GameSession game = game(Map.of(1, RoleId.RAVEN, 2, RoleId.WEREWOLF, 8, RoleId.WEREWOLF),
                Map.of(3, INNKEEPER));
        turn(game, NightTurn.RAVEN);
        assertTrue(game.eligibleBuildings(id(1), ActionType.RAVEN).contains(INNKEEPER));
        assertTrue(building(game, 1, ActionType.RAVEN, INNKEEPER));
        phase(game, GamePhase.DAY_VOTE);
        assertEquals(2, game.voteCounts().getOrDefault(id(3), 0));
        assertTrue(snapshot(game, INNKEEPER).innkeeperImmunity());
    }
}
