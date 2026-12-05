package fr.marcy.nocturne.game;

import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleId;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

@Tag("critical-interactions")
class CriticalVerdictMatrixGameTest {
    private UUID id(int seat) {
        return new UUID(0, seat);
    }

    private GameSession game(boolean scapegoat, boolean reverseOrder) {
        var rules = new GameRules(Map.of(), 6, 60, false, false,
                false, false, false, RuleProfile.THIERCELIEUX);
        var game = new GameSession(rules, 9055);
        Map<RoleId, Integer> composition = new EnumMap<>(RoleId.class);
        Map<UUID, RoleId> pinned = new LinkedHashMap<>();
        for (int index = 0; index < 8; index++) {
            int seat = reverseOrder ? 8 - index : index + 1;
            RoleId role = seat <= 2 ? RoleId.WEREWOLF
                    : seat == 3 && scapegoat ? RoleId.SCAPEGOAT : RoleId.VILLAGER;
            assertTrue(game.join(id(seat), "Joueur" + seat));
            assertTrue(game.ready(id(seat), true));
            pinned.put(id(seat), role);
            composition.merge(role, 1, Integer::sum);
        }
        game.start(composition, pinned);
        return game;
    }

    private void until(GameSession game, Predicate<GameSession> condition) {
        for (int tick = 0; tick < 8_000; tick++) {
            if (condition.test(game)) return;
            game.tick();
        }
        fail("Etape non atteinte : " + game.phase() + " / " + game.turn());
    }

    private void tie(GameSession game, boolean captain) {
        List<UUID> voters = game.alive().stream().map(Participant::id).toList();
        List<UUID> firstGroup = new ArrayList<>();
        if (captain) {
            firstGroup.add(id(4));
            voters.stream().filter(voter -> !voter.equals(id(4))).limit(2).forEach(firstGroup::add);
        } else {
            firstGroup.addAll(voters.subList(0, 4));
        }
        List<UUID> secondGroup = voters.stream().filter(voter -> !firstGroup.contains(voter)).limit(4).toList();
        for (UUID voter : firstGroup) {
            assertTrue(game.submit(voter, ActionType.VOTE, List.of(id(5)), game.token()));
        }
        for (UUID voter : secondGroup) {
            assertTrue(game.submit(voter, ActionType.VOTE, List.of(id(6)), game.token()));
        }
        for (UUID voter : voters) {
            if (!firstGroup.contains(voter) && !secondGroup.contains(voter)) {
                assertTrue(game.pass(voter, game.token()));
            }
        }
    }

    @ParameterizedTest(name = "INT-035 capitaine={0}, bouc={1}, ordre inverse={2}")
    @CsvSource({
            "false,false,false", "false,false,true", "false,true,false", "false,true,true",
            "true,false,false", "true,false,true", "true,true,false", "true,true,true"
    })
    void tiePriorityDependsOnTheOfficesAndNeverOnParticipantIterationOrder(
            boolean captain, boolean scapegoat, boolean reverseOrder) {
        GameSession game = game(scapegoat, reverseOrder);
        until(game, current -> current.phase() == GamePhase.MAYOR_ELECTION);
        for (Participant voter : game.alive()) {
            if (captain) {
                assertTrue(game.submit(voter.id(), ActionType.VOTE, List.of(id(4)), game.token()));
            } else {
                assertTrue(game.pass(voter.id(), game.token()));
            }
        }
        until(game, current -> current.phase() == GamePhase.DAY_VOTE);
        assertEquals(captain ? id(4) : null, game.mayor());
        assertEquals(8, game.alive().size());
        tie(game, captain);
        until(game, current -> current.phase() != GamePhase.DAY_VOTE);

        if (scapegoat) {
            assertEquals(GamePhase.DEATH_RESOLUTION, game.phase());
            assertFalse(game.participants().get(id(3)).alive());
            assertTrue(game.availableActions(id(3)).contains(ActionType.ELECTORATE));
            assertTrue(game.participants().get(id(5)).alive());
            assertTrue(game.participants().get(id(6)).alive());
            assertEquals(captain ? id(4) : null, game.mayor());
            assertEquals(7, game.alive().size());
            assertFalse(game.availableActions(id(4)).contains(ActionType.VOTE));
            return;
        }

        assertEquals(GamePhase.TIE_BREAK, game.phase());
        assertEquals(8, game.alive().size());
        assertEquals(List.of(id(5), id(6)).stream().sorted().toList(),
                game.eligibleTargets(id(4), ActionType.VOTE).stream().sorted().toList());
        if (captain) {
            for (Participant voter : game.alive()) {
                assertEquals(voter.id().equals(id(4)),
                        game.availableActions(voter.id()).contains(ActionType.VOTE));
            }
            assertFalse(game.submit(id(7), ActionType.VOTE, List.of(id(5)), game.token()));
            assertTrue(game.submit(id(4), ActionType.VOTE, List.of(id(6)), game.token()));
            until(game, current -> !current.participants().get(id(6)).alive());
            assertTrue(game.participants().get(id(5)).alive());
            assertEquals(7, game.alive().size());
        } else {
            for (Participant voter : game.alive()) {
                assertTrue(game.availableActions(voter.id()).contains(ActionType.VOTE));
            }
            tie(game, false);
            until(game, current -> current.night() == 2);
            assertEquals(8, game.alive().size());
            assertNull(game.mayor());
        }
    }
}
