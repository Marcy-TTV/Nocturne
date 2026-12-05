package fr.marcy.nocturne.game.village;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Pure, session-local coordinator for public Village powers and logical fire.
 * The engine opens each window at its documented point in the real phase chain,
 * authorizes secret characters and applies the returned death/reveal intents.
 * This coordinator never reads a character card, kills a player, reveals an
 * identity, changes Minecraft blocks or fabricates an observation for the Baker.
 * Use on the engine's owning thread, applying accepted intents before continuing.
 */
public final class VillageActions {
    private final VillageHousing housing;
    private Window window = Window.CLOSED;
    private PendingVerdict verdict;
    private UUID bakerObserver;
    private int lastBakerNight;
    private PyromaniacTurn pyromaniacTurn;
    private PyromaniacPower pyromaniacPower;

    public VillageActions(VillageHousing housing) {
        this.housing = Objects.requireNonNull(housing, "housing");
    }

    public Window window() { return window; }

    public boolean openDay() {
        if (window != Window.CLOSED) return false;
        window = Window.DAY;
        return true;
    }

    /** An unresolved verdict must be finished explicitly, never silently discarded. */
    public boolean closeWindow() {
        if (window == Window.CLOSED || window == Window.VERDICT_BEFORE_REVEAL) return false;
        window = Window.CLOSED;
        bakerObserver = null;
        pyromaniacTurn = null;
        pyromaniacPower = null;
        return true;
    }

    /**
     * Opens the post-vote, pre-reveal opportunity. Pardon comes before the
     * Servant, card revelation, death reactions, succession and victory checks.
     */
    public boolean openVerdictAfterVote(UUID condemned) {
        Objects.requireNonNull(condemned, "condemned");
        if (window != Window.DAY || !living(condemned)) return false;
        verdict = new PendingVerdict(condemned);
        window = Window.VERDICT_BEFORE_REVEAL;
        return true;
    }

    /** Confession remains legal after a vote has designated its living target. */
    public ActionResult<ConfessionIntent> confess(UUID confessor, UUID target) {
        Objects.requireNonNull(confessor, "confessor");
        Objects.requireNonNull(target, "target");
        if (!daytime()) return refused(Status.WRONG_WINDOW);
        if (!hasProfession(confessor, VillageProfession.CONFESSOR)) return refused(Status.INELIGIBLE_ACTOR);
        if (!living(target)) return refused(Status.INELIGIBLE_TARGET);
        if (!housing.consumeBuildingPower(confessor)) return refused(Status.POWER_UNAVAILABLE);
        return accepted(new ConfessionIntent(confessor, target));
    }

    /**
     * The engine supplies the current wolf judgment, including its transformation
     * convention. UNRESOLVED consumes nothing instead of guessing from a role's
     * name, original faction or appearance. Only a living resident can be shaved.
     */
    public ActionResult<BarberIntent> shave(UUID barber, UUID target, WolfJudgment judgment) {
        Objects.requireNonNull(barber, "barber");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(judgment, "judgment");
        if (!daytime()) return refused(Status.WRONG_WINDOW);
        if (!hasProfession(barber, VillageProfession.BARBER)) return refused(Status.INELIGIBLE_ACTOR);
        if (!housing.isHoused(target)) return refused(Status.INELIGIBLE_TARGET);
        if (judgment == WolfJudgment.UNRESOLVED) return refused(Status.TARGET_FACTS_UNRESOLVED);
        if (!housing.consumeBuildingPower(barber)) return refused(Status.POWER_UNAVAILABLE);
        var deaths = new ArrayList<DeathIntent>(2);
        deaths.add(new DeathIntent(target, DeathReason.BARBER_EXECUTION));
        if (judgment == WolfJudgment.NOT_WOLF) deaths.add(new DeathIntent(barber, DeathReason.BARBER_BACKLASH));
        return accepted(new BarberIntent(barber, target, deaths));
    }

    public ActionResult<PardonRequest> requestPardon(UUID requester) {
        Objects.requireNonNull(requester, "requester");
        if (window != Window.VERDICT_BEFORE_REVEAL) return refused(Status.WRONG_WINDOW);
        if (!verdict.condemned.equals(requester) || !living(requester)) return refused(Status.INELIGIBLE_ACTOR);
        if (verdict.pardoned) return refused(Status.PARDON_ALREADY_GRANTED);
        if (verdict.pardonRequested) return refused(Status.PARDON_ALREADY_REQUESTED);
        verdict.pardonRequested = true;
        return accepted(new PardonRequest(requester));
    }

    /** The Castellan may be the condemned person and pardon themselves. */
    public ActionResult<PardonIntent> pardon(UUID castellan) {
        Objects.requireNonNull(castellan, "castellan");
        if (window != Window.VERDICT_BEFORE_REVEAL) return refused(Status.WRONG_WINDOW);
        if (!hasProfession(castellan, VillageProfession.CASTELLAN)) return refused(Status.INELIGIBLE_ACTOR);
        if (!living(verdict.condemned)) return refused(Status.INELIGIBLE_TARGET);
        if (verdict.pardoned) return refused(Status.PARDON_ALREADY_GRANTED);
        if (!verdict.pardonRequested) return refused(Status.PARDON_NOT_REQUESTED);
        if (!housing.consumeBuildingPower(castellan)) return refused(Status.POWER_UNAVAILABLE);
        verdict.pardoned = true;
        return accepted(new PardonIntent(castellan, verdict.condemned));
    }

    /**
     * Closes the grace opportunity and returns the disposition before any card
     * is revealed. A pardoned disposition must bypass Servant/reveal/death.
     */
    public Optional<VerdictResolution> finishVerdictBeforeReveal() {
        if (window != Window.VERDICT_BEFORE_REVEAL) return Optional.empty();
        var resolution = new VerdictResolution(verdict.condemned, verdict.pardoned);
        verdict = null;
        window = Window.DAY;
        return Optional.of(resolution);
    }

    /**
     * Called immediately after the Wolves fall asleep, not at an arbitrary point
     * in the night. The intent contains no wolf IDs, card list or invented clue.
     * The engine controls the brief physical observation and closes the window;
     * its duration and human-client rendering are intentionally not fabricated.
     */
    public ActionResult<BakerObservation> openBakerObservationAfterWolvesSleep(int night) {
        if (window != Window.CLOSED) return refused(Status.WRONG_WINDOW);
        if (night < 1) return refused(Status.INVALID_NIGHT);
        if (night <= lastBakerNight) return refused(Status.OBSERVATION_ALREADY_USED);
        Optional<UUID> observer = housing.occupantOf(VillageBuilding.BAKER);
        if (observer.isEmpty()) return refused(Status.INELIGIBLE_ACTOR);
        lastBakerNight = night;
        bakerObserver = observer.get();
        window = Window.BAKER_OBSERVATION;
        return accepted(new BakerObservation(bakerObserver, night));
    }

    public Optional<UUID> activeBakerObserver() {
        return window == Window.BAKER_OBSERVATION
            ? Optional.ofNullable(bakerObserver).filter(observer -> hasProfession(observer, VillageProfession.BAKER))
            : Optional.empty();
    }

    /**
     * Secret-role authorization belongs to the caller. The separate power token
     * belongs to that card's state, not the actor UUID; the engine can transfer
     * the same token when its role-inheritance rules require preserving usage.
     */
    public ActionResult<PyromaniacTurn> openPyromaniacWindow(UUID actor, int night, PyromaniacPower power) {
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(power, "power");
        if (window != Window.CLOSED) return refused(Status.WRONG_WINDOW);
        if (night < 1) return refused(Status.INVALID_NIGHT);
        if (!living(actor)) return refused(Status.INELIGIBLE_ACTOR);
        if (!power.available()) return refused(Status.POWER_UNAVAILABLE);
        pyromaniacTurn = new PyromaniacTurn(actor, night);
        pyromaniacPower = power;
        window = Window.PYROMANIAC;
        return accepted(pyromaniacTurn);
    }

    /**
     * Burns only logical housing. The caller supplies the remaining effective
     * collective predation cause and its responsible wolves at the chosen rules
     * checkpoint; poison, special attacks and other death causes are not inputs
     * and cannot be canceled here. Their ordering is the engine's responsibility.
     */
    public ActionResult<FireResolution> ignite(UUID actor, VillageBuilding building,
                                                PackPredationSnapshot predation) {
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(building, "building");
        Objects.requireNonNull(predation, "predation");
        if (window != Window.PYROMANIAC) return refused(Status.WRONG_WINDOW);
        if (!pyromaniacTurn.actor().equals(actor) || !living(actor)) return refused(Status.INELIGIBLE_ACTOR);
        if (!pyromaniacPower.available()) return refused(Status.POWER_UNAVAILABLE);
        Optional<VillageHousing.BurnResult> burn = housing.burn(building);
        if (burn.isEmpty()) return refused(Status.BUILDING_DESTROYED);
        pyromaniacPower.consume();
        Optional<UUID> saved = burn.get().displacedOccupant().filter(predation.effectiveVictims()::contains);
        Optional<DeathIntent> retaliation = saved.flatMap(victim ->
            housing.firstLivingToRight(victim, predation.responsibleWolves()))
            .map(wolf -> new DeathIntent(wolf, DeathReason.PYROMANIAC_RETALIATION));
        var resolution = new FireResolution(actor, building, burn.get().displacedOccupant(), saved, retaliation);
        closeWindow();
        return accepted(resolution);
    }

    private boolean daytime() { return window == Window.DAY || window == Window.VERDICT_BEFORE_REVEAL; }

    private boolean living(UUID player) { return housing.isHoused(player) || housing.isVagabond(player); }

    private boolean hasProfession(UUID player, VillageProfession profession) {
        return housing.professionOf(player).orElse(null) == profession;
    }

    private static <T> ActionResult<T> accepted(T intent) {
        return new ActionResult<>(Status.ACCEPTED, Optional.of(intent));
    }

    private static <T> ActionResult<T> refused(Status status) {
        return new ActionResult<>(status, Optional.empty());
    }

    public enum Window { CLOSED, DAY, VERDICT_BEFORE_REVEAL, BAKER_OBSERVATION, PYROMANIAC }

    public enum Status {
        ACCEPTED, WRONG_WINDOW, INVALID_NIGHT, INELIGIBLE_ACTOR, INELIGIBLE_TARGET,
        POWER_UNAVAILABLE, TARGET_FACTS_UNRESOLVED, PARDON_NOT_REQUESTED,
        PARDON_ALREADY_REQUESTED, PARDON_ALREADY_GRANTED, OBSERVATION_ALREADY_USED,
        BUILDING_DESTROYED
    }

    public enum WolfJudgment { WOLF, NOT_WOLF, UNRESOLVED }

    public enum DeathReason { BARBER_EXECUTION, BARBER_BACKLASH, PYROMANIAC_RETALIATION }

    public record ActionResult<T>(Status status, Optional<T> intent) {
        public ActionResult {
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(intent, "intent");
            if ((status == Status.ACCEPTED) != intent.isPresent()) {
                throw new IllegalArgumentException("Seule une action acceptée produit une intention.");
            }
        }

        public boolean accepted() { return status == Status.ACCEPTED; }
    }

    /** Only the viewer may receive the current card from the engine. */
    public record ConfessionIntent(UUID viewer, UUID target) { }

    public record DeathIntent(UUID player, DeathReason reason) { }

    public record BarberIntent(UUID barber, UUID target, List<DeathIntent> deaths) {
        public BarberIntent { deaths = List.copyOf(deaths); }
    }

    public record PardonRequest(UUID condemned) { }

    public record PardonIntent(UUID castellan, UUID condemned) { }

    public record VerdictResolution(UUID condemned, boolean pardoned) { }

    public record BakerObservation(UUID observer, int night) { }

    public record PyromaniacTurn(UUID actor, int night) { }

    public record PackPredationSnapshot(Set<UUID> effectiveVictims, Set<UUID> responsibleWolves) {
        public PackPredationSnapshot {
            effectiveVictims = Set.copyOf(effectiveVictims);
            responsibleWolves = Set.copyOf(responsibleWolves);
        }

        public static PackPredationSnapshot none() { return new PackPredationSnapshot(Set.of(), Set.of()); }
    }

    public record FireResolution(UUID actor, VillageBuilding building, Optional<UUID> displacedResident,
                                 Optional<UUID> canceledCollectivePredationVictim,
                                 Optional<DeathIntent> retaliation) { }

    /** No reset method: the Bonesetter cannot recharge a secret Pyromaniac power. */
    public static final class PyromaniacPower {
        private boolean available;

        public PyromaniacPower() { this(true); }

        public PyromaniacPower(boolean available) { this.available = available; }

        public boolean available() { return available; }

        private void consume() { available = false; }
    }

    private static final class PendingVerdict {
        private final UUID condemned;
        private boolean pardonRequested;
        private boolean pardoned;

        private PendingVerdict(UUID condemned) { this.condemned = condemned; }
    }
}
