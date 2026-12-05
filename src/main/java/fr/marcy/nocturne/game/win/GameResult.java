package fr.marcy.nocturne.game.win;
import java.util.*;
public record GameResult(Outcome outcome,Set<UUID> winners,Set<UUID> individualWinners) {
    public enum Outcome { VILLAGE, WOLVES, WHITE_WOLF, LOVERS, ANGEL, FLUTE_PLAYER, ABOMINABLE_SECTARIAN, DRAW, FORCED }
    public GameResult { winners=Set.copyOf(winners);individualWinners=Set.copyOf(individualWinners); }
}
