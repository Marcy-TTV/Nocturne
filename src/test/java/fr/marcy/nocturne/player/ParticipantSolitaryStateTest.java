package fr.marcy.nocturne.player;

import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ParticipantSolitaryStateTest {
    private Participant participant(int id) {
        return new Participant(new UUID(0, id), "Joueur" + id);
    }

    @Test void aNewParticipantHasNoCharmOrPublicGroupAndAnUnusedJudgeCharge() {
        var player = participant(1);

        assertFalse(player.charmed());
        assertEquals(0, player.sectarianGroup());
        assertTrue(player.judgePowerAvailable());
    }

    @Test void publicGroupsMayBePreparedBeforeTheSecretDealAndRepeatedIdempotently() {
        var player = participant(1);
        player.assignSectarianGroup(2);
        player.assignSectarianGroup(2);
        player.assign(RoleId.ABOMINABLE_SECTARIAN);

        assertEquals(2, player.sectarianGroup());
        assertEquals(RoleId.ABOMINABLE_SECTARIAN, player.role());
    }

    @Test void groupChangesAndInvalidNumbersAreRejectedWithoutChangingMembership() {
        var player = participant(1);
        for (int value : new int[]{Integer.MIN_VALUE, -1, 0, 3, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> player.assignSectarianGroup(value));
        }
        assertEquals(0, player.sectarianGroup());
        player.assignSectarianGroup(1);

        assertThrows(IllegalStateException.class, () -> player.assignSectarianGroup(2));
        assertThrows(IllegalArgumentException.class, () -> player.assignSectarianGroup(0));
        assertEquals(1, player.sectarianGroup());
    }

    @Test void servantAcquiresTheCardWithoutAcquiringItsPreviousOwnersGroup() {
        var servant = participant(1);
        var formerSectarian = participant(2);
        servant.assign(RoleId.DEVOTED_SERVANT);
        formerSectarian.assign(RoleId.ABOMINABLE_SECTARIAN);
        servant.assignSectarianGroup(1);
        formerSectarian.assignSectarianGroup(2);
        servant.replaceRole(formerSectarian.role());

        assertEquals(RoleId.ABOMINABLE_SECTARIAN, servant.role());
        assertEquals(1, servant.sectarianGroup());
        assertEquals(2, formerSectarian.sectarianGroup());
    }

    @Test void infectionBorrowedCardsAndPowerSuppressionKeepPublicMembershipAndCharm() {
        var player = participant(1);
        player.assign(RoleId.DEVOTED_SERVANT);
        player.assignSectarianGroup(2);
        player.charm();
        player.infect();
        player.replaceRole(RoleId.COMEDIAN);
        player.borrowPower(RoleId.SEER, 2);
        player.suppressPowers();
        player.expireBorrowedPower(2);
        player.die();

        assertEquals(2, player.sectarianGroup());
        assertTrue(player.charmed());
        assertTrue(player.infected());
        assertNull(player.powerRole());
    }

    @Test void charmingOneLoverNeverCharmsTheirPartnerOrChangesEitherCard() {
        var first = participant(1);
        var second = participant(2);
        first.assign(RoleId.SEER);
        second.assign(RoleId.WEREWOLF);
        first.link(second.id());
        second.link(first.id());
        first.charm();
        first.charm();

        assertTrue(first.charmed());
        assertFalse(second.charmed());
        assertEquals(RoleId.SEER, first.powerRole());
        assertEquals(RoleId.WEREWOLF, second.powerRole());
    }

    @Test void consumingAJudgeChargeIsIdempotentAndReconnectionDoesNotRearmIt() {
        var player = participant(1);
        player.assign(RoleId.STUTTERING_JUDGE);
        player.consumeJudgePower();
        player.consumeJudgePower();
        player.connected(false);
        player.connected(true);

        assertFalse(player.judgePowerAvailable());
    }

    @Test void freshAcquiredOrBorrowedCardsRenewTheJudgeResourceWithoutRemovingSuppression() {
        var player = participant(1);
        player.assign(RoleId.DEVOTED_SERVANT);
        player.consumeJudgePower();
        player.replaceRole(RoleId.STUTTERING_JUDGE);
        assertTrue(player.judgePowerAvailable());
        player.consumeJudgePower();
        player.suppressPowers();
        player.borrowPower(RoleId.STUTTERING_JUDGE, 3);

        assertTrue(player.judgePowerAvailable());
        assertNull(player.powerRole());
        player.consumeJudgePower();
        player.expireBorrowedPower(3);
        assertFalse(player.judgePowerAvailable());
    }

    @Test void invalidCardChangesDoNotRearmAConsumedJudgeCharge() {
        var player = participant(1);
        player.assign(RoleId.COMEDIAN);
        player.consumeJudgePower();

        assertThrows(NullPointerException.class, () -> player.replaceRole(null));
        assertThrows(NullPointerException.class, () -> player.borrowPower(null, 2));
        assertThrows(IllegalArgumentException.class, () -> player.borrowPower(RoleId.STUTTERING_JUDGE, 0));
        assertFalse(player.judgePowerAvailable());
    }

    @Test void lobbyResetClearsPublicGroupCharmAndJudgeUseBeforeAnotherGame() {
        var player = participant(1);
        player.assign(RoleId.STUTTERING_JUDGE);
        player.assignSectarianGroup(1);
        player.charm();
        player.consumeJudgePower();
        player.connected(false);
        player.reset();

        assertFalse(player.charmed());
        assertEquals(0, player.sectarianGroup());
        assertTrue(player.judgePowerAvailable());
        assertFalse(player.connected());
        player.assignSectarianGroup(2);
        assertEquals(2, player.sectarianGroup());
    }
}
