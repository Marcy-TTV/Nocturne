package fr.marcy.nocturne.game.office;

import fr.marcy.nocturne.game.RuleProfile;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Public functions belonging to people, independently of their secret cards.
 * Captain election and succession remain decisions of the game engine; this
 * model records their outcome and enforces the Town Crier's appointment rules.
 *
 * <p>Source: Le Pacte, p. 23. The Town Crier requires actual Event cards other
 * than Spiritism. This class supplies no cards or substitute event effects.
 * {@link #recordEventAnnouncement(UUID)} may only follow an event validated and
 * applied by the event module. The function must remain disabled in a playable
 * session until that module and its exact selection of cards are available.
 */
public final class PublicOffices {
    private final boolean townCrierEnabled;
    private final Set<UUID> living = new LinkedHashSet<>();
    private UUID captain;
    private UUID townCrier;
    private int day = -1;
    private int appointmentDay = -1;
    private boolean beforeVote;
    private boolean eventAnnounced;
    private boolean eventReplacementAvailable;
    private boolean newCaptainMayReplace;

    public PublicOffices(RuleProfile profile, boolean townCrierEnabled, Collection<UUID> participants) {
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(participants, "participants");
        if (townCrierEnabled && profile != RuleProfile.THIERCELIEUX) {
            throw new IllegalArgumentException("Le Garde Champêtre appartient au profil Thiercelieux.");
        }
        this.townCrierEnabled = townCrierEnabled;
        for (UUID participant : participants) {
            if (!living.add(Objects.requireNonNull(participant, "participant"))) {
                throw new IllegalArgumentException("Une personne ne peut occuper deux places.");
            }
        }
    }

    public boolean townCrierEnabled() { return townCrierEnabled; }
    public Optional<UUID> captain() { return Optional.ofNullable(captain); }
    public Optional<UUID> townCrier() { return Optional.ofNullable(townCrier); }

    /** Opens the morning's nomination window, including the opening day zero. */
    public void startDay(int nextDay) {
        if (nextDay < 0 || nextDay <= day) {
            throw new IllegalArgumentException("La journée doit avancer sans rouvrir un scrutin terminé.");
        }
        day = nextDay;
        beforeVote = true;
        eventAnnounced = false;
        eventReplacementAvailable = false;
    }

    /** A second vote on the same day does not reopen appointments. */
    public void closeForVillageVote() {
        beforeVote = false;
        eventAnnounced = false;
        eventReplacementAvailable = false;
        newCaptainMayReplace = false;
    }

    /**
     * Records a living elected or designated Captain. An elected Town Crier
     * immediately vacates the incompatible function and appoints someone else
     * during the next open daytime window. Other Captains may keep or replace
     * the existing Town Crier without waiting for another event announcement.
     */
    public boolean recordCaptain(UUID elected) {
        if (elected == null || !living.contains(elected) || elected.equals(captain)) return false;
        captain = elected;
        newCaptainMayReplace = true;
        if (elected.equals(townCrier)) clearTownCrier();
        return true;
    }

    /**
     * Retirement without death, such as a revealed Idiot or a Captain Servant
     * acquiring another card. The caller resolves the appropriate succession;
     * the Town Crier is never cloned or retired by a change of secret identity.
     */
    public boolean retireCaptain(UUID holder) {
        if (holder == null || !holder.equals(captain)) return false;
        captain = null;
        newCaptainMayReplace = false;
        return true;
    }

    /** Actual death vacates a function; disconnecting or changing cards does not. */
    public boolean recordDeath(UUID player) {
        if (player == null || !living.remove(player)) return false;
        if (player.equals(townCrier)) clearTownCrier();
        retireCaptain(player);
        return true;
    }

    /** Stable public candidates; the caller still supplies its session token. */
    public List<UUID> eligibleTownCriers(UUID actor) {
        if (!canAppointTownCrier(actor)) return List.of();
        return living.stream().filter(player -> !player.equals(captain) && !player.equals(townCrier)).toList();
    }

    public boolean canAppointTownCrier(UUID actor) {
        return townCrierEnabled && beforeVote && actor != null && actor.equals(captain)
            && living.contains(actor) && (townCrier == null || newCaptainMayReplace || eventReplacementAvailable);
    }

    /**
     * Atomic appointment/replacement: an invalid or repeated choice preserves
     * the previous holder and the Captain's remaining right to choose.
     */
    public boolean appointTownCrier(UUID actor, UUID target) {
        if (!canAppointTownCrier(actor) || target == null || !living.contains(target)
            || target.equals(captain) || target.equals(townCrier)) return false;
        townCrier = target;
        appointmentDay = day;
        newCaptainMayReplace = false;
        eventReplacementAvailable = false;
        return true;
    }

    /** Explicitly keeping a predecessor's appointee spends the new Captain's choice. */
    public boolean retainTownCrier(UUID actor) {
        if (!townCrierEnabled || !beforeVote || !newCaptainMayReplace || townCrier == null
            || actor == null || !actor.equals(captain)) return false;
        newCaptainMayReplace = false;
        eventReplacementAvailable = false;
        return true;
    }

    /** No announcement is possible before the morning following appointment. */
    public boolean mayAnnounceEvent(UUID actor) {
        return townCrierEnabled && beforeVote && !eventAnnounced && actor != null
            && actor.equals(townCrier) && living.contains(actor) && day > appointmentDay;
    }

    /** Records one real event already validated by the external event module. */
    public boolean recordEventAnnouncement(UUID actor) {
        if (!mayAnnounceEvent(actor)) return false;
        eventAnnounced = true;
        eventReplacementAvailable = true;
        return true;
    }

    private void clearTownCrier() {
        townCrier = null;
        appointmentDay = -1;
    }
}
