package fr.marcy.nocturne.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GameControllerOutcomeTest {
    @Test
    void solitaryWinnersReceiveTheirOwnPublicOutcomeNames() {
        assertEquals("Victoire de l’Ange", GameController.outcomeName("ANGEL"));
        assertEquals("Victoire du Joueur de Flûte", GameController.outcomeName("FLUTE_PLAYER"));
        assertEquals("Victoire de l’Abominable Sectaire", GameController.outcomeName("ABOMINABLE_SECTARIAN"));
    }
}
