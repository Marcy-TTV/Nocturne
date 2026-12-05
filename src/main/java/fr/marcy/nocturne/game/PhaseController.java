package fr.marcy.nocturne.game;
import java.util.*;
/** All ordinary transitions are explicit; death interruption, pause and stop are controlled exceptions. */
public final class PhaseController {
    private static final Map<GamePhase,Set<GamePhase>> EDGES = new EnumMap<>(GamePhase.class);
    static {
        edge(GamePhase.IDLE,GamePhase.LOBBY);
        edge(GamePhase.LOBBY,GamePhase.IDLE,GamePhase.ROLE_REVEAL);
        edge(GamePhase.ROLE_REVEAL,GamePhase.NIGHT_TRANSITION,GamePhase.DAY_DISCUSSION);
        edge(GamePhase.NIGHT_TRANSITION,GamePhase.NIGHT_ACTIONS,GamePhase.DAWN);
        edge(GamePhase.NIGHT_ACTIONS,GamePhase.NIGHT_ACTIONS,GamePhase.DAWN);
        edge(GamePhase.DAWN,GamePhase.MAYOR_ELECTION,GamePhase.DAY_DISCUSSION);
        edge(GamePhase.MAYOR_ELECTION,GamePhase.TIE_BREAK,GamePhase.DAY_DISCUSSION);
        edge(GamePhase.DAY_DISCUSSION,GamePhase.DAY_NOMINATION,GamePhase.DAY_VOTE);
        edge(GamePhase.DAY_NOMINATION,GamePhase.DAY_DEFENSE,GamePhase.DAY_VOTE);
        edge(GamePhase.DAY_DEFENSE,GamePhase.DAY_VOTE);
        edge(GamePhase.DAY_VOTE,GamePhase.DAY_VOTE,GamePhase.TIE_BREAK,GamePhase.NIGHT_TRANSITION,GamePhase.SERVANT_CHOICE,GamePhase.VILLAGE_VERDICT);
        edge(GamePhase.TIE_BREAK,GamePhase.DAY_DISCUSSION,GamePhase.DAY_VOTE,GamePhase.NIGHT_TRANSITION,GamePhase.SERVANT_CHOICE,GamePhase.VILLAGE_VERDICT);
        edge(GamePhase.VILLAGE_VERDICT,GamePhase.DAY_VOTE,GamePhase.NIGHT_TRANSITION,GamePhase.SERVANT_CHOICE);
        edge(GamePhase.SERVANT_CHOICE,GamePhase.DAY_VOTE,GamePhase.NIGHT_TRANSITION);
        edge(GamePhase.GAME_END,GamePhase.LOBBY,GamePhase.IDLE);
    }
    private static void edge(GamePhase from,GamePhase...to){ EDGES.put(from,Set.of(to)); }
    private GamePhase phase=GamePhase.IDLE;
    public GamePhase phase(){ return phase; }
    public void transition(GamePhase next) {
        boolean active=phase!=GamePhase.IDLE&&phase!=GamePhase.LOBBY&&phase!=GamePhase.GAME_END;
        boolean allowed=EDGES.getOrDefault(phase,Set.of()).contains(next)
            || active&&(next==GamePhase.PAUSED||next==GamePhase.DEATH_RESOLUTION||next==GamePhase.GAME_END)
            || phase==GamePhase.LOBBY&&next==GamePhase.GAME_END;
        if(!allowed) throw new IllegalStateException("Transition interdite : "+phase+" → "+next);
        phase=next;
    }
    /** Resumption only: callers own the previously saved interruption snapshot. */
    void restore(GamePhase previous){
        if(phase!=GamePhase.PAUSED&&phase!=GamePhase.DEATH_RESOLUTION) throw new IllegalStateException("Aucune interruption à reprendre.");
        phase=previous;
    }
}
