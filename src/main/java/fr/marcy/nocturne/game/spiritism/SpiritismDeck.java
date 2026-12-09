package fr.marcy.nocturne.game.spiritism;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * State machine for the five Gitane Spiritism cards.
 *
 * <p>The game supplies the catalogue, including the original Nocturne variant.
 * An empty or partial catalogue cannot silently become playable.</p>
 *
 * <p>One offer can be active at a time.  The Gitane chooses one of the four
 * questions and the future Spirite; the selected question is materialised at
 * dawn for the first eliminated player, then the card leaves the deck.</p>
 *
 * <p>The owning game session remains responsible for phase, role, and action
 * authorization before calling this data model.</p>
 */
public final class SpiritismDeck {
    public static final int CARD_COUNT = 5;
    public static final int QUESTIONS_PER_CARD = 4;

    public record Card(String id, List<String> questions) {
        public Card {
            id = requireText(id, "id");
            questions = List.copyOf(Objects.requireNonNull(questions, "questions"));
            if (questions.size() != QUESTIONS_PER_CARD) {
                throw new IllegalArgumentException("Une carte Spiritisme doit contenir quatre questions.");
            }
            questions = questions.stream().map(question -> requireText(question, "question")).toList();
        }
    }

    public record Offer(String cardId, List<String> questions) {
        public Offer {
            cardId = requireText(cardId, "cardId");
            questions = List.copyOf(Objects.requireNonNull(questions, "questions"));
        }
    }

    public record Question(String cardId, String text, UUID spiritMedium, UUID firstEliminated) {
        public Question {
            cardId = requireText(cardId, "cardId");
            text = requireText(text, "text");
            Objects.requireNonNull(spiritMedium, "spiritMedium");
            Objects.requireNonNull(firstEliminated, "firstEliminated");
        }
    }

    private final Map<String, Card> remaining;
    private Offer offered;
    private UUID offeredTo;
    private Selection selection;

    public SpiritismDeck(Collection<Card> cards) {
        Objects.requireNonNull(cards, "cards");
        if (cards.size() != CARD_COUNT) {
            throw new IllegalArgumentException("Le paquet Spiritisme doit contenir cinq cartes.");
        }
        remaining = new LinkedHashMap<>();
        for (Card card : cards) {
            Card value = Objects.requireNonNull(card, "card");
            if (remaining.putIfAbsent(value.id(), value) != null) {
                throw new IllegalArgumentException("Les cartes Spiritisme doivent avoir des identifiants distincts.");
            }
        }
    }

    public int remainingCards() {
        return remaining.size();
    }

    public List<String> availableCardIds() { return List.copyOf(remaining.keySet()); }

    /** An unanswered night offer expires; a committed selection survives until dawn. */
    public void cancelOffer() {
        if (selection == null) { offered = null; offeredTo = null; }
    }

    public boolean hasActiveOffer() {
        return offered != null;
    }

    /** The four question texts are visible only to the designated Gitane. */
    public Optional<Offer> offerFor(UUID recipient) {
        return offered != null && offeredTo.equals(recipient) ? Optional.of(offered) : Optional.empty();
    }

    public boolean hasPendingQuestion() {
        return selection != null;
    }

    /** Records the leader's offer to the Gitane selected by the game session. */
    public boolean propose(UUID gypsy, String cardId) {
        Objects.requireNonNull(gypsy, "gypsy");
        if (offered != null || selection != null || !remaining.containsKey(cardId)) return false;
        Card card = remaining.get(cardId);
        offered = new Offer(card.id(), card.questions());
        offeredTo = gypsy;
        return true;
    }

    /** The Gitane selects exactly one question and designates the future Spirite. */
    public boolean choose(UUID gypsy, int questionIndex, UUID spiritMedium) {
        Objects.requireNonNull(gypsy, "gypsy");
        Objects.requireNonNull(spiritMedium, "spiritMedium");
        if (offered == null || selection != null || !gypsy.equals(offeredTo)
            || questionIndex < 0 || questionIndex >= QUESTIONS_PER_CARD) return false;
        selection = new Selection(offered.cardId(), offered.questions().get(questionIndex), spiritMedium);
        return true;
    }

    /**
     * Publishes the selected question at the following dawn and discards its
     * card.  A missing first elimination cannot consume the card.
     */
    public Optional<Question> askAtDawn(UUID firstEliminated) {
        if (selection == null || firstEliminated == null) return Optional.empty();
        Question answer = new Question(selection.cardId(), selection.text(), selection.spiritMedium(), firstEliminated);
        remaining.remove(selection.cardId());
        offered = null;
        offeredTo = null;
        selection = null;
        return Optional.of(answer);
    }

    private record Selection(String cardId, String text, UUID spiritMedium) {}

    private static String requireText(String value, String field) {
        Objects.requireNonNull(value, field);
        if (value.isBlank()) throw new IllegalArgumentException(field + " ne peut pas être vide.");
        return value;
    }
}
