package fr.marcy.nocturne.game.spiritism;

import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.Camp;
import java.util.Collection;
import java.util.List;

/** Original Nocturne variant. Only aggregate, boolean information leaves the engine. */
public final class NocturneQuestions {
    private NocturneQuestions() { }

    public static final List<SpiritismDeck.Card> CARDS = List.of(
        new SpiritismDeck.Card("lisiere", List.of(
            "Au moins deux vivants appartiennent-ils à la meute ?",
            "Au moins trois vivants appartiennent-ils à la meute ?",
            "La meute compte-t-elle moins de membres vivants que morts ?",
            "Le nombre de membres vivants de la meute est-il pair ?")),
        new SpiritismDeck.Card("liens", List.of(
            "Un vivant est-il amoureux ?", "Deux vivants sont-ils liés l’un à l’autre ?",
            "Un vivant est-il charmé ?", "Au moins la moitié des vivants sont-ils charmés ?")),
        new SpiritismDeck.Card("heritages", List.of(
            "Un vivant a-t-il changé de carte depuis la distribution ?",
            "Un vivant est-il infecté ?", "Un vivant a-t-il perdu ses pouvoirs ?",
            "Un vivant appartient-il à un camp solitaire ?")),
        new SpiritismDeck.Card("cendres", List.of(
            "Un mort appartenait-il à la meute au moment de sa mort ?",
            "Au moins deux morts appartenaient-ils au Village ?",
            "Un mort était-il amoureux ?", "Un mort était-il charmé ?")),
        new SpiritismDeck.Card("equilibres", List.of(
            "Les vivants du Village sont-ils plus nombreux que les autres vivants réunis ?",
            "Y a-t-il plus de vivants amoureux que de vivants charmés ?",
            "Les vivants ayant changé de carte sont-ils plus nombreux que les vivants infectés ?",
            "Reste-t-il au moins deux vivants dont les pouvoirs sont désactivés ?")));

    /** Evaluated once at dawn, never refreshed by reconnecting or changing cards. */
    public static boolean answer(String card, int question, Collection<Participant> people) {
        if (question < 0 || question > 3) throw new IllegalArgumentException("Question inconnue.");
        var live = people.stream().filter(Participant::alive).toList();
        var dead = people.stream().filter(p -> !p.alive()).toList();
        long wolves = live.stream().filter(Participant::wolfAligned).count();
        long changed = live.stream().filter(p -> p.role() != p.initialRole()).count();
        long infected = live.stream().filter(Participant::infected).count();
        long silenced = live.stream().filter(p -> !p.powersActive()).count();
        long lovers = live.stream().filter(p -> !p.lovers().isEmpty()).count();
        long charmed = live.stream().filter(Participant::charmed).count();
        return switch (card) {
            case "lisiere" -> switch (question) {
                case 0 -> wolves >= 2; case 1 -> wolves >= 3;
                case 2 -> wolves < dead.stream().filter(Participant::wolfAligned).count();
                default -> wolves % 2 == 0;
            };
            case "liens" -> switch (question) {
                case 0 -> lovers > 0;
                case 1 -> live.stream().anyMatch(p -> live.stream().anyMatch(other -> p.lovers().contains(other.id())));
                case 2 -> charmed > 0; default -> !live.isEmpty() && charmed * 2 >= live.size();
            };
            case "heritages" -> switch (question) {
                case 0 -> changed > 0; case 1 -> infected > 0; case 2 -> silenced > 0;
                default -> live.stream().anyMatch(p -> p.activeCamp() != Camp.VILLAGE && !p.wolfAligned());
            };
            case "cendres" -> switch (question) {
                case 0 -> dead.stream().anyMatch(Participant::wolfAligned);
                case 1 -> dead.stream().filter(p -> p.activeCamp() == Camp.VILLAGE).count() >= 2;
                case 2 -> dead.stream().anyMatch(p -> !p.lovers().isEmpty());
                default -> dead.stream().anyMatch(Participant::charmed);
            };
            case "equilibres" -> switch (question) {
                case 0 -> live.stream().filter(p -> p.activeCamp() == Camp.VILLAGE).count() * 2 > live.size();
                case 1 -> lovers > charmed; case 2 -> changed > infected; default -> silenced >= 2;
            };
            default -> throw new IllegalArgumentException("Groupe inconnu.");
        };
    }
}
