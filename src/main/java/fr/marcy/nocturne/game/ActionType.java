package fr.marcy.nocturne.game;
public enum ActionType {
    VOTE, CUPID, PROTECT, INSPECT, PACK_VOTE, WHITE_KILL, HEAL, POISON, RAVEN, SHOOT, SUCCESSOR, REPRIEVE, DEFY_RAVEN, ELECTORATE, FOX_SNIFF;

    public int targetCount() {
        return switch (this) {
            case HEAL, DEFY_RAVEN -> 0;
            case CUPID -> 2;
            case ELECTORATE -> 0; // The submit validator accepts a bounded subset, including the empty set.
            default -> 1;
        };
    }
}
