package fr.marcy.nocturne.game.village;

/** Logical buildings only: these identifiers never refer to Minecraft blocks. */
public enum VillageBuilding {
    FARM_1("Ferme 1", VillageProfession.FARMER),
    FARM_2("Ferme 2", VillageProfession.FARMER),
    FARM_3("Ferme 3", VillageProfession.FARMER),
    FARM_4("Ferme 4", VillageProfession.FARMER),
    FARM_5("Ferme 5", VillageProfession.FARMER),
    FARM_6("Ferme 6", VillageProfession.FARMER),
    CONFESSOR("Bâtiment du Confesseur", VillageProfession.CONFESSOR),
    BONESETTER("Bâtiment du Rebouteux", VillageProfession.BONESETTER),
    TEACHER("Bâtiment de l'Institutrice", VillageProfession.TEACHER),
    BAKER("Bâtiment du Boulanger", VillageProfession.BAKER),
    BARBER("Bâtiment du Barbier", VillageProfession.BARBER),
    INNKEEPER("Bâtiment du Tavernier", VillageProfession.INNKEEPER),
    BAILIFF("Bâtiment du Bailli", VillageProfession.BAILIFF),
    CASTELLAN("Bâtiment du Châtelain", VillageProfession.CASTELLAN);

    private final String displayName;
    private final VillageProfession profession;

    VillageBuilding(String displayName, VillageProfession profession) {
        this.displayName = displayName;
        this.profession = profession;
    }

    public String displayName() { return displayName; }

    public VillageProfession profession() { return profession; }
}
