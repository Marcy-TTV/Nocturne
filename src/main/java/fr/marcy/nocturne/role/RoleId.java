package fr.marcy.nocturne.role;

/** Stable persistence identifiers, deliberately independent of translated names. */
public enum RoleId {
    VILLAGER(Camp.VILLAGE), WEREWOLF(Camp.WOLVES), SEER(Camp.VILLAGE),
    WITCH(Camp.VILLAGE), GUARD(Camp.VILLAGE), HUNTER(Camp.VILLAGE),
    CUPID(Camp.VILLAGE), RAVEN(Camp.VILLAGE), WHITE_WOLF(Camp.WOLVES),
    JESTER(Camp.NEUTRAL);

    private final Camp camp;

    RoleId(Camp camp) { this.camp = camp; }

    public Camp camp() { return camp; }
    public boolean isWolf() { return camp == Camp.WOLVES; }
}
