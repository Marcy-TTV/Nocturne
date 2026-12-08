package fr.marcy.nocturne.game.spiritism;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SpiritismDeckTest {
    private static final UUID GYPSY = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID OUTSIDER = UUID.fromString("00000000-0000-0000-0000-000000000005");
    private static final UUID MEDIUM = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID ELIMINATED = UUID.fromString("00000000-0000-0000-0000-000000000004");

    private static SpiritismDeck.Card card(String id) {
        return new SpiritismDeck.Card(id, List.of("q1-" + id, "q2-" + id, "q3-" + id, "q4-" + id));
    }

    private static SpiritismDeck deck() {
        return new SpiritismDeck(List.of(card("a"), card("b"), card("c"), card("d"), card("e")));
    }

    @Test
    void requiresTheCompleteFiveByFourCatalogueWithoutSupplyingDefaults() {
        assertThrows(IllegalArgumentException.class, () -> new SpiritismDeck(List.of(card("a"))));
        assertThrows(IllegalArgumentException.class,
            () -> new SpiritismDeck(List.of(new SpiritismDeck.Card("a", List.of("one")), card("b"), card("c"), card("d"), card("e"))));
        assertThrows(IllegalArgumentException.class,
            () -> new SpiritismDeck(List.of(card("a"), card("a"), card("b"), card("c"), card("d"))));
    }

    @Test
    void onlyTheOfferedCardAndTheDesignatedGypsyCanBeUsed() {
        var deck = deck();
        assertTrue(deck.propose(GYPSY, "b"));
        assertTrue(deck.offerFor(OUTSIDER).isEmpty());
        assertEquals(List.of("q1-b", "q2-b", "q3-b", "q4-b"), deck.offerFor(GYPSY).orElseThrow().questions());
        assertFalse(deck.propose(GYPSY, "c"));
        assertFalse(deck.choose(OUTSIDER, 0, MEDIUM));
        assertFalse(deck.choose(GYPSY, 4, MEDIUM));
        assertTrue(deck.choose(GYPSY, 2, MEDIUM));
        assertFalse(deck.choose(GYPSY, 1, MEDIUM));
        assertEquals(5, deck.remainingCards());
    }

    @Test
    void dawnAsksTheSelectedQuestionOnceAndDiscardsOnlyThatCard() {
        var deck = deck();
        assertTrue(deck.propose(GYPSY, "b"));
        assertTrue(deck.choose(GYPSY, 2, MEDIUM));
        assertTrue(deck.askAtDawn(null).isEmpty());
        var question = deck.askAtDawn(ELIMINATED).orElseThrow();
        assertEquals("b", question.cardId());
        assertEquals("q3-b", question.text());
        assertEquals(MEDIUM, question.spiritMedium());
        assertEquals(ELIMINATED, question.firstEliminated());
        assertEquals(4, deck.remainingCards());
        assertFalse(deck.hasActiveOffer());
        assertFalse(deck.hasPendingQuestion());
        assertFalse(deck.propose(GYPSY, "b"));
        assertTrue(deck.propose(GYPSY, "c"));
    }

    @Test
    void callerCollectionsCannotChangeTheCatalogue() {
        var questions = new ArrayList<>(List.of("a", "b", "c", "d"));
        var input = new ArrayList<SpiritismDeck.Card>();
        for (int i = 0; i < 5; i++) input.add(new SpiritismDeck.Card("card-" + i, questions));
        var deck = new SpiritismDeck(input);
        input.clear();
        questions.set(0, "changed");
        assertTrue(deck.propose(GYPSY, "card-0"));
        assertTrue(deck.offerFor(OUTSIDER).isEmpty());
        assertEquals("a", deck.offerFor(GYPSY).orElseThrow().questions().get(0));
        assertThrows(UnsupportedOperationException.class, () -> deck.offerFor(GYPSY).orElseThrow().questions().clear());
    }
}
