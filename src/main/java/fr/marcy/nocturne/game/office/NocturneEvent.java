package fr.marcy.nocturne.game.office;

/** Original Nocturne events. One public effect, from announcement to the next dawn. */
public enum NocturneEvent {
    VEILLEE("Veillée", "Le débat gagne 30 secondes."),
    CONSEIL_BREF("Conseil bref", "Le débat perd 20 secondes, avec un minimum de 30 secondes."),
    SCRUTIN_PATIENT("Scrutin patient", "Les scrutins du jour gagnent 25 secondes."),
    SABLIER("Sablier", "Les scrutins du jour perdent 15 secondes, avec un minimum de 20 secondes."),
    MEUTE_PATIENTE("Traque patiente", "La prochaine concertation de la meute gagne 10 secondes."),
    MEUTE_PRESSANTE("Traque pressante", "La prochaine concertation de la meute perd 10 secondes, minimum 10."),
    ALCHIMIE_PATIENTE("Alchimie patiente", "La prochaine fenêtre de Sorcière gagne 10 secondes."),
    ORACLES_PATIENTS("Oracles patients", "La prochaine fenêtre de Voyante gagne 10 secondes."),
    EGALITE_CITOYENNE("Égalité citoyenne", "Le Capitaine dispose d’une seule voix au verdict aujourd’hui."),
    TREVE_EGALITES("Trêve des égalités", "Une égalité au verdict ne condamne personne, même le Bouc."),
    CONSEIL_SANS_ARBITRE("Conseil sans arbitre", "En cas d’égalité, un second scrutin remplace l’arbitrage du Capitaine."),
    HUMILITE("Humilité", "Personne ne peut voter contre soi au verdict aujourd’hui."),
    CAPITAINE_ABRITE("Insigne à l’abri", "Le Capitaine actuel est inéligible aux verdicts du jour."),
    GARDE_ABRITE("Messager à l’abri", "Le Garde Champêtre actuel est inéligible aux verdicts du jour."),
    RONDE_SOLIDAIRE("Ronde solidaire", "Le Salvateur doit protéger une autre personne cette nuit."),
    RONDE_FIDELE("Ronde fidèle", "Le Salvateur peut reprendre sa cible de la nuit précédente."),
    PORTE_CAPITAINE("Porte de l’insigne", "La prochaine attaque collective ne peut viser le Capitaine actuel."),
    PORTE_GARDE("Porte du messager", "La prochaine attaque collective ne peut viser le Garde Champêtre actuel."),
    TALISMAN("Talisman", "Une personne tirée au sort publiquement est à l’abri de la prochaine attaque collective."),
    TREVE_POISON("Flacon scellé", "La Sorcière conserve son poison mais ne peut l’utiliser cette nuit."),
    GRAND_LOUP_REPOS("Grand Loup au repos", "Le Grand Méchant Loup saute son attaque supplémentaire cette nuit."),
    LOUP_BLANC_REPOS("Loup Blanc au repos", "Le Loup Blanc saute son attaque solitaire cette nuit."),
    PLUME_LEGERE("Plume légère", "La marque du Corbeau apporte une voix au lieu de deux aux verdicts du jour."),
    PLUME_MUETTE("Plume muette", "La marque du Corbeau n’ajoute aucune voix aux verdicts du jour."),
    ORACLE_VOILE("Oracle voilé", "Cette nuit, la Voyante apprend seulement si sa cible appartient à la meute."),
    MIROIR("Miroir", "Cette nuit, la Voyante peut aussi inspecter sa propre carte."),
    SOIN_ALTRUISTE("Soin altruiste", "La Sorcière ne peut sauver qu’une autre personne cette nuit ; sa potion reste disponible."),
    MELODIE_COURTE("Mélodie courte", "Le Joueur de Flûte ne peut charmer qu’une personne cette nuit."),
    JUSTICE_UNIQUE("Justice unique", "Le Juge garde son pouvoir mais ne peut demander un second verdict aujourd’hui."),
    BULLETIN_SECRET("Urne de brume", "Les intentions de vote du verdict sont privées aujourd’hui."),
    BULLETIN_OUVERT("Urne de verre", "Les intentions de vote du verdict sont publiques aujourd’hui."),
    QUORUM("Accord du village", "Une condamnation exige les bulletins d’au moins la moitié des électeurs, arrondie au supérieur."),
    MEMOIRE("Mémoire des cendres", "L’esprit annonce si un membre de la meute figure parmi les morts."),
    RESONANCE("Résonance", "L’esprit annonce si une personne vivante est charmée."),
    MUE("Mue", "L’esprit annonce si une personne vivante a changé de carte depuis la distribution."),
    CLOCHE("Cloche de la lisière", "L’esprit annonce s’il reste au moins deux membres vivants de la meute.");

    private final String title;
    private final String description;
    NocturneEvent(String title, String description) { this.title = title; this.description = description; }
    public String title() { return title; }
    public String description() { return description; }

    public int duration(String key, int original, boolean accelerated) {
        int delta = switch (this) {
            case VEILLEE -> key.equals("day-discussion") ? 30 : 0;
            case CONSEIL_BREF -> key.equals("day-discussion") ? -20 : 0;
            case SCRUTIN_PATIENT -> key.equals("day-vote") ? 25 : 0;
            case SABLIER -> key.equals("day-vote") ? -15 : 0;
            case MEUTE_PATIENTE -> key.equals("pack") ? 10 : 0;
            case MEUTE_PRESSANTE -> key.equals("pack") ? -10 : 0;
            case ALCHIMIE_PATIENTE -> key.equals("witch") ? 10 : 0;
            case ORACLES_PATIENTS -> key.equals("seer") ? 10 : 0;
            default -> 0;
        };
        if (delta == 0) return original;
        int floor = accelerated ? 1 : key.equals("day-discussion") ? 30 : key.equals("day-vote") ? 20 : 10;
        return Math.clamp(original + (accelerated ? Integer.signum(delta) : delta), floor, 600);
    }
}
