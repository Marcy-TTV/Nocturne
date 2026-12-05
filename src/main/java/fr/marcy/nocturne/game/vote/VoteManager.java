package fr.marcy.nocturne.game.vote;
import java.util.*;
/** One reversible ballot per eligible voter; bonus ballots are separate and explicit. */
public final class VoteManager {
    private final Set<UUID> voters,candidates;
    private final Map<UUID,UUID> ballots=new LinkedHashMap<>();
    private final Set<UUID> abstained=new HashSet<>();
    private final Map<UUID,Integer> bonuses=new HashMap<>();
    private final Map<UUID,Integer> weights=new HashMap<>();
    public VoteManager(Collection<UUID> voters,Collection<UUID> candidates){this.voters=new LinkedHashSet<>(voters);this.candidates=new LinkedHashSet<>(candidates);}
    public boolean cast(UUID voter,UUID target){
        if(!voters.contains(voter)||!candidates.contains(target))return false;
        abstained.remove(voter);
        if(target.equals(ballots.get(voter)))ballots.remove(voter);else ballots.put(voter,target);
        return true;
    }
    public boolean abstain(UUID voter){if(!voters.contains(voter))return false;ballots.remove(voter);abstained.add(voter);return true;}
    public void remove(UUID player){voters.remove(player);candidates.remove(player);ballots.remove(player);ballots.values().removeIf(player::equals);abstained.remove(player);bonuses.remove(player);}
    /** Voting restrictions do not make a living player immune to being elected or condemned. */
    public void removeVoter(UUID player){voters.remove(player);ballots.remove(player);abstained.remove(player);weights.remove(player);}
    public void bonus(UUID candidate,int count){if(candidates.contains(candidate)&&count>0)bonuses.put(candidate,count);}
    public void removeBonus(UUID candidate){bonuses.remove(candidate);}
    public void weight(UUID voter, int weight) {
        if (!voters.contains(voter) || weight < 1 || weight > 2) throw new IllegalArgumentException("Poids de voix invalide.");
        weights.put(voter, weight);
    }
    public Map<UUID,Integer> totals(){
        Map<UUID,Integer> result=new LinkedHashMap<>();candidates.forEach(id->result.put(id,bonuses.getOrDefault(id,0)));
        ballots.forEach((voter,id)->result.merge(id,weights.getOrDefault(voter,1),Integer::sum));return Collections.unmodifiableMap(result);
    }
    public List<UUID> leaders(){var counts=totals();int max=counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);return max==0?List.of():counts.entrySet().stream().filter(e->e.getValue()==max).map(Map.Entry::getKey).toList();}
    public boolean abstained(UUID voter) { return abstained.contains(voter); }
    public boolean complete(){return !voters.isEmpty()&&ballots.size()+abstained.size()==voters.size();}
    public UUID choice(UUID voter){return ballots.get(voter);}
    public Set<UUID> candidates(){return Collections.unmodifiableSet(candidates);}
    public Set<UUID> voters(){return Collections.unmodifiableSet(voters);}
    public Map<UUID,UUID> ballots(){return Collections.unmodifiableMap(ballots);}
}
