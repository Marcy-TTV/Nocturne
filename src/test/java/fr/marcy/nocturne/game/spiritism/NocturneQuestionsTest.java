package fr.marcy.nocturne.game.spiritism;

import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

class NocturneQuestionsTest {
    private Participant person(int id, RoleId role) {
        var person = new Participant(new UUID(0, id), "P" + id); person.assign(role); return person;
    }
    static Stream<String> questions() {
        return NocturneQuestions.CARDS.stream().flatMap(card -> Stream.of(0, 1, 2, 3).map(i -> card.id() + ":" + i));
    }
    @ParameterizedTest @MethodSource("questions")
    void eachOriginalQuestionHasATrueAndFalseBoundary(String key) {
        var village = person(1, RoleId.VILLAGER);
        var other = person(2, RoleId.VILLAGER);
        var wolf = person(3, RoleId.WEREWOLF);
        List<Participant> yes = new ArrayList<>(), no = new ArrayList<>();
        switch (key) {
            case "lisiere:0" -> { yes.addAll(List.of(wolf, person(4, RoleId.WEREWOLF))); no.add(wolf); }
            case "lisiere:1" -> { yes.addAll(List.of(wolf, person(4, RoleId.WEREWOLF), person(5, RoleId.WEREWOLF))); no.addAll(List.of(wolf, person(6, RoleId.WEREWOLF))); }
            case "lisiere:2" -> { var dead = person(4, RoleId.WEREWOLF); dead.die(); yes.add(dead); no.add(wolf); }
            case "lisiere:3" -> { yes.addAll(List.of(wolf, person(4, RoleId.WEREWOLF))); no.add(wolf); }
            case "liens:0", "liens:1", "equilibres:1" -> {
                village.link(other.id()); other.link(village.id()); yes.addAll(List.of(village, other)); no.add(wolf);
            }
            case "liens:2" -> { village.charm(); yes.add(village); no.add(wolf); }
            case "liens:3" -> { village.charm(); yes.addAll(List.of(village, other)); no.addAll(List.of(village, other, wolf)); }
            case "heritages:0", "equilibres:2" -> { village.replaceRole(RoleId.SEER); yes.add(village); no.add(wolf); }
            case "heritages:1" -> { village.infect(); yes.add(village); no.add(wolf); }
            case "heritages:2" -> { village.suppressPowers(); yes.add(village); no.add(wolf); }
            case "heritages:3" -> { yes.add(person(5, RoleId.FLUTE_PLAYER)); no.add(wolf); }
            case "cendres:0" -> { wolf.die(); yes.add(wolf); no.add(village); }
            case "cendres:1" -> { village.die(); other.die(); yes.addAll(List.of(village, other)); no.add(village); }
            case "cendres:2" -> { village.link(other.id()); village.die(); yes.add(village); no.add(wolf); }
            case "cendres:3" -> { village.charm(); village.die(); yes.add(village); no.add(wolf); }
            case "equilibres:0" -> { yes.addAll(List.of(village, other, wolf)); no.addAll(List.of(village, wolf)); }
            case "equilibres:3" -> { village.suppressPowers(); other.suppressPowers(); yes.addAll(List.of(village, other)); no.add(village); }
            default -> fail(key);
        }
        String[] parts = key.split(":"); int index = Integer.parseInt(parts[1]);
        assertTrue(NocturneQuestions.answer(parts[0], index, yes));
        assertFalse(NocturneQuestions.answer(parts[0], index, no));
    }
    @Test void catalogueContainsTwentyDistinctQuestionsAndRejectsUnknownInput() {
        assertEquals(5, NocturneQuestions.CARDS.size());
        assertEquals(20, NocturneQuestions.CARDS.stream().flatMap(card -> card.questions().stream()).distinct().count());
        assertThrows(IllegalArgumentException.class, () -> NocturneQuestions.answer("unknown", 0, List.of()));
        assertThrows(IllegalArgumentException.class, () -> NocturneQuestions.answer("lisiere", 4, List.of()));
    }
}
