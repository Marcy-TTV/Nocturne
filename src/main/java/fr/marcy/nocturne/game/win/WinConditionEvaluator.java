package fr.marcy.nocturne.game.win;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.*;
import java.util.*;
import java.util.stream.Collectors;
public final class WinConditionEvaluator {
    public Optional<GameResult> evaluate(Collection<Participant> all,Set<UUID> individual){
        List<Participant> alive=all.stream().filter(Participant::alive).toList();
        if(alive.isEmpty())return Optional.of(new GameResult(GameResult.Outcome.DRAW,Set.of(),individual));
        if(alive.size()==2&&Objects.equals(alive.get(0).lover(),alive.get(1).id())&&mixed(alive.get(0),alive.get(1)))
            return Optional.of(new GameResult(GameResult.Outcome.LOVERS,ids(alive),individual));
        if(alive.size()==2&&Objects.equals(alive.get(0).lover(),alive.get(1).id())
                &&alive.stream().anyMatch(p->p.role()==RoleId.WHITE_WOLF)
                &&alive.stream().anyMatch(p->p.role()==RoleId.WEREWOLF))
            return Optional.of(new GameResult(GameResult.Outcome.DRAW,Set.of(),individual));
        if(alive.size()==1&&alive.getFirst().role()==RoleId.WHITE_WOLF)
            return Optional.of(new GameResult(GameResult.Outcome.WHITE_WOLF,ids(alive),individual));
        long wolves=alive.stream().filter(p->p.role().isWolf()).count();
        long whites=alive.stream().filter(p->p.role()==RoleId.WHITE_WOLF).count();
        long village=alive.stream().filter(p->p.role().camp()==Camp.VILLAGE).count();
        Set<UUID> mixedLovers=new HashSet<>();
        for(Participant p:all)if(p.lover()!=null){Participant partner=all.stream().filter(x->x.id().equals(p.lover())).findFirst().orElse(null);if(partner!=null&&mixed(p,partner))mixedLovers.add(p.id());}
        boolean loversCanStillWin=alive.stream().anyMatch(p->mixedLovers.contains(p.id())
                &&alive.stream().anyMatch(other->other.id().equals(p.lover())));
        if(wolves==0){
            Set<UUID> winners=all.stream().filter(p->p.role().camp()==Camp.VILLAGE&&!mixedLovers.contains(p.id())).map(Participant::id).collect(Collectors.toSet());
            if(winners.isEmpty()&&loversCanStillWin)return Optional.empty();
            if(village==0&&!loversCanStillWin)return Optional.of(new GameResult(GameResult.Outcome.DRAW,Set.of(),individual));
            return Optional.of(new GameResult(winners.isEmpty()?GameResult.Outcome.DRAW:GameResult.Outcome.VILLAGE,winners,individual));
        }
        if(whites==0&&wolves>=village){
            Set<UUID> winners=all.stream().filter(p->p.role()==RoleId.WEREWOLF&&!mixedLovers.contains(p.id())).map(Participant::id).collect(Collectors.toSet());
            if(winners.isEmpty()&&loversCanStillWin)return Optional.empty();
            return Optional.of(new GameResult(winners.isEmpty()?GameResult.Outcome.DRAW:GameResult.Outcome.WOLVES,winners,individual));
        }
        return Optional.empty();
    }
    private boolean mixed(Participant a,Participant b){return a.role().camp()!=b.role().camp();}
    private Set<UUID> ids(Collection<Participant> players){return players.stream().map(Participant::id).collect(Collectors.toSet());}
}
