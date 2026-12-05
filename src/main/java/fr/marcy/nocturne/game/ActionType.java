package fr.marcy.nocturne.game;
public enum ActionType {
    VOTE, CUPID, PROTECT, INSPECT, PACK_VOTE, WHITE_KILL, HEAL, POISON, RAVEN, SHOOT, SUCCESSOR, REPRIEVE, DEFY_RAVEN, ELECTORATE, FOX_SNIFF,
    WOLF_JOIN, WOLF_STAY, MODEL, INFECT, SERVE,
    BIG_BAD_WOLF, CHARM, SECOND_VOTE, COLOSSUS_REVENGE, MONKEY_INSPECT, MOTHER_SUPPRESS,
    CONFESS, SHAVE, TEACH, RESTORE_BUILDING, OFFER_HOUSING, ACCEPT_HOUSING, DECLINE_HOUSING,
    REQUEST_PARDON, PARDON, IGNITE;

    public int targetCount() {
        return switch (this) {
            case HEAL, DEFY_RAVEN, WOLF_JOIN, WOLF_STAY, INFECT, SERVE, SECOND_VOTE,
                    TEACH, RESTORE_BUILDING, ACCEPT_HOUSING, DECLINE_HOUSING, REQUEST_PARDON, PARDON, IGNITE -> 0;
            case CUPID -> 2;
            case ELECTORATE -> 0; // The submit validator accepts a bounded subset, including the empty set.
            default -> 1;
        };
    }
}
