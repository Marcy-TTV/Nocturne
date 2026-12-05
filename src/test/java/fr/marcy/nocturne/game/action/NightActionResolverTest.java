package fr.marcy.nocturne.game.action;

import org.junit.jupiter.api.Test;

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
}
