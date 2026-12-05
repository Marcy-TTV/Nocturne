package fr.marcy.nocturne.role;

/** Stable persistence identifiers, deliberately independent of translated names. */
public enum RoleId {
    VILLAGER(Camp.VILLAGE), WEREWOLF(Camp.WOLVES), SEER(Camp.VILLAGE),
    WITCH(Camp.VILLAGE), GUARD(Camp.VILLAGE), HUNTER(Camp.VILLAGE),
    CUPID(Camp.VILLAGE), RAVEN(Camp.VILLAGE), WHITE_WOLF(Camp.WOLVES),
    JESTER(Camp.NEUTRAL),
    ELDER(Camp.VILLAGE), IDIOT(Camp.VILLAGE), SCAPEGOAT(Camp.VILLAGE),
    LITTLE_GIRL(Camp.VILLAGE), THIEF(Camp.VILLAGE), FLUTE_PLAYER(Camp.NEUTRAL),
    PYROMANIAC(Camp.VILLAGE), REVEALED_VILLAGER(Camp.VILLAGE), TWO_SISTERS(Camp.VILLAGE),
    THREE_BROTHERS(Camp.VILLAGE), FOX(Camp.VILLAGE), BEAR_TAMER(Camp.VILLAGE),
    STUTTERING_JUDGE(Camp.VILLAGE), RUSTY_SWORD_KNIGHT(Camp.VILLAGE), BIG_BAD_WOLF(Camp.WOLVES),
    INFECTED_WOLF(Camp.WOLVES), DEVOTED_SERVANT(Camp.VILLAGE), COMEDIAN(Camp.VILLAGE),
    WILD_CHILD(Camp.VILLAGE), WOLF_DOG(Camp.VILLAGE), ANGEL(Camp.NEUTRAL),
    ABOMINABLE_SECTARIAN(Camp.NEUTRAL), GYPSY(Camp.VILLAGE), COLOSSUS(Camp.VILLAGE),
    SAVANT_MONKEY(Camp.VILLAGE), PUPPET_MASTER(Camp.VILLAGE), POWERFUL_WOLF_MOTHER(Camp.WOLVES);

    private final Camp camp;

    RoleId(Camp camp) { this.camp = camp; }

    public Camp camp() { return camp; }
    public boolean isWolf() { return camp == Camp.WOLVES; }
}
