package fr.marcy.nocturne.player;

import fr.marcy.nocturne.role.Camp;
import fr.marcy.nocturne.role.RoleId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ParticipantTest {
    private static final UUID ID = new UUID(0, 1);
    private static final UUID LOVER = new UUID(0, 2);

    @Test
    void newParticipantHasNoSecretIdentityOrCampBeforeTheDeal() {
        var player = participant();
        assertNull(player.initialRole());
        assertNull(player.role());
        assertNull(player.activeCamp());
        assertNull(player.powerRole());
        assertFalse(player.wolfAligned());
        assertFalse(player.infected());
        assertTrue(player.alive());
        assertTrue(player.connected());
        assertFalse(player.ready());
        assertTrue(player.powersActive());
        assertTrue(player.lifePotion());
        assertTrue(player.deathPotion());
        assertTrue(player.foxPowerAvailable());
    }

    @Test
    void originalClassicCardsKeepTheirCampAndPowerAtTheDeal() {
        for (RoleId role : new RoleId[]{RoleId.VILLAGER, RoleId.WEREWOLF, RoleId.SEER,
                RoleId.WITCH, RoleId.GUARD, RoleId.HUNTER, RoleId.CUPID, RoleId.RAVEN,
                RoleId.WHITE_WOLF, RoleId.JESTER}) {
            var player = participant();
            player.assign(role);
            assertEquals(role, player.initialRole());
            assertEquals(role, player.role());
            assertEquals(role, player.powerRole());
            assertEquals(role.camp(), player.activeCamp());
            assertEquals(role.isWolf(), player.wolfAligned());
            assertFalse(player.infected());
        }
    }

    @Test
    void assigningStillDoesNotResetExistingClassicPersonalState() {
        var player = participant();
        player.consumeLife();
        player.consumeDeath();
        player.suppressPowers();
        player.resistWolfAttack();
        player.revealIdiot();
        player.link(LOVER);
        player.recordVote();
        player.ready(true);
        player.connected(false);
        player.die();
        player.assign(RoleId.WITCH);
        assertEquals(RoleId.WITCH, player.initialRole());
        assertEquals(RoleId.WITCH, player.role());
        assertNull(player.powerRole());
        assertFalse(player.lifePotion());
        assertFalse(player.deathPotion());
        assertFalse(player.powersActive());
        assertFalse(player.alive());
        assertFalse(player.connected());
        assertTrue(player.ready());
        assertTrue(player.idiotRevealed());
        assertEquals(1, player.resistedWolfAttacks());
        assertEquals(LOVER, player.lover());
        assertEquals(1, player.votesCast());
    }

    @Test
    void infectionChangesAlignmentWithoutReplacingTheCardOrItsPower() {
        var player = participant();
        player.assign(RoleId.WITCH);
        player.infect();
        assertEquals(RoleId.WITCH, player.initialRole());
        assertEquals(RoleId.WITCH, player.role());
        assertEquals(RoleId.WITCH, player.powerRole());
        assertEquals(Camp.WOLVES, player.activeCamp());
        assertTrue(player.wolfAligned());
        assertTrue(player.infected());
        player.suppressPowers();
        assertNull(player.powerRole());
        assertTrue(player.infected());
        assertTrue(player.wolfAligned());
    }

    @Test
    void voluntaryConversionIsNotInfectionAndDoesNotChangeTheCard() {
        var player = participant();
        player.assign(RoleId.WILD_CHILD);
        player.joinWolves();
        assertEquals(RoleId.WILD_CHILD, player.initialRole());
        assertEquals(RoleId.WILD_CHILD, player.role());
        assertEquals(RoleId.WILD_CHILD, player.powerRole());
        assertTrue(player.wolfAligned());
        assertFalse(player.infected());
        player.replaceRole(RoleId.SEER);
        assertEquals(Camp.VILLAGE, player.activeCamp());
        assertFalse(player.wolfAligned());
    }

    @Test
    void borrowedReactionExpiresAtTheStartOfItsAbsoluteNightWithoutChangingIdentity() {
        var player = participant();
        player.assign(RoleId.COMEDIAN);
        player.borrowPower(RoleId.HUNTER, 3);
        assertEquals(RoleId.COMEDIAN, player.initialRole());
        assertEquals(RoleId.COMEDIAN, player.role());
        assertEquals(Camp.VILLAGE, player.activeCamp());
        assertEquals(RoleId.HUNTER, player.powerRole());
        player.expireBorrowedPower(2);
        assertEquals(RoleId.HUNTER, player.powerRole());
        player.expireBorrowedPower(3);
        assertEquals(RoleId.COMEDIAN, player.powerRole());
        player.expireBorrowedPower(4);
        assertEquals(RoleId.COMEDIAN, player.powerRole());
        player.borrowPower(RoleId.WEREWOLF, 5);
        assertFalse(player.wolfAligned());
        player.expireBorrowedPower(9);
        assertEquals(RoleId.COMEDIAN, player.powerRole());
    }

    @Test
    void suppressedPowerCannotBeRestoredByBorrowingOrCardReplacement() {
        var player = participant();
        player.assign(RoleId.COMEDIAN);
        player.borrowPower(RoleId.HUNTER, 2);
        player.suppressPowers();
        assertNull(player.powerRole());
        player.borrowPower(RoleId.SEER, 3);
        assertNull(player.powerRole());
        player.expireBorrowedPower(3);
        assertNull(player.powerRole());
        player.replaceRole(RoleId.WITCH);
        assertFalse(player.powersActive());
        assertNull(player.powerRole());
    }

    @Test
    void newCardRenewsOnlyPersonalPowerResourcesAndKeepsTheOriginalIdentity() {
        var player = participant();
        player.assign(RoleId.DEVOTED_SERVANT);
        player.consumeLife();
        player.consumeDeath();
        player.exhaustFoxPower();
        player.resistWolfAttack();
        player.revealIdiot();
        player.borrowPower(RoleId.SEER, 4);
        player.link(LOVER);
        player.recordVote();
        player.ready(true);
        player.connected(false);
        player.die();
        player.replaceRole(RoleId.WITCH);
        assertEquals(RoleId.DEVOTED_SERVANT, player.initialRole());
        assertEquals(RoleId.WITCH, player.role());
        assertEquals(RoleId.WITCH, player.powerRole());
        assertEquals(Camp.VILLAGE, player.activeCamp());
        assertTrue(player.lifePotion());
        assertTrue(player.deathPotion());
        assertTrue(player.foxPowerAvailable());
        assertEquals(0, player.resistedWolfAttacks());
        assertFalse(player.idiotRevealed());
        assertFalse(player.alive());
        assertFalse(player.connected());
        assertTrue(player.ready());
        assertEquals(LOVER, player.lover());
        assertEquals(1, player.votesCast());
        assertEquals(ID, player.id());
        assertEquals("Aurore", player.name());
    }

    @Test
    void replacingAnInfectedCardCannotWashAwayItsPersonalInfection() {
        var player = participant();
        player.assign(RoleId.DEVOTED_SERVANT);
        player.infect();
        player.replaceRole(RoleId.WITCH);
        assertEquals(RoleId.DEVOTED_SERVANT, player.initialRole());
        assertEquals(RoleId.WITCH, player.role());
        assertEquals(RoleId.WITCH, player.powerRole());
        assertTrue(player.infected());
        assertEquals(Camp.WOLVES, player.activeCamp());
        player.replaceRole(RoleId.FLUTE_PLAYER);
        assertTrue(player.infected());
        assertTrue(player.wolfAligned());
    }

    @Test
    void replacingAnOrdinaryCardUsesTheNewCardsCamp() {
        var player = participant();
        player.assign(RoleId.THIEF);
        player.replaceRole(RoleId.WEREWOLF);
        assertTrue(player.wolfAligned());
        assertFalse(player.infected());
        player.replaceRole(RoleId.FLUTE_PLAYER);
        assertEquals(Camp.NEUTRAL, player.activeCamp());
        assertFalse(player.wolfAligned());
        assertEquals(RoleId.THIEF, player.initialRole());
    }

    @Test
    void invalidCardAndLoanChangesFailBeforeChangingAnExistingLoan() {
        var player = participant();
        assertThrows(IllegalStateException.class, player::infect);
        assertThrows(IllegalStateException.class, player::joinWolves);
        assertThrows(IllegalStateException.class, () -> player.replaceRole(RoleId.SEER));
        assertThrows(IllegalStateException.class, () -> player.borrowPower(RoleId.SEER, 2));
        player.assign(RoleId.COMEDIAN);
        player.borrowPower(RoleId.HUNTER, 3);
        assertThrows(NullPointerException.class, () -> player.replaceRole(null));
        assertThrows(NullPointerException.class, () -> player.borrowPower(null, 3));
        assertThrows(IllegalArgumentException.class, () -> player.borrowPower(RoleId.SEER, 0));
        assertThrows(IllegalArgumentException.class, () -> player.borrowPower(RoleId.SEER, -1));
        assertThrows(IllegalArgumentException.class, () -> player.expireBorrowedPower(-1));
        assertEquals(RoleId.COMEDIAN, player.role());
        assertEquals(RoleId.HUNTER, player.powerRole());
    }

    @Test
    void lobbyResetClearsEveryGameIdentityAndEffectButKeepsPresentationAndConnection() {
        var player = participant();
        player.assign(RoleId.DEVOTED_SERVANT);
        player.infect();
        player.replaceRole(RoleId.COMEDIAN);
        player.borrowPower(RoleId.HUNTER, 2);
        player.consumeLife();
        player.consumeDeath();
        player.exhaustFoxPower();
        player.suppressPowers();
        player.revealIdiot();
        player.resistWolfAttack();
        player.link(LOVER);
        player.recordVote();
        player.ready(true);
        player.connected(false);
        player.name("Camille");
        player.die();
        player.reset();
        assertNull(player.initialRole());
        assertNull(player.role());
        assertNull(player.activeCamp());
        assertNull(player.powerRole());
        assertFalse(player.wolfAligned());
        assertFalse(player.infected());
        assertTrue(player.alive());
        assertFalse(player.ready());
        assertFalse(player.connected());
        assertTrue(player.lifePotion());
        assertTrue(player.deathPotion());
        assertTrue(player.foxPowerAvailable());
        assertTrue(player.powersActive());
        assertFalse(player.idiotRevealed());
        assertEquals(0, player.resistedWolfAttacks());
        assertNull(player.lover());
        assertEquals(0, player.votesCast());
        assertEquals(ID, player.id());
        assertEquals("Camille", player.name());
        player.assign(RoleId.SEER);
        player.expireBorrowedPower(2);
        assertEquals(RoleId.SEER, player.initialRole());
        assertEquals(RoleId.SEER, player.powerRole());
        assertFalse(player.wolfAligned());
    }

    private static Participant participant() {
        return new Participant(ID, "Aurore");
    }
}
