package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.office.NocturneEvent;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.*;
import java.util.function.Predicate;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises original variants through authenticated session choices, never injected event state. */
class NocturneVariantsGameTest {
    private UUID id(int seat) { return new UUID(0, seat); }
    private GameSession game(long seed, boolean tribunal, Map<Integer, RoleId> overrides) {
        var roles = new HashMap<>(Map.of(1, RoleId.GYPSY, 2, RoleId.WEREWOLF,
                5, RoleId.GUARD, 6, RoleId.SEER, 7, RoleId.WITCH, 8, RoleId.RAVEN,
                9, RoleId.WHITE_WOLF, 10, RoleId.BIG_BAD_WOLF, 11, RoleId.STUTTERING_JUDGE, 12, RoleId.FLUTE_PLAYER));
        roles.putAll(overrides);
        boolean village = roles.get(8) == RoleId.RAVEN;
        var game = new GameSession(new GameRules(Map.of(), 6, 60, false, false,
                false, tribunal, tribunal, RuleProfile.THIERCELIEUX, village).withNocturneVariants(true), seed);
        Map<RoleId, Integer> counts = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (int seat = 1; seat <= 12; seat++) {
            assertTrue(game.join(id(seat), "J" + seat));
            assertTrue(game.ready(id(seat), true));
            var role = roles.getOrDefault(seat, RoleId.VILLAGER);
            pinned.put(id(seat), role); counts.merge(role, 1, Integer::sum);
        }
        if (village) game.start(counts, pinned, Map.of(id(3), fr.marcy.nocturne.game.village.VillageBuilding.FARM_1,
                id(6), fr.marcy.nocturne.game.village.VillageBuilding.FARM_2));
        else game.start(counts, pinned);
        return game;
    }
    private void until(GameSession game, Predicate<GameSession> predicate) {
        for (int i = 0; i < 12000; i++) {
            if (predicate.test(game)) return;
            game.tick();
        }
        fail("Unreached: " + game.phase() + "/" + game.night() + "/" + game.turn());
    }
    private void phase(GameSession game, int day, GamePhase phase) {
        until(game, g -> g.night() == day && g.phase() == phase);
    }
    private void turn(GameSession game, int night, NightTurn turn) {
        until(game, g -> g.night() == night && g.phase() == GamePhase.NIGHT_ACTIONS && g.turn() == turn);
    }
    private boolean act(GameSession game, int seat, ActionType action, int... targets) {
        return game.submit(id(seat), action, Arrays.stream(targets).mapToObj(this::id).toList(), game.token());
    }
    private void elect(GameSession game) {
        until(game, g -> g.phase() == GamePhase.MAYOR_ELECTION);
        for (var voter : game.alive()) assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(3)), game.token()));
        until(game, g -> g.phase() == GamePhase.DAY_DISCUSSION);
        assertEquals(id(3), game.mayor());
    }
    private long seedFor(NocturneEvent event, int day) {
        for (long seed = 0; seed < 2000; seed++) {
            var deck = new ArrayList<>(List.of(NocturneEvent.values()));
            Collections.shuffle(deck, new Random(seed ^ day ^ 0x4556454eL));
            if (deck.subList(0, 3).contains(event)) return seed;
        }
        throw new AssertionError(event);
    }
    private GameSession announced(NocturneEvent event, boolean tribunal, Map<Integer, RoleId> overrides) {
        var actual = new HashMap<>(overrides);
        actual.putIfAbsent(8, event == NocturneEvent.PLUME_LEGERE || event == NocturneEvent.PLUME_MUETTE ? RoleId.RAVEN : RoleId.VILLAGER);
        var game = game(seedFor(event, 3), tribunal, actual);
        elect(game);
        assertTrue(game.chooseVariant(id(3), "appoint:" + id(4), game.token()));
        assertTrue(game.variantChoices(id(4)).isEmpty(), "No event on appointment day");
        if (event == NocturneEvent.RONDE_FIDELE) {
            turn(game, 3, NightTurn.GUARD); assertTrue(act(game, 5, ActionType.PROTECT, 6));
        }
        if (event == NocturneEvent.PLUME_LEGERE || event == NocturneEvent.PLUME_MUETTE) {
            turn(game, 3, NightTurn.RAVEN);
            assertTrue(game.submitBuilding(id(8), ActionType.RAVEN,
                    fr.marcy.nocturne.game.village.VillageBuilding.FARM_2, null, game.token()));
        }
        phase(game, 3, GamePhase.DAY_DISCUSSION);
        assertFalse(game.chooseVariant(id(2), "event:" + event, game.token()));
        assertTrue(game.chooseVariant(id(4), "event:" + event, game.token()));
        assertEquals(event, game.activeNocturneEvent().orElseThrow());
        assertFalse(game.chooseVariant(id(4), "event:" + event, game.token()));
        return game;
    }
    private GameSession announced(NocturneEvent event) { return announced(event, false, Map.of()); }
    private void vote(GameSession game, Map<Integer, Integer> ballots) {
        for (var entry : ballots.entrySet()) assertTrue(act(game, entry.getKey(), ActionType.VOTE, entry.getValue()));
    }

    @ParameterizedTest @EnumSource(NocturneEvent.class)
    void everyEventChangesItsRealSessionRuleAndExpires(NocturneEvent event) {
        GameSession game = announced(event);
        switch (event) {
            case VEILLEE -> assertEquals(150, game.remainingSeconds());
            case CONSEIL_BREF -> assertEquals(100, game.remainingSeconds());
            case SCRUTIN_PATIENT, SABLIER -> {
                phase(game, 3, GamePhase.DAY_VOTE);
                assertEquals(event == NocturneEvent.SABLIER ? 60 : 100, game.remainingSeconds());
            }
            case MEUTE_PATIENTE, MEUTE_PRESSANTE -> {
                turn(game, 4, NightTurn.PACK);
                assertEquals(event == NocturneEvent.MEUTE_PATIENTE ? 40 : 20, game.remainingSeconds());
            }
            case ALCHIMIE_PATIENTE -> {
                turn(game, 4, NightTurn.WITCH); assertEquals(30, game.remainingSeconds());
            }
            case ORACLES_PATIENTS -> {
                turn(game, 4, NightTurn.SEER); assertEquals(25, game.remainingSeconds());
            }
            case EGALITE_CITOYENNE -> {
                phase(game, 3, GamePhase.DAY_VOTE);
                vote(game, Map.of(3, 8, 4, 7, 5, 7));
                until(game, g -> !g.participants().get(id(7)).alive());
                assertTrue(game.participants().get(id(8)).alive());
            }
            case TREVE_EGALITES -> {
                phase(game, 3, GamePhase.DAY_VOTE); vote(game, Map.of(4, 7, 5, 8));
                turn(game, 4, NightTurn.GUARD); assertEquals(12, game.alive().size());
            }
            case CONSEIL_SANS_ARBITRE -> {
                phase(game, 3, GamePhase.DAY_VOTE); vote(game, Map.of(4, 7, 5, 8));
                phase(game, 3, GamePhase.TIE_BREAK);
                assertTrue(game.availableActions(id(4)).contains(ActionType.VOTE));
            }
            case HUMILITE -> {
                phase(game, 3, GamePhase.DAY_VOTE);
                assertFalse(act(game, 5, ActionType.VOTE, 5)); assertTrue(act(game, 5, ActionType.VOTE, 6));
            }
            case CAPITAINE_ABRITE, GARDE_ABRITE -> {
                phase(game, 3, GamePhase.DAY_VOTE);
                int target = event == NocturneEvent.CAPITAINE_ABRITE ? 3 : 4;
                assertFalse(game.eligibleTargets(id(5), ActionType.VOTE).contains(id(target)));
                assertFalse(act(game, 5, ActionType.VOTE, target));
            }
            case RONDE_SOLIDAIRE -> {
                turn(game, 4, NightTurn.GUARD);
                assertFalse(act(game, 5, ActionType.PROTECT, 5)); assertTrue(act(game, 5, ActionType.PROTECT, 6));
            }
            case RONDE_FIDELE -> {
                turn(game, 4, NightTurn.GUARD); assertTrue(act(game, 5, ActionType.PROTECT, 6));
            }
            case PORTE_CAPITAINE, PORTE_GARDE, TALISMAN -> {
                UUID sheltered = event == NocturneEvent.PORTE_CAPITAINE ? id(3)
                        : event == NocturneEvent.PORTE_GARDE ? id(4)
                        : game.drainEvents().stream().filter(e -> e.key().equals("nocturne-talisman"))
                            .map(e -> game.participants().values().stream().filter(p -> p.name().equals(e.values().get("player"))).findFirst().orElseThrow().id()).findFirst().orElseThrow();
                turn(game, 4, NightTurn.PACK);
                assertFalse(game.eligibleTargets(id(2), ActionType.PACK_VOTE).contains(sheltered));
                assertFalse(game.submit(id(2), ActionType.PACK_VOTE, List.of(sheltered), game.token()));
            }
            case TREVE_POISON -> {
                turn(game, 4, NightTurn.PACK); assertTrue(act(game, 2, ActionType.PACK_VOTE, 3));
                assertTrue(act(game, 9, ActionType.PACK_VOTE, 3)); assertTrue(act(game, 10, ActionType.PACK_VOTE, 3));
                turn(game, 4, NightTurn.WITCH);
                assertFalse(game.availableActions(id(7)).contains(ActionType.POISON));
                assertTrue(game.participants().get(id(7)).deathPotion());
                assertTrue(act(game, 7, ActionType.HEAL));
            }
            case GRAND_LOUP_REPOS, LOUP_BLANC_REPOS -> {
                var skipped = event == NocturneEvent.GRAND_LOUP_REPOS ? NightTurn.BIG_BAD_WOLF : NightTurn.WHITE_WOLF;
                while (!(game.night() == 4 && game.phase() == GamePhase.DAWN)) {
                    assertFalse(game.night() == 4 && game.phase() == GamePhase.NIGHT_ACTIONS && game.turn() == skipped);
                    game.tick();
                }
            }
            case PLUME_LEGERE, PLUME_MUETTE -> {
                phase(game, 3, GamePhase.DAY_VOTE);
                assertEquals(event == NocturneEvent.PLUME_LEGERE ? 1 : 0, game.voteCounts().get(id(6)));
            }
            case ORACLE_VOILE -> {
                turn(game, 4, NightTurn.SEER); game.drainEvents(); assertTrue(act(game, 6, ActionType.INSPECT, 2));
                var events = game.drainEvents();
                assertTrue(events.stream().anyMatch(e -> e.key().equals("nocturne-oracle") && e.recipient().equals(id(6)) && e.values().get("answer").equals("Oui")));
                assertFalse(events.stream().anyMatch(e -> e.key().equals("inspect")));
            }
            case MIROIR -> {
                turn(game, 4, NightTurn.SEER); assertTrue(act(game, 6, ActionType.INSPECT, 6));
            }
            case SOIN_ALTRUISTE -> {
                turn(game, 4, NightTurn.PACK);
                for (int wolf : List.of(2, 9, 10)) assertTrue(act(game, wolf, ActionType.PACK_VOTE, 7));
                turn(game, 4, NightTurn.WITCH);
                assertFalse(game.availableActions(id(7)).contains(ActionType.HEAL));
                assertFalse(act(game, 7, ActionType.HEAL)); assertTrue(game.participants().get(id(7)).lifePotion());
            }
            case MELODIE_COURTE -> {
                turn(game, 4, NightTurn.FLUTE_PLAYER);
                assertFalse(act(game, 12, ActionType.CHARM, 3, 4)); assertTrue(act(game, 12, ActionType.CHARM, 3));
            }
            case JUSTICE_UNIQUE -> {
                phase(game, 3, GamePhase.DAY_VOTE);
                assertFalse(act(game, 11, ActionType.SECOND_VOTE)); assertTrue(game.participants().get(id(11)).judgePowerAvailable());
            }
            case BULLETIN_SECRET, BULLETIN_OUVERT -> {
                phase(game, 3, GamePhase.DAY_VOTE);
                assertEquals(event == NocturneEvent.BULLETIN_OUVERT, game.publicVote(event == NocturneEvent.BULLETIN_SECRET));
                game.drainEvents(); assertTrue(act(game, 5, ActionType.VOTE, 6));
                assertEquals(event == NocturneEvent.BULLETIN_OUVERT, game.drainEvents().stream().anyMatch(e -> e.key().equals("vote") && e.recipient() == null));
            }
            case QUORUM -> {
                phase(game, 3, GamePhase.DAY_VOTE); assertTrue(act(game, 3, ActionType.VOTE, 8));
                turn(game, 4, NightTurn.GUARD); assertEquals(12, game.alive().size());
            }
            case MEMOIRE, RESONANCE, MUE, CLOCHE -> {
                var omen = game.drainEvents().stream().filter(e -> e.key().equals("nocturne-omen")).findFirst().orElseThrow();
                assertNull(omen.recipient()); assertEquals(event == NocturneEvent.CLOCHE ? "Oui" : "Non", omen.values().get("answer"));
            }
        }
        phase(game, 4, GamePhase.DAWN);
        assertTrue(game.activeNocturneEvent().isEmpty());
    }

    @Test void spiritAnswerNeedsDeadConsentAndLivingRelayAndSurvivesPauseAndReconnect() {
        GameSession game = game(73, false, Map.of(8, RoleId.VILLAGER));
        turn(game, 1, NightTurn.PACK);
        for (int wolf : List.of(2, 9, 10)) assertTrue(act(game, wolf, ActionType.PACK_VOTE, 4));
        phase(game, 1, GamePhase.DAWN); assertFalse(game.participants().get(id(4)).alive());
        turn(game, 2, NightTurn.GYPSY);
        assertEquals(4, game.variantChoices(id(1)).size()); assertTrue(game.variantChoices(id(3)).isEmpty());
        assertTrue(game.chooseVariant(id(1), "question:0", game.token()));
        ActionToken stale = game.token(); assertTrue(game.pause());
        assertTrue(game.variantChoices(id(1)).isEmpty()); assertTrue(game.resume());
        assertFalse(game.chooseVariant(id(1), "medium:" + id(3), stale));
        game.disconnect(id(1)); assertTrue(game.join(id(1), "J1"));
        assertTrue(game.chooseVariant(id(1), "medium:" + id(3), game.token()));
        phase(game, 2, GamePhase.DAWN); assertEquals(4, game.spiritismCardsRemaining());
        assertEquals("spirit:answer", game.variantChoices(id(4)).getFirst().id());
        assertTrue(game.variantChoices(id(3)).isEmpty());
        assertFalse(game.chooseVariant(id(3), "spirit:relay", game.token()));
        game.drainEvents(); assertTrue(game.chooseVariant(id(4), "spirit:answer", game.token()));
        assertFalse(game.chooseVariant(id(4), "spirit:answer", game.token()));
        assertTrue(game.drainEvents().stream().filter(e -> e.key().equals("spirit-answer")).allMatch(e -> id(3).equals(e.recipient())));
        game.disconnect(id(3)); assertTrue(game.variantChoices(id(3)).isEmpty()); assertTrue(game.join(id(3), "J3"));
        assertTrue(game.chooseVariant(id(3), "spirit:relay", game.token()));
        assertFalse(game.chooseVariant(id(3), "spirit:relay", game.token()));
        assertEquals(1, game.drainEvents().stream().filter(e -> e.key().equals("spirit-public") && e.recipient() == null).count());
    }

    @Test void tribunalDefenseKeepsCaptainProtectedAtTheVerdict() {
        var game = announced(NocturneEvent.CAPITAINE_ABRITE, true, Map.of());
        phase(game, 3, GamePhase.DAY_NOMINATION); vote(game, Map.of(5, 3, 6, 3, 7, 4));
        phase(game, 3, GamePhase.DAY_DEFENSE);
        assertFalse(game.canPlead(id(3)));
        phase(game, 3, GamePhase.DAY_VOTE);
        assertFalse(act(game, 5, ActionType.VOTE, 3));
    }

    private GameSession firstDeath() {
        var game = game(73, false, Map.of(8, RoleId.VILLAGER));
        turn(game, 1, NightTurn.PACK);
        for (int wolf : List.of(2, 9, 10)) assertTrue(act(game, wolf, ActionType.PACK_VOTE, 4));
        phase(game, 1, GamePhase.DAWN);
        return game;
    }
    @Test void fiveConsultationsConsumeFiveDifferentGroupsAndDisconnectedDeadCanRemainSilent() {
        var game = firstDeath();
        var questions = new HashSet<String>();
        for (int night = 2; night <= 6; night++) {
            turn(game, night, NightTurn.GYPSY);
            assertTrue(questions.add(game.variantChoices(id(1)).getFirst().title()));
            assertTrue(game.chooseVariant(id(1), "question:0", game.token()));
            assertTrue(game.chooseVariant(id(1), "medium:" + id(6), game.token()));
            phase(game, night, GamePhase.DAWN);
            assertEquals(6 - night, game.spiritismCardsRemaining());
            game.drainEvents();
            if (night == 2) {
                game.disconnect(id(4));
                assertTrue(game.variantChoices(id(4)).isEmpty());
            }
            int currentNight = night;
            until(game, g -> g.night() == currentNight && g.phase() != GamePhase.DAWN);
            assertEquals(1, game.drainEvents().stream().filter(e -> e.key().equals("spirit-silence")).count());
            if (night == 2) assertTrue(game.join(id(4), "J4"));
        }
        phase(game, 7, GamePhase.DAWN);
        assertEquals(0, game.spiritismCardsRemaining());
        assertTrue(game.variantChoices(id(1)).isEmpty());
    }
    @Test void deadMediumConsumesTheGroupButNeverReceivesTheAnswerOrPublishes() {
        var game = firstDeath();
        turn(game, 2, NightTurn.PACK);
        for (int wolf : List.of(2, 9, 10)) assertTrue(act(game, wolf, ActionType.PACK_VOTE, 6));
        turn(game, 2, NightTurn.GYPSY);
        assertTrue(game.chooseVariant(id(1), "question:0", game.token()));
        assertTrue(game.chooseVariant(id(1), "medium:" + id(6), game.token()));
        game.drainEvents(); phase(game, 2, GamePhase.DAWN);
        assertEquals(4, game.spiritismCardsRemaining());
        assertTrue(game.variantChoices(id(4)).isEmpty());
        assertTrue(game.drainEvents().stream().noneMatch(e -> e.key().equals("spirit-answer") || e.key().equals("spirit-public")));
    }
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void servantKeepsItsOwnOfficeWithoutCopyingTheCondemnedOfficeOrResettingTheDeck(boolean servantIsCrier) {
        var game = game(73, false, Map.of(5, RoleId.DEVOTED_SERVANT, 8, RoleId.VILLAGER));
        elect(game);
        int crier = servantIsCrier ? 5 : 1;
        assertTrue(game.chooseVariant(id(3), "appoint:" + id(crier), game.token()));
        phase(game, 1, GamePhase.DAY_VOTE);
        for (var voter : game.alive()) assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(1)), game.token()));
        phase(game, 1, GamePhase.SERVANT_CHOICE); assertTrue(act(game, 5, ActionType.SERVE));
        turn(game, 2, NightTurn.GYPSY);
        assertEquals(RoleId.GYPSY, game.participants().get(id(5)).role());
        assertEquals(servantIsCrier ? Optional.of(id(5)) : Optional.empty(), game.townCrier());
        assertEquals(5, game.spiritismCardsRemaining());
        assertTrue(game.chooseVariant(id(5), "question:0", game.token()));
        assertTrue(game.chooseVariant(id(5), "medium:" + id(6), game.token()));
        phase(game, 2, GamePhase.DAWN); assertEquals(4, game.spiritismCardsRemaining());
    }

    @Test void inheritedGypsyNeverRestoresAnAlreadyConsumedGroup() {
        var game = game(73, false, Map.of(5, RoleId.DEVOTED_SERVANT, 8, RoleId.VILLAGER));
        turn(game, 1, NightTurn.PACK);
        for (int wolf : List.of(2, 9, 10)) assertTrue(act(game, wolf, ActionType.PACK_VOTE, 4));
        turn(game, 2, NightTurn.GYPSY);
        String spentQuestion = game.variantChoices(id(1)).getFirst().title();
        assertTrue(game.chooseVariant(id(1), "question:0", game.token()));
        assertTrue(game.chooseVariant(id(1), "medium:" + id(6), game.token()));
        phase(game, 2, GamePhase.DAWN);
        assertEquals(4, game.spiritismCardsRemaining());
        phase(game, 2, GamePhase.DAY_VOTE);
        for (var voter : game.alive()) assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(1)), game.token()));
        phase(game, 2, GamePhase.SERVANT_CHOICE);
        assertTrue(act(game, 5, ActionType.SERVE));
        turn(game, 3, NightTurn.GYPSY);
        assertEquals(4, game.spiritismCardsRemaining());
        assertNotEquals(spentQuestion, game.variantChoices(id(5)).getFirst().title());
        assertTrue(game.chooseVariant(id(5), "question:0", game.token()));
        assertTrue(game.chooseVariant(id(5), "medium:" + id(6), game.token()));
        phase(game, 3, GamePhase.DAWN);
        assertEquals(3, game.spiritismCardsRemaining());
    }
}
