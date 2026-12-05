package fr.marcy.nocturne.game.action;
import fr.marcy.nocturne.game.RuleProfile;
import java.util.*;
/** Intentions are resolved simultaneously, never by mutating players during selection. */
public final class NightActionResolver {
    public record Death(UUID player, DeathCause cause, Set<DeathCause> causes) {
        public Death(UUID player, DeathCause cause) { this(player, cause, Set.of(cause)); }
        public Death {
            Objects.requireNonNull(player);
            causes = Set.copyOf(causes);
            if (!causes.contains(cause)) throw new IllegalArgumentException("La cause principale doit être effective.");
        }
    }
    public record Intentions(UUID packVictim,UUID whiteVictim,UUID bigBadVictim,UUID colossusVictim,Set<UUID> protectedPlayers,
                             Set<UUID> savedPlayers,Set<UUID> poisonedPlayers) {
        public Intentions(UUID packVictim, UUID whiteVictim, Set<UUID> protectedPlayers,
                          Set<UUID> savedPlayers, Set<UUID> poisonedPlayers) {
            this(packVictim, whiteVictim, null, null, protectedPlayers, savedPlayers, poisonedPlayers);
        }
        public Intentions(UUID packVictim, UUID whiteVictim, UUID bigBadVictim, Set<UUID> protectedPlayers,
                          Set<UUID> savedPlayers, Set<UUID> poisonedPlayers) {
            this(packVictim, whiteVictim, bigBadVictim, null, protectedPlayers, savedPlayers, poisonedPlayers);
        }
        public Intentions { protectedPlayers=Set.copyOf(protectedPlayers);savedPlayers=Set.copyOf(savedPlayers);poisonedPlayers=Set.copyOf(poisonedPlayers); }
    }
    public List<Death> resolve(Intentions intentions,Set<UUID> alive){
        Map<UUID,DeathCause> deaths=new LinkedHashMap<>();
        if(intentions.packVictim()!=null&&!intentions.protectedPlayers().contains(intentions.packVictim())&&!intentions.savedPlayers().contains(intentions.packVictim()))
            deaths.put(intentions.packVictim(),DeathCause.PACK);
        if(intentions.whiteVictim()!=null&&!intentions.protectedPlayers().contains(intentions.whiteVictim()))
            deaths.put(intentions.whiteVictim(),DeathCause.WHITE_WOLF);
        for(UUID poisoned:intentions.poisonedPlayers()) deaths.put(poisoned,DeathCause.POISON);
        return deaths.entrySet().stream().filter(e->alive.contains(e.getKey())).map(e->new Death(e.getKey(),e.getValue())).toList();
    }
    /** Keep every effective cause in the official profile; classical poison priority stays intact. */
    public List<Death> resolve(Intentions intentions, Set<UUID> alive, RuleProfile profile) {
        if (profile == RuleProfile.CLASSIC) return resolve(intentions, alive);
        Map<UUID, EnumSet<DeathCause>> causes = new LinkedHashMap<>();
        UUID pack = intentions.packVictim();
        if (pack != null && alive.contains(pack) && !intentions.protectedPlayers().contains(pack)
                && !intentions.savedPlayers().contains(pack)) {
            causes.computeIfAbsent(pack, unused -> EnumSet.noneOf(DeathCause.class)).add(DeathCause.PACK);
        }
        UUID whiteWolf = intentions.whiteVictim();
        if (whiteWolf != null && alive.contains(whiteWolf) && !intentions.protectedPlayers().contains(whiteWolf)) {
            causes.computeIfAbsent(whiteWolf, unused -> EnumSet.noneOf(DeathCause.class)).add(DeathCause.WHITE_WOLF);
        }
        UUID bigBadWolf = intentions.bigBadVictim();
        if (bigBadWolf != null && alive.contains(bigBadWolf) && !intentions.protectedPlayers().contains(bigBadWolf)) {
            causes.computeIfAbsent(bigBadWolf, unused -> EnumSet.noneOf(DeathCause.class)).add(DeathCause.BIG_BAD_WOLF);
        }
        UUID colossus = intentions.colossusVictim();
        if (colossus != null && alive.contains(colossus)) {
            causes.computeIfAbsent(colossus, unused -> EnumSet.noneOf(DeathCause.class)).add(DeathCause.COLOSSUS);
        }
        for (UUID poisoned : intentions.poisonedPlayers()) {
            if (alive.contains(poisoned)) causes.computeIfAbsent(poisoned,
                    unused -> EnumSet.noneOf(DeathCause.class)).add(DeathCause.POISON);
        }
        return causes.entrySet().stream().map(entry -> new Death(entry.getKey(),
                entry.getValue().contains(DeathCause.POISON) ? DeathCause.POISON : entry.getValue().iterator().next(),
                entry.getValue())).toList();
    }
}
