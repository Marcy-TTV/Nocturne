package fr.marcy.nocturne.game;

import fr.marcy.nocturne.role.RoleId;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GameControllerLittleGirlTest {
    private static final UUID GIRL = new UUID(0, 1);
    private static final UUID WOLF = new UUID(0, 2);
    private static final UUID MOTHER = new UUID(0, 3);
    private static final UUID VILLAGER = new UUID(0, 4);

    @Test
    void onlyTheExactCollectivePackTokenAllowsTheLivingGirl() {
        GameSession game = game(RuleProfile.THIERCELIEUX, false);
        assertFalse(GameController.littleGirlEligible(game, game.token(), GIRL));
        until(game, GameControllerLittleGirlTest::pack);
        ActionToken token = game.token();

        assertTrue(GameController.littleGirlEligible(game, token, GIRL));
        assertFalse(GameController.littleGirlEligible(game, null, GIRL));
        assertFalse(GameController.littleGirlEligible(game,
                new ActionToken(token.sessionId(), token.revision() - 1), GIRL));
        assertFalse(GameController.littleGirlEligible(game,
                new ActionToken(UUID.randomUUID(), token.revision()), GIRL));
        assertFalse(GameController.littleGirlEligible(game, token, WOLF));
        assertFalse(GameController.littleGirlEligible(game, token, UUID.randomUUID()));

        assertTrue(game.pause());
        long wake = GameController.littleGirlWakeToken(game);
        assertFalse(GameController.littleGirlEligible(game, game.token(), GIRL));
        assertTrue(game.resume());
        assertFalse(GameController.littleGirlEligible(game, token, GIRL));
        assertTrue(GameController.littleGirlEligible(game, game.token(), GIRL));
        assertEquals(wake, GameController.littleGirlWakeToken(game), "Une pause ne doit pas créer un nouveau réveil.");
        until(game, current -> !pack(current));
        assertFalse(GameController.littleGirlEligible(game, game.token(), GIRL));
    }

    @Test
    void theClassicProfileNeverOpensThePrototype() {
        GameSession game = game(RuleProfile.CLASSIC, false);
        until(game, GameControllerLittleGirlTest::pack);
        assertFalse(GameController.littleGirlEligible(game, game.token(), GIRL));
    }

    @Test
    void theIndividualMotherWakeDoesNotOpenTheCollectiveView() {
        GameSession game = game(RuleProfile.THIERCELIEUX, true);
        until(game, GameControllerLittleGirlTest::pack);
        assertTrue(GameController.littleGirlEligible(game, game.token(), GIRL));
        until(game, current -> current.phase() == GamePhase.NIGHT_ACTIONS
                && current.turn() == NightTurn.POWERFUL_WOLF_MOTHER);
        assertFalse(GameController.littleGirlEligible(game, game.token(), GIRL));
    }

    @Test
    void aDisconnectOrDeathImmediatelyRemovesTheObserver() {
        GameSession game = readyPack();
        var girl = game.participants().get(GIRL);
        girl.connected(false);
        assertFalse(GameController.littleGirlEligible(game, game.token(), GIRL));
        girl.connected(true);
        assertTrue(GameController.littleGirlEligible(game, game.token(), GIRL));
        girl.die();
        assertFalse(GameController.littleGirlEligible(game, game.token(), GIRL));
    }

    @Test
    void infectionAndPowerSuppressionPreventAnOpticalView() {
        GameSession infected = readyPack();
        infected.participants().get(GIRL).infect();
        assertFalse(GameController.littleGirlEligible(infected, infected.token(), GIRL));

        GameSession suppressed = readyPack();
        suppressed.participants().get(GIRL).suppressPowers();
        assertFalse(GameController.littleGirlEligible(suppressed, suppressed.token(), GIRL));
    }

    @Test
    void theActiveBorrowedPowerControlsEligibility() {
        GameSession game = readyPack();
        var girl = game.participants().get(GIRL);
        girl.borrowPower(RoleId.SEER, 2);
        assertFalse(GameController.littleGirlEligible(game, game.token(), GIRL));
        var borrower = game.participants().get(VILLAGER);
        borrower.borrowPower(RoleId.LITTLE_GIRL, 2);
        assertTrue(GameController.littleGirlEligible(game, game.token(), VILLAGER));
        borrower.expireBorrowedPower(2);
        assertFalse(GameController.littleGirlEligible(game, game.token(), VILLAGER));
    }

    @Test
    void theClueAudienceFollowsTheCurrentCampAndConnection() {
        GameSession game = readyPack();
        assertTrue(GameController.littleGirlPackMember(game, WOLF));
        assertFalse(GameController.littleGirlPackMember(game, GIRL));
        assertFalse(GameController.littleGirlPackMember(game, UUID.randomUUID()));
        var wolf = game.participants().get(WOLF);
        wolf.suppressPowers();
        assertTrue(GameController.littleGirlPackMember(game, WOLF));
        wolf.connected(false);
        assertFalse(GameController.littleGirlPackMember(game, WOLF));
        wolf.connected(true);
        wolf.die();
        assertFalse(GameController.littleGirlPackMember(game, WOLF));

        var converted = game.participants().get(VILLAGER);
        converted.joinWolves();
        assertTrue(GameController.littleGirlPackMember(game, VILLAGER));
    }

    @Test
    void thePackWindowSnapshotKeepsLivingDisconnectedWolvesEligibleForReconnect() {
        GameSession game = readyPack();
        var wolf = game.participants().get(WOLF);
        wolf.connected(false);

        assertFalse(GameController.littleGirlPackMember(game, WOLF));
        assertTrue(GameController.littleGirlWolfAligned(game, WOLF));

        wolf.connected(true);
        assertTrue(GameController.littleGirlPackMember(game, WOLF));
    }

    private static GameSession readyPack() {
        GameSession game = game(RuleProfile.THIERCELIEUX, false);
        until(game, GameControllerLittleGirlTest::pack);
        return game;
    }

    private static GameSession game(RuleProfile profile, boolean mother) {
        var game = new GameSession(GameRules.acceleratedDefaults().withRuleProfile(profile), 606L);
        for (int index = 1; index <= 10; index++) {
            UUID id = new UUID(0, index);
            assertTrue(game.join(id, "Habitant " + index));
            assertTrue(game.ready(id, true));
        }
        if (mother) game.start(Map.of(RoleId.WEREWOLF, 1, RoleId.POWERFUL_WOLF_MOTHER, 1, RoleId.VILLAGER, 8),
                Map.of(GIRL, RoleId.VILLAGER, WOLF, RoleId.WEREWOLF,
                        MOTHER, RoleId.POWERFUL_WOLF_MOTHER, VILLAGER, RoleId.VILLAGER));
        else game.start(Map.of(RoleId.WEREWOLF, 2, RoleId.VILLAGER, 8),
                Map.of(GIRL, RoleId.VILLAGER, WOLF, RoleId.WEREWOLF,
                        MOTHER, RoleId.WEREWOLF, VILLAGER, RoleId.VILLAGER));
        // D06 is deliberately not selectable yet: exercise the controller gate without releasing the card.
        game.participants().get(GIRL).assign(RoleId.LITTLE_GIRL);
        return game;
    }

    private static boolean pack(GameSession game) {
        return game.phase() == GamePhase.NIGHT_ACTIONS && game.turn() == NightTurn.PACK;
    }

    private static void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 400; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Étape non atteinte : " + game.phase() + " / " + game.turn());
    }
}
