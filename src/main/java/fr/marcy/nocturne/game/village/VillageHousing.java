package fr.marcy.nocturne.game.village;

import fr.marcy.nocturne.game.seating.LogicalSeating;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Session-local public housing state. The caller explicitly supplies the circle
 * and the initial assignment; this class never distributes jobs or secret cards.
 * Movement in Minecraft cannot alter these places. A dead player's place remains
 * an anchor until a lawful relocation replaces its occupant.
 *
 * <p>Day/night windows, character abilities, death causes, verdict precedence and
 * victory checks belong to the game engine. In particular, burning a building
 * here neither kills anyone nor decides the Pyromaniac's wolf retaliation.
 */
public final class VillageHousing {
    private final List<Place> places = new ArrayList<>();
    private final Map<VillageBuilding, Integer> buildingPlaces = new EnumMap<>(VillageBuilding.class);
    private final Set<UUID> livingPlayers = new HashSet<>();
    private final Set<VillageBuilding> destroyed = EnumSet.noneOf(VillageBuilding.class);
    private final Set<VillageBuilding> spentPowers = EnumSet.noneOf(VillageBuilding.class);
    private boolean bailiffDead;
    private boolean innkeeperImmunity = true;
    private VillageBuilding voteMark;

    public VillageHousing(List<InitialPlace> initialCircle) {
        Objects.requireNonNull(initialCircle, "initialCircle");
        for (InitialPlace initial : List.copyOf(initialCircle)) {
            int index = places.size();
            initial.building().ifPresent(building -> {
                if (buildingPlaces.putIfAbsent(building, index) != null) {
                    throw new IllegalArgumentException("Un bâtiment ne peut avoir qu'une place logique.");
                }
            });
            initial.occupant().ifPresent(player -> {
                if (!livingPlayers.add(player)) {
                    throw new IllegalArgumentException("Une personne ne peut occuper qu'une place logique.");
                }
            });
            places.add(new Place(initial.building().orElse(null), initial.occupant().orElse(null)));
        }
        if (buildingPlaces.size() != VillageBuilding.values().length) {
            throw new IllegalArgumentException("Les quatorze bâtiments doivent avoir une place logique.");
        }
    }

    /** Immutable public snapshots, ordered by their stable places in the circle. */
    public List<BuildingSnapshot> publicBuildings() {
        var snapshots = new ArrayList<BuildingSnapshot>(buildingPlaces.size());
        for (Place place : places) {
            if (place.building == null) continue;
            VillageBuilding building = place.building;
            snapshots.add(new BuildingSnapshot(building, occupantOf(building), destroyed.contains(building),
                singleUsePowerAvailable(building), building == VillageBuilding.INNKEEPER
                    && occupantOf(building).isPresent() && innkeeperImmunity));
        }
        return List.copyOf(snapshots);
    }

    /**
     * Includes dead anchors so reactions can still locate a newly deceased
     * player. Supply the engine's living set to LogicalSeating's queries.
     */
    public List<UUID> logicalOrder() {
        return places.stream().map(place -> place.occupant).filter(Objects::nonNull).toList();
    }

    public LogicalSeating logicalSeating() { return new LogicalSeating(logicalOrder()); }

    public Optional<UUID> occupantOf(VillageBuilding building) {
        Objects.requireNonNull(building, "building");
        if (destroyed.contains(building)) return Optional.empty();
        UUID occupant = places.get(buildingPlaces.get(building)).occupant;
        return occupant != null && livingPlayers.contains(occupant) ? Optional.of(occupant) : Optional.empty();
    }

    public Optional<VillageBuilding> playerHome(UUID player) {
        Objects.requireNonNull(player, "player");
        if (!livingPlayers.contains(player)) return Optional.empty();
        for (Place place : places) {
            if (player.equals(place.occupant) && place.building != null && !destroyed.contains(place.building)) {
                return Optional.of(place.building);
            }
        }
        return Optional.empty();
    }

    public Optional<VillageProfession> professionOf(UUID player) {
        return playerHome(player).map(VillageBuilding::profession);
    }

    /** A dead or unregistered person is not a Vagabond. */
    public boolean isVagabond(UUID player) {
        Objects.requireNonNull(player, "player");
        return livingPlayers.contains(player) && playerHome(player).isEmpty();
    }

    /** Shared prerequisite for the Teacher, Barber and resident-only powers. */
    public boolean isHoused(UUID player) { return playerHome(player).isPresent(); }

    /** The Teacher never votes; other restrictions remain the engine's concern. */
    public boolean professionAllowsVoting(UUID player) {
        Objects.requireNonNull(player, "player");
        return livingPlayers.contains(player) && professionOf(player).orElse(null) != VillageProfession.TEACHER;
    }

    public boolean validTeacherTargets(UUID teacher, Set<UUID> targets) {
        Objects.requireNonNull(targets, "targets");
        return professionOf(teacher).orElse(null) == VillageProfession.TEACHER
            && targets.size() <= 2 && targets.stream().allMatch(this::isHoused);
    }

    /** Farmers become eligible from the second turn, including lawful newcomers. */
    public List<UUID> farmerCaptainCandidates(int turn) {
        if (turn < 2) return List.of();
        return places.stream().filter(place -> place.building != null
                && place.building.profession() == VillageProfession.FARMER
                && !destroyed.contains(place.building))
            .map(place -> place.occupant).filter(Objects::nonNull).filter(livingPlayers::contains).toList();
    }

    /** Preparing an offer does not move anyone, consume a power or reserve a house. */
    public Optional<HousingOffer> offerBuilding(UUID bailiff, UUID applicant, VillageBuilding building) {
        var offer = new HousingOffer(bailiff, applicant, building);
        return validOffer(offer) ? Optional.of(offer) : Optional.empty();
    }

    /** Revalidates both players and the building when the applicant responds. */
    public HousingResponse respondToOffer(HousingOffer offer, boolean accepted) {
        Objects.requireNonNull(offer, "offer");
        if (!accepted) return HousingResponse.DECLINED;
        if (!validOffer(offer)) return HousingResponse.INVALID;
        for (Place place : places) {
            if (offer.applicant().equals(place.occupant)) {
                place.occupant = null;
                break;
            }
        }
        places.get(buildingPlaces.get(offer.building())).occupant = offer.applicant();
        spentPowers.remove(offer.building());
        if (offer.building() == VillageBuilding.INNKEEPER) innkeeperImmunity = true;
        return HousingResponse.ACCEPTED;
    }

    /**
     * Releases the public profession without removing the logical anchor. The
     * Bailiff's death permanently ends distribution and retires that house.
     */
    public boolean releaseOnDeath(UUID player) {
        Objects.requireNonNull(player, "player");
        if (!livingPlayers.contains(player)) return false;
        if (playerHome(player).orElse(null) == VillageBuilding.BAILIFF) bailiffDead = true;
        return livingPlayers.remove(player);
    }

    public boolean distributionAvailable() {
        return !bailiffDead && occupantOf(VillageBuilding.BAILIFF).isPresent();
    }

    /** Logical destruction only; the displaced resident keeps the same place and life. */
    public Optional<BurnResult> burn(VillageBuilding building) {
        Objects.requireNonNull(building, "building");
        if (destroyed.contains(building)) return Optional.empty();
        Optional<UUID> displaced = occupantOf(building);
        destroyed.add(building);
        if (building == VillageBuilding.INNKEEPER) innkeeperImmunity = false;
        return Optional.of(new BurnResult(building, displaced));
    }

    public boolean singleUsePowerAvailable(VillageBuilding building) {
        Objects.requireNonNull(building, "building");
        return building.profession().hasSingleUsePower() && !destroyed.contains(building)
            && !spentPowers.contains(building);
    }

    /** Only a living resident can spend that building's one-use power. */
    public boolean consumeBuildingPower(UUID actor) {
        Optional<VillageBuilding> home = playerHome(actor);
        if (home.isEmpty() || !singleUsePowerAvailable(home.get())) return false;
        return spentPowers.add(home.get());
    }

    /**
     * The Bonesetter restores one already-spent building power. No character,
     * potion or other secret state is accepted by this API. Validation precedes
     * consumption, so a stale target never wastes the Bonesetter's own charge.
     */
    public boolean restoreBuildingPower(UUID bonesetter, VillageBuilding target) {
        Objects.requireNonNull(target, "target");
        Optional<VillageBuilding> home = playerHome(bonesetter);
        if (home.orElse(null) != VillageBuilding.BONESETTER
            || !singleUsePowerAvailable(VillageBuilding.BONESETTER)
            || destroyed.contains(target) || !spentPowers.contains(target)
            || !target.profession().hasSingleUsePower()) return false;
        spentPowers.add(VillageBuilding.BONESETTER);
        spentPowers.remove(target);
        return true;
    }

    public boolean innkeeperImmune(UUID player) {
        return professionOf(player).orElse(null) == VillageProfession.INNKEEPER && innkeeperImmunity;
    }

    public boolean mustVoteBeforeOthers(UUID player) { return innkeeperImmune(player); }

    /**
     * Called on the condemned person before a possible pardon. Immunity is lost
     * even if that person is subsequently pardoned and never actually dies.
     */
    public boolean recordVerdictVotes(UUID condemned, Map<UUID, UUID> finalVotes) {
        Objects.requireNonNull(condemned, "condemned");
        Objects.requireNonNull(finalVotes, "finalVotes");
        Optional<UUID> innkeeper = occupantOf(VillageBuilding.INNKEEPER);
        if (!innkeeperImmunity || innkeeper.isEmpty()
            || !condemned.equals(finalVotes.get(innkeeper.get()))) return false;
        innkeeperImmunity = false;
        return true;
    }

    /** An intact tavern can be marked despite the Innkeeper's ordinary immunity. */
    public boolean markForVote(VillageBuilding building) {
        Objects.requireNonNull(building, "building");
        if (destroyed.contains(building)) return false;
        voteMark = building;
        return true;
    }

    public Optional<VillageBuilding> markedBuilding() { return Optional.ofNullable(voteMark); }

    /** Follows the building's current resident, never its former resident. */
    public Optional<UUID> markedOccupant() {
        return voteMark == null ? Optional.empty() : occupantOf(voteMark);
    }

    public void clearVoteMark() { voteMark = null; }

    /** Stable clockwise query for the engine's eligible living retaliation set. */
    public Optional<UUID> firstLivingToRight(UUID anchor, Set<UUID> eligible) {
        Objects.requireNonNull(anchor, "anchor");
        Objects.requireNonNull(eligible, "eligible");
        List<UUID> circle = logicalOrder();
        int index = circle.indexOf(anchor);
        if (index < 0) return Optional.empty();
        for (int offset = 1; offset < circle.size(); offset++) {
            UUID candidate = circle.get((index + offset) % circle.size());
            if (livingPlayers.contains(candidate) && eligible.contains(candidate)) return Optional.of(candidate);
        }
        return Optional.empty();
    }

    private boolean validOffer(HousingOffer offer) {
        return distributionAvailable()
            && occupantOf(VillageBuilding.BAILIFF).filter(offer.bailiff()::equals).isPresent()
            && isVagabond(offer.applicant()) && !destroyed.contains(offer.building())
            && occupantOf(offer.building()).isEmpty()
            && !(bailiffDead && offer.building() == VillageBuilding.BAILIFF);
    }

    public record InitialPlace(Optional<VillageBuilding> building, Optional<UUID> occupant) {
        public InitialPlace {
            Objects.requireNonNull(building, "building");
            Objects.requireNonNull(occupant, "occupant");
            if (building.isEmpty() && occupant.isEmpty()) {
                throw new IllegalArgumentException("Une place sans bâtiment doit désigner son Vagabond.");
            }
        }

        public static InitialPlace house(VillageBuilding building, UUID occupant) {
            return new InitialPlace(Optional.of(building), Optional.of(occupant));
        }

        public static InitialPlace vacant(VillageBuilding building) {
            return new InitialPlace(Optional.of(building), Optional.empty());
        }

        public static InitialPlace vagabond(UUID occupant) {
            return new InitialPlace(Optional.empty(), Optional.of(occupant));
        }
    }

    public record BuildingSnapshot(VillageBuilding building, Optional<UUID> occupant, boolean destroyed,
                                   boolean singleUsePowerAvailable, boolean innkeeperImmunity) { }

    public record HousingOffer(UUID bailiff, UUID applicant, VillageBuilding building) {
        public HousingOffer {
            Objects.requireNonNull(bailiff, "bailiff");
            Objects.requireNonNull(applicant, "applicant");
            Objects.requireNonNull(building, "building");
        }
    }

    public record BurnResult(VillageBuilding building, Optional<UUID> displacedOccupant) { }

    public enum HousingResponse { ACCEPTED, DECLINED, INVALID }

    private static final class Place {
        private final VillageBuilding building;
        private UUID occupant;

        private Place(VillageBuilding building, UUID occupant) {
            this.building = building;
            this.occupant = occupant;
        }
    }
}
