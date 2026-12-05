package fr.marcy.nocturne.game.action;

import fr.marcy.nocturne.game.RuleProfile;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NightActionResolverTest {
    private final UUID a = new UUID(0, 1), b = new UUID(0, 2), c = new UUID(0, 3);
    private final NightActionResolver resolver = new NightActionResolver();

    @Test void packAndWhiteAttacksResolveSimultaneously() {
        var intentions = new NightActionResolver.Intentions(a, b, Set.of(), Set.of(), Set.of());
        var deaths = resolver.resolve(intentions, Set.of(a, b, c));
        assertEquals(List.of(new NightActionResolver.Death(a, DeathCause.PACK),
                new NightActionResolver.Death(b, DeathCause.WHITE_WOLF)), deaths);
    }

    @Test void guardProtectionStopsBothTypesOfWolfAttacks() {
        var intentions = new NightActionResolver.Intentions(a, b, Set.of(a, b), Set.of(), Set.of());
        assertTrue(resolver.resolve(intentions, Set.of(a, b)).isEmpty());
    }

    @Test void lifePotionStopsThePackAttackOnly() {
        var intentions = new NightActionResolver.Intentions(a, b, Set.of(), Set.of(a, b), Set.of());
        assertEquals(List.of(new NightActionResolver.Death(b, DeathCause.WHITE_WOLF)),
                resolver.resolve(intentions, Set.of(a, b)));
    }

    @Test void poisonIgnoresGuardAndLifePotionAndCannotDuplicateADeath() {
        var intentions = new NightActionResolver.Intentions(a, a, Set.of(a), Set.of(a), Set.of(a));
        assertEquals(List.of(new NightActionResolver.Death(a, DeathCause.POISON)),
                resolver.resolve(intentions, Set.of(a)));
        var overlapping = new NightActionResolver.Intentions(a, a, Set.of(), Set.of(), Set.of(a));
        assertEquals(1, resolver.resolve(overlapping, Set.of(a)).size());
    }

    @Test void officialProfileRetainsDistinctEffectiveAttackCauses() {
        var intentions = new NightActionResolver.Intentions(a, a, Set.of(), Set.of(), Set.of(a));
        var death = resolver.resolve(intentions, Set.of(a), fr.marcy.nocturne.game.RuleProfile.THIERCELIEUX).getFirst();
        assertEquals(Set.of(DeathCause.PACK, DeathCause.WHITE_WOLF, DeathCause.POISON), death.causes());
        assertEquals(DeathCause.POISON, death.cause());
        assertEquals(Set.of(DeathCause.POISON), resolver.resolve(intentions, Set.of(a),
                fr.marcy.nocturne.game.RuleProfile.CLASSIC).getFirst().causes());
    }

    @Test void targetsThatAreAlreadyDeadDoNotDieAgain() {
        var intentions = new NightActionResolver.Intentions(a, b, Set.of(), Set.of(), Set.of(a, c));
        assertTrue(resolver.resolve(intentions, Set.of()).isEmpty());
    }

    @Test void resolvingTheSameSnapshotTwiceIsDeterministicWithoutMutatingIt() {
        var intentions = new NightActionResolver.Intentions(a, b, Set.of(), Set.of(), Set.of(c));
        var alive = Set.of(a, b, c);
        assertEquals(resolver.resolve(intentions, alive), resolver.resolve(intentions, alive));
        assertEquals(3, alive.size());
    }

    @Test void nightsWithoutAnyAttackHaveNoVictim() {
        var intentions = new NightActionResolver.Intentions(null, null, Set.of(), Set.of(), Set.of());
        assertTrue(resolver.resolve(intentions, Set.of(a, b)).isEmpty());
    }

    @Test void originalConstructorLeavesAdvancedAttacksUnset() {
        var intentions = new NightActionResolver.Intentions(a, b, Set.of(), Set.of(), Set.of());
        assertNull(intentions.bigBadVictim());
        assertNull(intentions.colossusVictim());
        assertEquals(resolver.resolve(intentions, Set.of(a, b)),
                resolver.resolve(intentions, Set.of(a, b), RuleProfile.CLASSIC));
    }

    @Test void bigBadConstructorLeavesColossusUnset() {
        var intentions = new NightActionResolver.Intentions(a, b, c, Set.of(), Set.of(), Set.of());
        assertEquals(c, intentions.bigBadVictim());
        assertNull(intentions.colossusVictim());
    }

    @Test void advancedIntentionsCannotChangeTheClassicProfile() {
        var intentions = new NightActionResolver.Intentions(a, b, c, c, Set.of(), Set.of(), Set.of());
        assertEquals(List.of(new NightActionResolver.Death(a, DeathCause.PACK),
                        new NightActionResolver.Death(b, DeathCause.WHITE_WOLF)),
                resolver.resolve(intentions, Set.of(a, b, c), RuleProfile.CLASSIC));
    }

    @Test void allWolfAttacksResolveSimultaneouslyWithTheirOwnCauses() {
        var intentions = new NightActionResolver.Intentions(a, b, c, Set.of(), Set.of(), Set.of());
        assertEquals(List.of(new NightActionResolver.Death(a, DeathCause.PACK),
                        new NightActionResolver.Death(b, DeathCause.WHITE_WOLF),
                        new NightActionResolver.Death(c, DeathCause.BIG_BAD_WOLF)),
                resolver.resolve(intentions, Set.of(a, b, c), RuleProfile.THIERCELIEUX));
    }

    @Test void guardProtectionStopsTheAdditionalBigBadWolfAttack() {
        var intentions = new NightActionResolver.Intentions(null, null, a, Set.of(a), Set.of(), Set.of());
        assertTrue(resolver.resolve(intentions, Set.of(a), RuleProfile.THIERCELIEUX).isEmpty());
    }

    @Test void lifePotionDoesNotStopTheAdditionalBigBadWolfAttack() {
        var intentions = new NightActionResolver.Intentions(a, null, a, Set.of(), Set.of(a), Set.of());
        assertEquals(List.of(new NightActionResolver.Death(a, DeathCause.BIG_BAD_WOLF)),
                resolver.resolve(intentions, Set.of(a), RuleProfile.THIERCELIEUX));
    }

    @Test void overlappingWolfAttacksProduceOneDeathWithEveryEffectiveCause() {
        var intentions = new NightActionResolver.Intentions(a, a, a, Set.of(), Set.of(), Set.of());
        var deaths = resolver.resolve(intentions, Set.of(a), RuleProfile.THIERCELIEUX);
        assertEquals(1, deaths.size());
        assertEquals(DeathCause.PACK, deaths.getFirst().cause());
        assertEquals(Set.of(DeathCause.PACK, DeathCause.WHITE_WOLF, DeathCause.BIG_BAD_WOLF),
                deaths.getFirst().causes());
    }

    @Test void poisonRetainsPriorityWhenAllAdvancedAttacksOverlap() {
        var intentions = new NightActionResolver.Intentions(a, a, a, a, Set.of(), Set.of(), Set.of(a));
        var deaths = resolver.resolve(intentions, Set.of(a), RuleProfile.THIERCELIEUX);
        assertEquals(1, deaths.size());
        assertEquals(DeathCause.POISON, deaths.getFirst().cause());
        assertEquals(Set.of(DeathCause.PACK, DeathCause.WHITE_WOLF, DeathCause.BIG_BAD_WOLF,
                DeathCause.COLOSSUS, DeathCause.POISON), deaths.getFirst().causes());
    }

    @Test void colossusRevengeIgnoresProtectionAndLifePotion() {
        var intentions = new NightActionResolver.Intentions(null, null, null, a, Set.of(a), Set.of(a), Set.of());
        assertEquals(List.of(new NightActionResolver.Death(a, DeathCause.COLOSSUS)),
                resolver.resolve(intentions, Set.of(a), RuleProfile.THIERCELIEUX));
    }

    @Test void blockedWolfAttacksDoNotSurviveAmongColossusCauses() {
        var intentions = new NightActionResolver.Intentions(a, a, a, a, Set.of(a), Set.of(a), Set.of());
        assertEquals(List.of(new NightActionResolver.Death(a, DeathCause.COLOSSUS)),
                resolver.resolve(intentions, Set.of(a), RuleProfile.THIERCELIEUX));
    }

    @Test void advancedAttacksCannotKillPlayersWhoAreAlreadyDead() {
        var intentions = new NightActionResolver.Intentions(null, null, a, b, Set.of(), Set.of(), Set.of());
        assertTrue(resolver.resolve(intentions, Set.of(c), RuleProfile.THIERCELIEUX).isEmpty());
    }

    @Test void advancedSnapshotsAreDefensiveAndDeterministic() {
        var protectedPlayers = new HashSet<UUID>();
        var savedPlayers = new HashSet<UUID>();
        var poisonedPlayers = new HashSet<UUID>();
        var intentions = new NightActionResolver.Intentions(a, b, c, c,
                protectedPlayers, savedPlayers, poisonedPlayers);
        protectedPlayers.add(c);
        savedPlayers.add(a);
        poisonedPlayers.add(b);
        var alive = new HashSet<>(Set.of(a, b, c));
        var deaths = resolver.resolve(intentions, alive, RuleProfile.THIERCELIEUX);
        assertEquals(deaths, resolver.resolve(intentions, alive, RuleProfile.THIERCELIEUX));
        assertEquals(3, deaths.size());
        assertEquals(Set.of(DeathCause.BIG_BAD_WOLF, DeathCause.COLOSSUS), deaths.getLast().causes());
        assertEquals(Set.of(a, b, c), alive);
        assertTrue(intentions.protectedPlayers().isEmpty());
        assertTrue(intentions.savedPlayers().isEmpty());
        assertTrue(intentions.poisonedPlayers().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> intentions.protectedPlayers().add(a));
        assertThrows(UnsupportedOperationException.class, () -> intentions.savedPlayers().add(a));
        assertThrows(UnsupportedOperationException.class, () -> intentions.poisonedPlayers().add(a));
        assertThrows(UnsupportedOperationException.class, () -> deaths.getLast().causes().add(DeathCause.POISON));
    }
}
