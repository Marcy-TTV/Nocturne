package fr.marcy.nocturne.game.village;

/** Public building powers, independent of a player's secret character. */
public enum VillageProfession {
    FARMER("Fermier", false),
    CONFESSOR("Confesseur", true),
    BONESETTER("Rebouteux", true),
    TEACHER("Institutrice", false),
    BAKER("Boulanger", false),
    BARBER("Barbier", true),
    INNKEEPER("Tavernier", false),
    BAILIFF("Bailli", false),
    CASTELLAN("Châtelain", true);

    private final String displayName;
    private final boolean singleUsePower;

    VillageProfession(String displayName, boolean singleUsePower) {
        this.displayName = displayName;
        this.singleUsePower = singleUsePower;
    }

    public String displayName() { return displayName; }

    public boolean hasSingleUsePower() { return singleUsePower; }
}
