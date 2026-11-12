package fr.marcy.nocturne.game.action;
import java.util.*;
/** Intentions are resolved simultaneously, never by mutating players during selection. */
public final class NightActionResolver {
    public record Death(UUID player, DeathCause cause) {}
    public record Intentions(UUID packVictim,UUID whiteVictim,Set<UUID> protectedPlayers,
                             Set<UUID> savedPlayers,Set<UUID> poisonedPlayers) {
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
}
