package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.function.Predicate;
import static org.junit.jupiter.api.Assertions.*;

class GameSessionTest {
    private GameSession lobby(int n){return lobby(n,GameRules.defaults());}
    private GameSession lobby(int n,GameRules rules){GameSession s=new GameSession(rules,781);for(int i=0;i<n;i++){UUID id=new UUID(0,i+1);s.join(id,"Joueur"+i);s.ready(id,true);}return s;}
    private GameSession game(int n){GameSession s=lobby(n);s.start(new RoleAssignmentService().preset(n));return s;}
    private UUID role(GameSession s,RoleId role){return s.participants().values().stream().filter(p->p.role()==role).map(Participant::id).findFirst().orElseThrow();}
    private void until(GameSession s,Predicate<GameSession> predicate){for(int i=0;i<5000;i++){if(predicate.test(s))return;s.tick();}fail("Phase jamais atteinte : "+s.phase()+" / "+s.turn());}
    private void turn(GameSession s,NightTurn t){until(s,g->g.phase()==GamePhase.NIGHT_ACTIONS&&g.turn()==t);}
    private void phase(GameSession s,GamePhase p){until(s,g->g.phase()==p);}
    private boolean action(GameSession s,UUID actor,ActionType type,UUID... targets){return s.submit(actor,type,List.of(targets),s.token());}
    private void pack(GameSession s,UUID victim){turn(s,NightTurn.PACK);for(Participant p:s.alive())if(p.role().isWolf())assertTrue(action(s,p.id(),ActionType.PACK_VOTE,victim));}

    @Test void rejectsNotReadyAndTooFew(){
        GameSession few=lobby(5);assertThrows(IllegalArgumentException.class,()->few.start(Map.of(RoleId.WEREWOLF,1,RoleId.VILLAGER,4)));
        GameSession s=lobby(8);s.ready(s.participants().keySet().iterator().next(),false);assertThrows(IllegalArgumentException.class,()->s.start(new RoleAssignmentService().preset(8)));
        assertEquals(GamePhase.LOBBY,s.phase());
    }
    @Test void theDawnFollowsPublicNightDeathsAndTheHuntersLastShot() {
        var game = lobby(8);
        game.start(Map.of(RoleId.WEREWOLF, 2, RoleId.HUNTER, 1, RoleId.VILLAGER, 5));
        UUID hunter = role(game, RoleId.HUNTER);
        UUID wolf = role(game, RoleId.WEREWOLF);
        pack(game, hunter);
        phase(game, GamePhase.DEATH_RESOLUTION);
        var resolution = game.drainEvents();
        assertTrue(game.nightHidden());
        assertTrue(resolution.stream().anyMatch(event -> event.key().equals("death")
                && event.recipient() == null && hunter.toString().equals(event.values().get("uuid"))));
        assertFalse(resolution.stream().anyMatch(event -> "DAWN".equals(event.values().get("phase"))));
        assertTrue(action(game, hunter, ActionType.SHOOT, wolf));
        assertEquals(GamePhase.DAWN, game.phase());
        assertFalse(game.nightHidden());
        var aftermath = game.drainEvents().stream()
                .filter(event -> event.key().equals("death") || "DAWN".equals(event.values().get("phase"))).toList();
        assertEquals(List.of("death", "phase"), aftermath.stream().map(GameEvent::key).toList());
        assertEquals(wolf.toString(), aftermath.getFirst().values().get("uuid"));
    }
    @Test void exactAssignmentAndSecretEvents(){
        GameSession s=game(8);assertEquals(8,s.participants().size());assertEquals(2,s.alive().stream().filter(p->p.role()==RoleId.WEREWOLF).count());
        var events=s.drainEvents();assertEquals(8,events.stream().filter(e->e.key().equals("role")&&e.recipient()!=null).count());assertTrue(events.stream().filter(e->Set.of("role","pack").contains(e.key())).allMatch(e->e.recipient()!=null));
    }
    @Test void manualRolesReserveSeatsWithoutChangingTheDistributionOrRevealingRoles(){
        var counts = new RoleAssignmentService().preset(12);
        var first = lobby(12);
        var second = lobby(12);
        var ids = new ArrayList<>(first.participants().keySet());
        Map<UUID, RoleId> pinned = Map.of(ids.get(0), RoleId.SEER, ids.get(1), RoleId.WEREWOLF);
        first.start(counts, pinned);
        second.start(counts, pinned);

        pinned.forEach((id, role) -> assertEquals(role, first.participants().get(id).role()));
        for (var role : RoleId.values()) {
            assertEquals(counts.getOrDefault(role, 0).longValue(), first.alive().stream().filter(player -> player.role() == role).count());
        }
        for (UUID id : ids) assertEquals(first.participants().get(id).role(), second.participants().get(id).role());
        var assignments = first.drainEvents().stream().filter(event -> event.key().equals("role")).toList();
        assertEquals(ids.size(), assignments.size());
        assertTrue(assignments.stream().allMatch(event -> ids.contains(event.recipient())));
    }
    @Test void invalidManualRolesLeaveTheLobbyUnchanged(){
        var session = lobby(8);
        var counts = new RoleAssignmentService().preset(8);
        var ids = new ArrayList<>(session.participants().keySet());
        assertThrows(IllegalArgumentException.class, () -> session.start(counts, Map.of(new UUID(1, 1), RoleId.SEER)));
        assertThrows(IllegalArgumentException.class, () -> session.start(counts, Map.of(ids.get(0), RoleId.SEER, ids.get(1), RoleId.SEER)));
        assertThrows(IllegalArgumentException.class, () -> session.start(counts, Map.of(ids.get(0), RoleId.WHITE_WOLF)));
        assertEquals(GamePhase.LOBBY, session.phase());
        assertTrue(session.participants().values().stream().allMatch(player -> player.ready() && player.role() == null));
        assertTrue(session.drainEvents().stream().noneMatch(event -> event.key().equals("role")));
        session.start(counts, Map.of(ids.get(0), RoleId.SEER));
        assertEquals(GamePhase.ROLE_REVEAL, session.phase());
    }
    @Test void phaseControllerRejectsIllegalTransition(){PhaseController p=new PhaseController();assertThrows(IllegalStateException.class,()->p.transition(GamePhase.DAY_VOTE));assertEquals(GamePhase.IDLE,p.phase());}
    @Test void pauseFreezesTimeAndInvalidatesOldMenu(){
        GameSession s=game(8);turn(s,NightTurn.SEER);UUID seer=role(s,RoleId.SEER),target=role(s,RoleId.VILLAGER);ActionToken old=s.token();int seconds=s.remainingSeconds();
        assertTrue(s.pause());for(int i=0;i<300;i++)s.tick();assertEquals(seconds,s.remainingSeconds());assertFalse(s.submit(seer,ActionType.INSPECT,List.of(target),old));assertTrue(s.resume());assertEquals(seconds,s.remainingSeconds());assertFalse(s.submit(seer,ActionType.INSPECT,List.of(target),old));assertTrue(action(s,seer,ActionType.INSPECT,target));
    }
    @Test void seerOnlyOneTargetAndInformationPrivate(){
        GameSession s=game(8);turn(s,NightTurn.SEER);UUID seer=role(s,RoleId.SEER),wolf=role(s,RoleId.WEREWOLF);ActionToken token=s.token();assertFalse(action(s,seer,ActionType.INSPECT,seer));assertTrue(action(s,seer,ActionType.INSPECT,wolf));assertFalse(s.submit(seer,ActionType.INSPECT,List.of(wolf),token));
        var inspection=s.drainEvents().stream().filter(e->e.key().equals("inspect")).toList();assertEquals(1,inspection.size());assertEquals(seer,inspection.getFirst().recipient());assertEquals("WEREWOLF",inspection.getFirst().values().get("role"));
    }
    @Test void villageVotesToggleChangeAndRejectOtherPhase(){
        GameSession s=game(8);UUID voter=role(s,RoleId.VILLAGER),target=role(s,RoleId.WEREWOLF);assertFalse(action(s,voter,ActionType.VOTE,target));phase(s,GamePhase.DAY_VOTE);
        assertTrue(action(s,voter,ActionType.VOTE,target));assertEquals(target,s.selectedVote(voter));assertTrue(action(s,voter,ActionType.VOTE,target));assertNull(s.selectedVote(voter));assertTrue(action(s,voter,ActionType.VOTE,voter));assertEquals(voter,s.selectedVote(voter));
    }
    @Test void collectiveVotesGetEightSecondReviewWindow(){
        GameSession s=game(8);phase(s,GamePhase.DAY_VOTE);UUID wolf=role(s,RoleId.WEREWOLF);for(Participant p:s.alive())assertTrue(action(s,p.id(),ActionType.VOTE,wolf));assertEquals(8,s.remainingSeconds());assertEquals(GamePhase.DAY_VOTE,s.phase());
    }
    @Test void onlyFinalBallotsCountIncludingTheVoteThatClosesAnAcceleratedRound() {
        var game = lobby(6, GameRules.acceleratedDefaults());
        game.start(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5));
        UUID wolf = role(game, RoleId.WEREWOLF), captain = role(game, RoleId.VILLAGER);
        var players = List.copyOf(game.participants().values());
        UUID firstVoter = players.getFirst().id();
        phase(game, GamePhase.MAYOR_ELECTION);
        assertTrue(action(game, firstVoter, ActionType.VOTE, wolf));
        assertTrue(action(game, firstVoter, ActionType.VOTE, captain));
        assertTrue(action(game, firstVoter, ActionType.VOTE, captain));
        assertTrue(action(game, firstVoter, ActionType.VOTE, captain));
        assertTrue(game.drainClosedBallots().isEmpty());
        for (var player : players.subList(1, players.size())) {
            assertTrue(action(game, player.id(), ActionType.VOTE, captain));
        }
        assertEquals(GamePhase.DAY_DISCUSSION, game.phase());
        assertEquals(captain, game.mayor());

        phase(game, GamePhase.DAY_VOTE);
        for (var player : players) assertTrue(action(game, player.id(), ActionType.VOTE, wolf));
        assertEquals(GamePhase.GAME_END, game.phase());
        var counted = game.drainClosedBallots();
        assertEquals(game.participants().keySet(), counted.keySet());
        for (var player : players) {
            assertEquals(2, counted.get(player.id()));
            assertEquals(2, player.votesCast());
        }
        assertTrue(game.drainClosedBallots().isEmpty());
    }
    @Test void packChangesCancellationAndAbstentionStayPrivateAndRestoreTheOriginalDeadline() {
        var s = lobby(8);
        s.start(Map.of(RoleId.WEREWOLF, 1, RoleId.WHITE_WOLF, 1, RoleId.VILLAGER, 6));
        UUID wolf = role(s, RoleId.WEREWOLF), white = role(s, RoleId.WHITE_WOLF);
        turn(s, NightTurn.PACK);
        var targets = s.eligibleTargets(wolf, ActionType.PACK_VOTE);
        UUID first = targets.getFirst(), second = targets.getLast();
        s.drainEvents();
        assertTrue(action(s, wolf, ActionType.PACK_VOTE, first));
        assertTrue(s.pass(white, s.token()));
        assertEquals(8, s.remainingSeconds());
        s.tick();
        assertTrue(action(s, wolf, ActionType.PACK_VOTE, second));
        assertEquals(7, s.remainingSeconds());
        assertTrue(s.pause()); s.tick();
        assertTrue(s.resume());
        assertEquals(7, s.remainingSeconds());
        assertTrue(action(s, wolf, ActionType.PACK_VOTE, second));
        assertEquals(29, s.remainingSeconds());
        assertTrue(s.pass(wolf, s.token()));
        assertEquals(8, s.remainingSeconds());
        var events = s.drainEvents();
        for (String key : List.of("selection", "pack-abstained", "pack-changed", "pack-cancelled")) {
            assertEquals(Set.of(wolf, white), events.stream().filter(e -> e.key().equals(key))
                    .map(GameEvent::recipient).collect(java.util.stream.Collectors.toSet()), key);
        }
        phase(s, GamePhase.DAWN);
        assertNull(s.wolfVictim());
    }
    @Test void successionInterruptingThePackKeepsTheNightMaskThroughPause() {
        var s = lobby(8, new GameRules(Map.of(), 6, 5));
        s.start(Map.of(RoleId.WEREWOLF, 2, RoleId.VILLAGER, 6));
        UUID captain = role(s, RoleId.VILLAGER);
        phase(s, GamePhase.MAYOR_ELECTION);
        for (var p : s.alive()) assertTrue(action(s, p.id(), ActionType.VOTE, captain));
        until(s, g -> g.night() == 2 && g.turn() == NightTurn.PACK);
        s.disconnect(captain);
        phase(s, GamePhase.DEATH_RESOLUTION);
        assertTrue(s.nightHidden());
        assertTrue(s.pause());
        assertTrue(s.nightHidden());
        assertTrue(s.resume());
        assertTrue(s.nightHidden());
        turn(s, NightTurn.PACK);
        assertTrue(s.nightHidden());
        phase(s, GamePhase.DAWN);
        assertFalse(s.nightHidden());
    }
    @Test void electedHunterAndTheirLoverResolveBeforeVictoryAndKeepTheJesterAward() {
        var s = lobby(8);
        s.start(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 4, RoleId.CUPID, 1, RoleId.HUNTER, 1, RoleId.JESTER, 1));
        UUID hunter = role(s, RoleId.HUNTER), wolf = role(s, RoleId.WEREWOLF);
        UUID jester = role(s, RoleId.JESTER), cupid = role(s, RoleId.CUPID);
        UUID lover = role(s, RoleId.VILLAGER);
        turn(s, NightTurn.CUPID);
        assertTrue(action(s, cupid, ActionType.CUPID, hunter, lover));
        phase(s, GamePhase.MAYOR_ELECTION);
        for (var player : s.alive()) assertTrue(action(s, player.id(), ActionType.VOTE, hunter));
        phase(s, GamePhase.DAY_VOTE);
        assertEquals(hunter, s.mayor());
        for (var player : s.alive()) assertTrue(action(s, player.id(), ActionType.VOTE, jester));
        until(s, game -> game.night() == 2 && game.turn() == NightTurn.PACK);
        assertEquals(Set.of(jester), s.individualWinners());
        assertTrue(action(s, wolf, ActionType.PACK_VOTE, lover));
        phase(s, GamePhase.DEATH_RESOLUTION);
        assertFalse(s.participants().get(hunter).alive());
        assertEquals(Set.of(ActionType.SHOOT), s.availableActions(hunter));
        assertTrue(action(s, hunter, ActionType.SHOOT, wolf));
        assertNull(s.result());
        assertEquals(Set.of(ActionType.SUCCESSOR), s.availableActions(hunter));
        assertTrue(action(s, hunter, ActionType.SUCCESSOR, cupid));
        assertEquals(cupid, s.mayor());
        assertEquals(GameResult.Outcome.VILLAGE, s.result().outcome());
        assertEquals(Set.of(jester), s.result().individualWinners());
        var events = s.drainEvents();
        assertEquals(1, events.stream().filter(e -> e.key().equals("game-end")).count());
        assertEquals(1, events.stream().filter(e -> e.key().equals("individual")).count());
    }
    @Test void potionsUsableOnceAndBothSameNight(){
        GameSession s=game(8);UUID witch=role(s,RoleId.WITCH),victim=role(s,RoleId.VILLAGER),wolf=role(s,RoleId.WEREWOLF);pack(s,victim);turn(s,NightTurn.WITCH);
        assertEquals(victim,s.wolfVictim());assertTrue(action(s,witch,ActionType.HEAL));assertFalse(action(s,witch,ActionType.HEAL));assertTrue(action(s,witch,ActionType.POISON,wolf));assertFalse(action(s,witch,ActionType.POISON,wolf));phase(s,GamePhase.DAWN);
        assertTrue(s.participants().get(victim).alive());assertFalse(s.participants().get(wolf).alive());assertFalse(s.participants().get(witch).lifePotion());assertFalse(s.participants().get(witch).deathPotion());
    }
    @Test void guardProtectsPackVictimAndCannotRepeatConsecutiveNight(){
        GameSession s=game(6);turn(s,NightTurn.GUARD);UUID guard=role(s,RoleId.GUARD);assertTrue(action(s,guard,ActionType.PROTECT,guard));pack(s,guard);phase(s,GamePhase.DAWN);assertTrue(s.participants().get(guard).alive());
        until(s,g->g.night()==2&&g.phase()==GamePhase.NIGHT_ACTIONS&&g.turn()==NightTurn.GUARD);assertFalse(action(s,guard,ActionType.PROTECT,guard));assertFalse(s.eligibleTargets(guard,ActionType.PROTECT).contains(guard));
    }
    @Test void cupidLinksExactlyTwoAndDoesNotLeakRoles(){
        GameSession s=game(12);turn(s,NightTurn.CUPID);UUID cupid=role(s,RoleId.CUPID),wolf=role(s,RoleId.WEREWOLF);assertFalse(action(s,cupid,ActionType.CUPID,wolf,wolf));assertTrue(action(s,cupid,ActionType.CUPID,cupid,wolf));assertEquals(wolf,s.participants().get(cupid).lover());assertEquals(cupid,s.participants().get(wolf).lover());
        var lovers=s.drainEvents().stream().filter(e->e.key().equals("lovers")).toList();assertEquals(2,lovers.size());assertTrue(lovers.stream().allMatch(e->e.recipient()!=null&&!e.values().containsKey("role")));
    }
    @Test void loverDeathChainsAndHunterShootsBeforeVictory(){
        GameSession s=game(12);turn(s,NightTurn.CUPID);UUID cupid=role(s,RoleId.CUPID),hunter=role(s,RoleId.HUNTER),village=role(s,RoleId.VILLAGER),wolf=role(s,RoleId.WEREWOLF);
        assertTrue(action(s,cupid,ActionType.CUPID,hunter,village));pack(s,village);phase(s,GamePhase.DEATH_RESOLUTION);
        assertFalse(s.participants().get(hunter).alive());assertFalse(s.participants().get(village).alive());assertTrue(s.availableActions(hunter).contains(ActionType.SHOOT));assertNull(s.result());
        ActionToken old=s.token();assertTrue(action(s,hunter,ActionType.SHOOT,wolf));assertFalse(s.participants().get(wolf).alive());assertFalse(s.submit(hunter,ActionType.SHOOT,List.of(wolf),old));
    }
    @Test void hunterAbandonDoesNotGrantShot(){
        GameRules rules=new GameRules(Map.of(),6,5);GameSession s=lobby(12,rules);s.start(new RoleAssignmentService().preset(12));UUID hunter=role(s,RoleId.HUNTER);s.disconnect(hunter);for(int i=0;i<5;i++)s.tick();assertFalse(s.participants().get(hunter).alive());assertFalse(s.availableActions(hunter).contains(ActionType.SHOOT));
    }
    @Test void whiteWolfActsOnlyEvenNightsAndTargetsAnotherWolf(){
        GameSession s=game(20);UUID white=role(s,RoleId.WHITE_WOLF),wolf=role(s,RoleId.WEREWOLF),village=role(s,RoleId.VILLAGER);turn(s,NightTurn.PACK);assertFalse(action(s,white,ActionType.WHITE_KILL,wolf));
        until(s,g->g.night()==2&&g.phase()==GamePhase.NIGHT_ACTIONS&&g.turn()==NightTurn.WHITE_WOLF);assertFalse(action(s,white,ActionType.WHITE_KILL,village));assertFalse(action(s,white,ActionType.WHITE_KILL,white));assertTrue(action(s,white,ActionType.WHITE_KILL,wolf));phase(s,GamePhase.DAWN);assertFalse(s.participants().get(wolf).alive());
    }
    @Test void ravenAddsExactlyTwoVotesForOneDay(){
        GameSession s=game(20);turn(s,NightTurn.RAVEN);UUID raven=role(s,RoleId.RAVEN),victim=role(s,RoleId.VILLAGER);assertTrue(action(s,raven,ActionType.RAVEN,victim));phase(s,GamePhase.DAY_VOTE);assertEquals(2,s.voteCounts().get(victim));
    }
    @Test void jesterPublicExecutionIsIndividualWinAndGameContinues(){
        GameSession s=game(20);phase(s,GamePhase.DAY_VOTE);UUID jester=role(s,RoleId.JESTER);for(Participant p:s.alive())assertTrue(action(s,p.id(),ActionType.VOTE,jester));until(s,g->!g.participants().get(jester).alive());assertTrue(s.individualWinners().contains(jester));assertNull(s.result());assertNotEquals(GamePhase.GAME_END,s.phase());
    }
    @Test void jesterPoisonIsNotIndividualWin(){
        GameSession s=game(20);turn(s,NightTurn.WITCH);UUID jester=role(s,RoleId.JESTER),witch=role(s,RoleId.WITCH);assertTrue(action(s,witch,ActionType.POISON,jester));phase(s,GamePhase.DAWN);assertFalse(s.participants().get(jester).alive());assertTrue(s.individualWinners().isEmpty());
    }
    @Test void reconnectPreservesRoleAndExpiresExactlyOnce(){
        GameSession s=game(8);UUID villager=role(s,RoleId.VILLAGER);RoleId before=s.participants().get(villager).role();s.disconnect(villager);for(int i=0;i<20;i++)s.tick();assertTrue(s.participants().get(villager).alive());assertTrue(s.join(villager,"DeRetour"));assertEquals(before,s.participants().get(villager).role());
        s.disconnect(villager);for(int i=0;i<60;i++)s.tick();assertFalse(s.participants().get(villager).alive());long count=s.drainEvents().stream().filter(e->e.key().equals("death")&&e.values().get("uuid").equals(villager.toString())).count();assertEquals(1,count);assertTrue(s.join(villager,"DeRetour"));assertFalse(s.participants().get(villager).alive());
    }
    @Test void duplicateConnectionNotificationsDoNotRestartGraceOrRepeatAnnouncements() {
        GameSession s = lobby(8, new GameRules(Map.of(), 6, 5));
        s.start(new RoleAssignmentService().preset(8));
        UUID villager = role(s, RoleId.VILLAGER);

        s.disconnect(villager);
        s.tick();
        s.disconnect(villager);
        for (int i = 0; i < 4; i++) s.tick();
        assertFalse(s.participants().get(villager).alive());

        assertTrue(s.join(villager, "DeRetour"));
        assertTrue(s.join(villager, "DeRetour"));
        List<GameEvent> events = s.drainEvents();
        assertEquals(1, events.stream().filter(e -> e.key().equals("disconnect")).count());
        assertEquals(1, events.stream().filter(e -> e.key().equals("reconnect")).count());
    }
    @Test void lateJoinDoesNotReceiveRole(){GameSession s=game(8);UUID stranger=new UUID(2,99);assertFalse(s.join(stranger,"Retard"));assertFalse(s.participants().containsKey(stranger));}
    @Test void wrongSessionAndExpiredPhaseCallbacksRejected(){
        GameSession s=game(8);turn(s,NightTurn.SEER);UUID seer=role(s,RoleId.SEER),target=role(s,RoleId.VILLAGER);assertFalse(s.submit(seer,ActionType.INSPECT,List.of(target),new ActionToken(UUID.randomUUID(),s.revision())));ActionToken token=s.token();s.pass(seer,token);assertFalse(s.submit(seer,ActionType.INSPECT,List.of(target),token));
    }
    @Test void forcedStopCancelsActionsAndCanStartAgain(){
        GameSession s=game(8);turn(s,NightTurn.SEER);ActionToken token=s.token();UUID seer=role(s,RoleId.SEER),target=role(s,RoleId.VILLAGER);s.stop();assertEquals(GameResult.Outcome.FORCED,s.result().outcome());assertFalse(s.submit(seer,ActionType.INSPECT,List.of(target),token));phase(s,GamePhase.LOBBY);for(int i=0;i<100;i++)s.tick();assertEquals(GamePhase.LOBBY,s.phase());s.participants().keySet().forEach(id->s.ready(id,true));s.start(new RoleAssignmentService().preset(8));assertEquals(GamePhase.ROLE_REVEAL,s.phase());assertFalse(s.submit(seer,ActionType.INSPECT,List.of(target),token));
    }
    @Test void allTenRolesAreUsableAcrossAutomaticCycle(){
        GameSession s=game(20);assertEquals(10,s.alive().stream().map(Participant::role).distinct().count());UUID cupid=role(s,RoleId.CUPID),guard=role(s,RoleId.GUARD),seer=role(s,RoleId.SEER),raven=role(s,RoleId.RAVEN),witch=role(s,RoleId.WITCH),village=role(s,RoleId.VILLAGER),wolf=role(s,RoleId.WEREWOLF);
        turn(s,NightTurn.CUPID);assertTrue(action(s,cupid,ActionType.CUPID,cupid,guard));assertEquals(NightTurn.GUARD,s.turn());assertTrue(action(s,guard,ActionType.PROTECT,village));assertEquals(NightTurn.SEER,s.turn());assertTrue(action(s,seer,ActionType.INSPECT,wolf));pack(s,village);turn(s,NightTurn.WITCH);assertTrue(action(s,witch,ActionType.HEAL));assertTrue(s.pass(witch,s.token()));assertEquals(NightTurn.RAVEN,s.turn());assertTrue(action(s,raven,ActionType.RAVEN,wolf));phase(s,GamePhase.MAYOR_ELECTION);for(Participant p:s.alive())assertTrue(action(s,p.id(),ActionType.VOTE,cupid));phase(s,GamePhase.DAY_DISCUSSION);assertEquals(cupid,s.mayor());phase(s,GamePhase.DAY_VOTE);for(Participant p:s.alive())assertTrue(action(s,p.id(),ActionType.VOTE,wolf));until(s,g->!g.participants().get(wolf).alive());assertEquals(2,s.night());assertTrue(s.participants().get(village).alive());
    }
    @Test void nightTacticsProtectTheLifePotionAndKeepCluesPrivate() {
        var rules = new GameRules(Map.of(), 6, 60, false, false, true);
        var session = lobby(8, rules);
        session.start(Map.of(RoleId.WEREWOLF, 2, RoleId.GUARD, 1, RoleId.WITCH, 1,
                RoleId.SEER, 1, RoleId.RAVEN, 1, RoleId.VILLAGER, 2));
        var guard = role(session, RoleId.GUARD);
        var seer = role(session, RoleId.SEER);
        var witch = role(session, RoleId.WITCH);
        var raven = role(session, RoleId.RAVEN);
        var wolf = role(session, RoleId.WEREWOLF);
        var protectedPlayer = role(session, RoleId.VILLAGER);
        var poisonTarget = session.alive().stream()
                .filter(player -> player.role() == RoleId.VILLAGER && !player.id().equals(protectedPlayer))
                .findFirst().orElseThrow().id();

        turn(session, NightTurn.GUARD);
        assertTrue(action(session, guard, ActionType.PROTECT, protectedPlayer));
        assertTrue(action(session, seer, ActionType.INSPECT, wolf));
        pack(session, protectedPlayer);
        turn(session, NightTurn.WITCH);
        assertTrue(session.packAttackWarded());
        assertEquals(Set.of(ActionType.POISON), session.availableActions(witch));
        assertFalse(action(session, witch, ActionType.HEAL, protectedPlayer));
        assertTrue(session.participants().get(witch).lifePotion());
        assertTrue(action(session, witch, ActionType.POISON, poisonTarget));
        assertEquals(NightTurn.RAVEN, session.turn());
        assertTrue(action(session, raven, ActionType.RAVEN, protectedPlayer));
        phase(session, GamePhase.DAWN);
        assertTrue(session.participants().get(protectedPlayer).alive());
        assertFalse(session.participants().get(poisonTarget).alive());
        assertTrue(session.nightClues(protectedPlayer).isEmpty());
        phase(session, GamePhase.MAYOR_ELECTION);
        assertEquals(List.of("raven-warning"), clueKeys(session, protectedPlayer));
        assertEquals(List.of("guard-intercepted"), clueKeys(session, guard));
        assertEquals(List.of("potion-death", "witch-warded"), clueKeys(session, witch));
        assertEquals(List.of("raven-marked"), clueKeys(session, raven));
        assertEquals(List.of("inspect"), clueKeys(session, seer));
        assertTrue(session.nightClues(wolf).isEmpty());
        assertTrue(session.nightClues(UUID.randomUUID()).isEmpty());
        assertTrue(session.drainEvents().stream()
                .filter(event -> Set.of("raven-warning", "guard-intercepted", "witch-warded", "raven-marked", "inspect").contains(event.key()))
                .allMatch(event -> event.recipient() != null));
        phase(session, GamePhase.DAY_VOTE);
        assertEquals(2, session.voteCounts().get(protectedPlayer));
        session.stop();
        phase(session, GamePhase.LOBBY);
        assertTrue(session.participants().keySet().stream().allMatch(id -> session.nightClues(id).isEmpty()));
    }

    private List<String> clueKeys(GameSession session, UUID owner) {
        return session.nightClues(owner).stream().map(clue -> clue.event().key()).toList();
    }

    @Test void tribunalKeepsBallotsPrivateAndQualifiesTiesAndTheRavensTarget() {
        var game = lobby(8, new GameRules(Map.of(), 6, 60, false, false, true, true));
        game.start(Map.of(RoleId.WEREWOLF, 2, RoleId.RAVEN, 1, RoleId.VILLAGER, 5));
        var raven = role(game, RoleId.RAVEN);
        var roster = List.copyOf(game.participants().keySet());
        var candidates = roster.stream().filter(id -> !id.equals(raven)).limit(4).toList();
        var marked = candidates.get(3);
        turn(game, NightTurn.RAVEN);
        assertTrue(action(game, raven, ActionType.RAVEN, marked));
        phase(game, GamePhase.DAY_NOMINATION);
        var oldToken = game.token();
        game.drainEvents();
        for (int i = 0; i < roster.size(); i++) {
            if (i < 6) assertTrue(action(game, roster.get(i), ActionType.VOTE, candidates.get(i / 2)));
            else assertTrue(game.pass(roster.get(i), game.token()));
        }
        assertEquals(game.rules().nominationSeconds(), game.remainingSeconds());
        assertTrue(game.drainEvents().isEmpty());
        assertTrue(game.participants().values().stream().allMatch(player -> player.votesCast() == 0));
        assertTrue(game.drainClosedBallots().isEmpty());
        phase(game, GamePhase.DAY_VOTE);
        assertEquals(Set.copyOf(candidates), game.voteCounts().keySet());
        assertEquals(2, game.voteCounts().get(marked));
        assertFalse(game.submit(raven, ActionType.VOTE, List.of(marked), oldToken));
        assertTrue(game.chronicle().stream().anyMatch(entry -> entry.key().equals("events.tribunal-finalists")));
        assertTrue(game.chronicle().stream().noneMatch(entry -> entry.values().containsKey("role") || entry.values().containsKey("voter")));
    }

    @Test void theVeilleesGiveFinalistsTheFloorBeforeASeparateBallot() {
        var rules = new GameRules(Map.of(), 6, 60, false, false, false, true, true);
        var game = lobby(8, rules);
        game.start(Map.of(RoleId.WEREWOLF, 2, RoleId.VILLAGER, 6));
        var roster = List.copyOf(game.participants().keySet());
        UUID first = roster.get(0), second = roster.get(1), observer = roster.get(2);
        phase(game, GamePhase.DAY_NOMINATION);
        game.drainEvents();
        assertTrue(action(game, first, ActionType.VOTE, first));
        assertTrue(action(game, second, ActionType.VOTE, second));
        assertTrue(action(game, observer, ActionType.VOTE, first));
        phase(game, GamePhase.DAY_DEFENSE);
        assertEquals(rules.defenseSeconds(), game.remainingSeconds());
        assertEquals(Map.of(first, 0, second, 0), game.voteCounts());
        assertTrue(game.voteBallots().isEmpty());
        assertTrue(game.drainEvents().stream().noneMatch(event -> event.values().containsKey("voter")));
        assertTrue(game.canPlead(first));
        assertTrue(game.canPlead(second));
        assertFalse(game.canPlead(observer));
        var defenseToken = game.token();
        assertFalse(action(game, first, ActionType.VOTE, second));
        assertTrue(game.pause());
        assertFalse(game.canPlead(first));
        assertTrue(game.resume());
        assertEquals(rules.defenseSeconds(), game.remainingSeconds());
        game.disconnect(second);
        assertFalse(game.canPlead(second));
        assertTrue(game.join(second, game.name(second)));
        assertTrue(game.canPlead(second));
        phase(game, GamePhase.DAY_VOTE);
        assertFalse(game.canPlead(first));
        assertEquals(rules.duration("day-vote") - rules.defenseSeconds(), game.remainingSeconds());
        assertFalse(game.submit(first, ActionType.VOTE, List.of(second), defenseToken));
        assertTrue(action(game, observer, ActionType.VOTE, second));
        assertFalse(action(game, observer, ActionType.VOTE, observer));
    }

    @Test void councilEventsHideCandleBallotsAndRequireLivingSupportForGrace() {
        var rules = new GameRules(Map.of(), 6, 60, false, false, false, false, true).withExpressPace();
        var game = lobby(8, rules);
        game.start(Map.of(RoleId.WEREWOLF, 2, RoleId.RAVEN, 1, RoleId.VILLAGER, 5));
        UUID voter = role(game, RoleId.VILLAGER);
        UUID wolf = role(game, RoleId.WEREWOLF);
        until(game, state -> state.night() == 2 && state.phase() == GamePhase.DAY_VOTE);
        assertEquals(GameSession.CouncilEvent.CHANDELLES, game.councilEvent());
        assertFalse(game.publicVote(true));
        assertEquals(28, game.remainingSeconds());
        game.drainEvents();
        assertTrue(action(game, voter, ActionType.VOTE, wolf));
        assertTrue(game.drainEvents().isEmpty());
        assertTrue(action(game, voter, ActionType.VOTE, wolf));
        until(game, state -> state.night() == 4 && state.turn() == NightTurn.RAVEN);
        assertTrue(action(game, role(game, RoleId.RAVEN), ActionType.RAVEN, wolf));
        phase(game, GamePhase.DAY_VOTE);
        assertEquals(GameSession.CouncilEvent.GRACE, game.councilEvent());
        assertEquals(3, game.graceMinimum());
        assertTrue(action(game, voter, ActionType.VOTE, wolf));
        assertEquals(3, game.voteCounts().get(wolf));
        phase(game, GamePhase.NIGHT_TRANSITION);
        assertTrue(game.participants().get(wolf).alive());
        assertTrue(game.chronicle().stream().anyMatch(entry -> entry.key().equals("events.council-reprieve")));
    }

    @Test void captainsSealIsPrivateUntilItCancelsOnePublicVerdict() {
        var session = lobby(8, new GameRules(Map.of(), 6, 60, false, false, false, true, true));
        session.start(new RoleAssignmentService().preset(8));
        phase(session, GamePhase.DAY_DISCUSSION);
        UUID captain = session.mayor();
        UUID target = session.alive().stream().map(Participant::id).filter(id -> !id.equals(captain)).findFirst().orElseThrow();
        var journalToken = session.token();
        assertFalse(action(session, target, ActionType.REPRIEVE, captain));
        assertFalse(action(session, captain, ActionType.REPRIEVE, captain));
        session.drainEvents();
        assertTrue(action(session, captain, ActionType.REPRIEVE, target));
        assertFalse(action(session, captain, ActionType.REPRIEVE, target));
        assertEquals(List.of(captain, target), session.drainEvents().stream().map(GameEvent::recipient).toList());
        assertTrue(session.chronicle().stream().noneMatch(event -> event.key().contains("reprieve")));
        phase(session, GamePhase.DAY_VOTE);
        assertFalse(session.submit(captain, ActionType.REPRIEVE, List.of(target), journalToken));
        for (var participant : session.alive()) assertTrue(action(session, participant.id(), ActionType.VOTE, target));
        phase(session, GamePhase.NIGHT_TRANSITION);
        assertTrue(session.participants().get(target).alive());
        assertTrue(session.chronicle().stream().anyMatch(event -> event.key().equals("events.reprieve-used")));
        phase(session, GamePhase.DAY_DISCUSSION);
        assertFalse(session.availableActions(captain).contains(ActionType.REPRIEVE));
    }

    @Test void ravensTargetCanExchangeItsBallotForRemovalOfTheMark() {
        var game = lobby(8, new GameRules(Map.of(), 6, 60, false, false, true, true));
        game.start(Map.of(RoleId.WEREWOLF, 2, RoleId.RAVEN, 1, RoleId.VILLAGER, 5));
        UUID raven = role(game, RoleId.RAVEN);
        UUID target = role(game, RoleId.VILLAGER);
        UUID wolf = role(game, RoleId.WEREWOLF);
        turn(game, NightTurn.RAVEN);
        assertTrue(action(game, raven, ActionType.RAVEN, target));
        phase(game, GamePhase.DAY_NOMINATION);
        assertFalse(action(game, target, ActionType.DEFY_RAVEN));
        for (var voter : game.alive()) if (!voter.id().equals(target)) {
            assertTrue(action(game, voter.id(), ActionType.VOTE, voter.id().equals(raven) ? raven : wolf));
        }
        phase(game, GamePhase.DAY_VOTE);
        assertEquals(2, game.voteCounts().get(target));
        assertTrue(action(game, target, ActionType.VOTE, wolf));
        assertFalse(action(game, raven, ActionType.DEFY_RAVEN));
        assertFalse(action(game, target, ActionType.DEFY_RAVEN, wolf));
        game.drainEvents();
        assertTrue(action(game, target, ActionType.DEFY_RAVEN));
        assertEquals(0, game.voteCounts().get(target));
        assertEquals(0, game.voteCounts().get(wolf));
        assertNull(game.selectedVote(target));
        assertFalse(action(game, target, ActionType.VOTE, wolf));
        assertFalse(action(game, target, ActionType.DEFY_RAVEN));
        assertEquals(List.of(new GameEvent("raven-defied", target, Map.of())), game.drainEvents());
        for (var voter : game.alive()) if (!voter.id().equals(target)) assertTrue(game.pass(voter.id(), game.token()));
        assertEquals(8, game.remainingSeconds());
        phase(game, GamePhase.NIGHT_TRANSITION);
        assertTrue(game.participants().get(target).alive());
    }
    @Test void eightPlayerFullGameReturnsToLobbyWithoutCommands(){
        GameSession s=game(8);Set<UUID> wolves=new HashSet<>();s.alive().stream().filter(p->p.role()==RoleId.WEREWOLF).forEach(p->wolves.add(p.id()));
        for(UUID wolf:wolves){phase(s,GamePhase.DAY_VOTE);for(Participant p:s.alive())assertTrue(action(s,p.id(),ActionType.VOTE,wolf));until(s,g->!g.participants().get(wolf).alive());}
        assertEquals(GamePhase.GAME_END,s.phase());assertEquals(GameResult.Outcome.VILLAGE,s.result().outcome());assertEquals(6,s.result().winners().size());phase(s,GamePhase.LOBBY);assertTrue(s.participants().values().stream().allMatch(p->p.role()==null&&!p.ready()));
    }
    @Test void electionRunoffAndSeededTieAreDeterministic(){
        List<UUID> elected=new ArrayList<>();
        for(int run=0;run<2;run++){
            GameSession s=game(8);phase(s,GamePhase.MAYOR_ELECTION);List<UUID> ids=new ArrayList<>(s.participants().keySet());UUID a=ids.get(0),b=ids.get(1);
            for(int j=0;j<ids.size();j++)assertTrue(action(s,ids.get(j),ActionType.VOTE,j<4?a:b));
            phase(s,GamePhase.TIE_BREAK);assertEquals(Set.of(a,b),new HashSet<>(s.eligibleTargets(ids.get(0),ActionType.VOTE)));
            assertFalse(action(s,ids.get(0),ActionType.VOTE,ids.get(2)));
            for(int j=0;j<ids.size();j++)assertTrue(action(s,ids.get(j),ActionType.VOTE,j<4?a:b));
            phase(s,GamePhase.DAY_DISCUSSION);assertTrue(Set.of(a,b).contains(s.mayor()));elected.add(s.mayor());
            assertTrue(s.auditTrail().stream().anyMatch(e->e.event().equals("deterministic-choice")&&e.seed()==781));
            assertTrue(s.drainEvents().stream().filter(e->e.recipient()==null).noneMatch(e->e.values().containsKey("seed")));
        }
        assertEquals(elected.get(0),elected.get(1));
    }
    @Test void runoffWithoutBallotsElectsOneOfTheRemainingFinalists() {
        for (boolean abstain : List.of(false, true)) {
            GameSession s = game(8);
            phase(s, GamePhase.MAYOR_ELECTION);
            List<UUID> ids = s.alive().stream().map(Participant::id).toList();
            Set<UUID> finalists = Set.of(ids.get(0), ids.get(1));
            for (int i = 0; i < ids.size(); i++) {
                assertTrue(action(s, ids.get(i), ActionType.VOTE, ids.get(i % 2)));
            }
            phase(s, GamePhase.TIE_BREAK);
            if (abstain) {
                for (UUID id : ids) assertTrue(s.pass(id, s.token()));
            }
            phase(s, GamePhase.DAY_DISCUSSION);
            assertTrue(finalists.contains(s.mayor()));
        }
    }

    @Test void successiveGamesReuseTheSeedAndIsolateTheAuditWhileRejectingOldActions() {
        GameSession s = lobby(8, GameRules.acceleratedDefaults());
        var counts = Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 7);
        List<UUID> ids = s.alive().stream().map(Participant::id).toList();
        UUID wolf = ids.getLast();
        var fixed = Map.of(wolf, RoleId.WEREWOLF);

        s.start(counts, fixed);
        phase(s, GamePhase.DAY_VOTE);
        UUID firstCaptain = s.mayor();
        ActionToken firstVote = s.token();
        for (UUID id : ids) assertTrue(action(s, id, ActionType.VOTE, wolf));
        assertEquals(GameResult.Outcome.VILLAGE, s.result().outcome());
        assertEquals(1, s.auditTrail().size());

        phase(s, GamePhase.LOBBY);
        assertTrue(s.auditTrail().isEmpty());
        for (UUID id : ids) assertTrue(s.ready(id, true));
        s.start(counts, fixed);
        phase(s, GamePhase.DAY_VOTE);
        assertEquals(firstCaptain, s.mayor());
        assertFalse(s.submit(ids.getFirst(), ActionType.VOTE, List.of(wolf), firstVote));
        for (UUID id : ids) assertTrue(action(s, id, ActionType.VOTE, wolf));
        assertEquals(GameResult.Outcome.VILLAGE, s.result().outcome());
        assertEquals(1, s.auditTrail().size());
    }
    @Test void captainBreaksPublicTieButHasOneOrdinaryVote(){
        GameSession s=game(8);UUID captain=role(s,RoleId.SEER);phase(s,GamePhase.MAYOR_ELECTION);for(Participant p:s.alive())assertTrue(action(s,p.id(),ActionType.VOTE,captain));phase(s,GamePhase.DAY_VOTE);
        UUID wolf=role(s,RoleId.WEREWOLF),village=role(s,RoleId.VILLAGER);List<Participant> players=s.alive();
        for(int i=0;i<players.size();i++)assertTrue(action(s,players.get(i).id(),ActionType.VOTE,i<4?wolf:village));
        assertEquals(4,s.voteCounts().get(wolf));assertEquals(4,s.voteCounts().get(village));phase(s,GamePhase.TIE_BREAK);
        assertFalse(action(s,village,ActionType.VOTE,wolf));assertTrue(action(s,captain,ActionType.VOTE,wolf));assertFalse(s.participants().get(wolf).alive());assertEquals(GamePhase.NIGHT_TRANSITION,s.phase());
    }

    @Test void decisiveElectionDoesNotAnnounceADrawAndPreservesSubsequentSeededChoices() {
        GameSession s = game(10);
        UUID elected = role(s, RoleId.SEER);
        phase(s, GamePhase.MAYOR_ELECTION);
        for (Participant player : s.alive()) assertTrue(action(s, player.id(), ActionType.VOTE, elected));
        phase(s, GamePhase.DAY_VOTE);
        assertEquals(elected, s.mayor());
        assertTrue(s.auditTrail().isEmpty());
        assertFalse(s.drainEvents().stream().anyMatch(e -> e.key().equals("deterministic-choice")));

        for (Participant player : s.alive()) assertTrue(action(s, player.id(), ActionType.VOTE, elected));
        phase(s, GamePhase.DEATH_RESOLUTION);
        List<UUID> successors = s.alive().stream().map(Participant::id).sorted().toList();
        Random previousSequence = new Random(s.seed());
        previousSequence.nextInt(1);
        UUID expected = successors.get(previousSequence.nextInt(successors.size()));
        phase(s, GamePhase.NIGHT_TRANSITION);
        assertEquals(expected, s.mayor());
        assertEquals(List.of(expected), s.auditTrail().stream().map(GameSession.AuditRecord::player).toList());
    }

    @Test void deadCaptainChoosesLivingSuccessor(){
        GameSession s=game(8);UUID captain=role(s,RoleId.SEER),successor=role(s,RoleId.VILLAGER);phase(s,GamePhase.MAYOR_ELECTION);for(Participant p:s.alive())assertTrue(action(s,p.id(),ActionType.VOTE,captain));phase(s,GamePhase.DAY_VOTE);for(Participant p:s.alive())assertTrue(action(s,p.id(),ActionType.VOTE,captain));phase(s,GamePhase.DEATH_RESOLUTION);
        assertFalse(s.participants().get(captain).alive());assertTrue(s.availableActions(captain).contains(ActionType.SUCCESSOR));assertFalse(action(s,captain,ActionType.SUCCESSOR,captain));assertTrue(action(s,captain,ActionType.SUCCESSOR,successor));assertEquals(successor,s.mayor());assertEquals(GamePhase.NIGHT_TRANSITION,s.phase());
    }
    @Test void captainSuccessionTimeoutIsDeterministic(){
        List<UUID> chosen=new ArrayList<>();for(int run=0;run<2;run++){
            GameSession s=game(8);UUID captain=role(s,RoleId.SEER);phase(s,GamePhase.MAYOR_ELECTION);for(Participant p:s.alive())assertTrue(action(s,p.id(),ActionType.VOTE,captain));phase(s,GamePhase.DAY_VOTE);for(Participant p:s.alive())assertTrue(action(s,p.id(),ActionType.VOTE,captain));phase(s,GamePhase.DEATH_RESOLUTION);assertEquals(15,s.remainingSeconds());phase(s,GamePhase.NIGHT_TRANSITION);assertNotNull(s.mayor());assertNotEquals(captain,s.mayor());chosen.add(s.mayor());
        }assertEquals(chosen.get(0),chosen.get(1));
    }
    @Test void guardMayProtectSamePersonAfterAnInterveningSkippedNight(){
        GameSession s=game(6);turn(s,NightTurn.GUARD);UUID guard=role(s,RoleId.GUARD);assertTrue(action(s,guard,ActionType.PROTECT,guard));
        until(s,g->g.night()==2&&g.phase()==GamePhase.NIGHT_ACTIONS&&g.turn()==NightTurn.GUARD);assertTrue(s.pass(guard,s.token()));
        until(s,g->g.night()==3&&g.phase()==GamePhase.NIGHT_ACTIONS&&g.turn()==NightTurn.GUARD);assertTrue(action(s,guard,ActionType.PROTECT,guard));
    }
    @Test void unusableLifePotionDoesNotDisplayIllegalHealButton(){
        GameSession s=game(8);turn(s,NightTurn.WITCH);UUID witch=role(s,RoleId.WITCH),wolf=role(s,RoleId.WEREWOLF);assertNull(s.wolfVictim());assertFalse(s.availableActions(witch).contains(ActionType.HEAL));assertTrue(action(s,witch,ActionType.POISON,wolf));assertNotEquals(GamePhase.NIGHT_ACTIONS,s.phase());
        until(s,g->g.night()==2&&g.phase()==GamePhase.DAWN);assertTrue(s.participants().get(witch).lifePotion());
    }
    @Test void deadVoterCannotVoteAndDeadTargetCannotReceiveVote(){
        GameSession s=game(8);UUID witch=role(s,RoleId.WITCH),dead=role(s,RoleId.VILLAGER);turn(s,NightTurn.WITCH);assertTrue(action(s,witch,ActionType.POISON,dead));phase(s,GamePhase.DAY_VOTE);assertFalse(action(s,dead,ActionType.VOTE,witch));assertFalse(action(s,witch,ActionType.VOTE,dead));assertFalse(s.voteCounts().containsKey(dead));
    }
    @Test void hunterLastShotResolvesBeforeVillageVictory(){
        GameSession s=lobby(6);s.start(Map.of(RoleId.WEREWOLF,1,RoleId.HUNTER,1,RoleId.VILLAGER,4));UUID hunter=role(s,RoleId.HUNTER),wolf=role(s,RoleId.WEREWOLF);pack(s,hunter);phase(s,GamePhase.DEATH_RESOLUTION);assertNull(s.result());assertTrue(action(s,hunter,ActionType.SHOOT,wolf));assertEquals(GameResult.Outcome.VILLAGE,s.result().outcome());assertFalse(s.participants().get(wolf).alive());
    }
    @Test void invalidTimersAndBoundsRejectConfiguration(){
        assertThrows(IllegalArgumentException.class,()->new GameRules(Map.of("day-discussion",29),6,60));
        assertThrows(IllegalArgumentException.class,()->new GameRules(Map.of("pack",61),6,60));
        assertThrows(IllegalArgumentException.class,()->new GameRules(Map.of("night-transition",2),6,60));
        assertThrows(IllegalArgumentException.class,()->new GameRules(Map.of("not-a-phase",10),6,60));
        assertThrows(IllegalArgumentException.class,()->new GameRules(Map.of(),5,60));
    }

    @Test void publicVoteResultsIncludeTotalsAtClosureButPackChoicesRemainPrivate(){
        GameSession s=game(8);UUID village=role(s,RoleId.VILLAGER);pack(s,village);turn(s,NightTurn.WITCH);
        var nightEvents=s.drainEvents();assertTrue(nightEvents.stream().filter(e->e.key().equals("selection")).allMatch(e->e.recipient()!=null));assertTrue(nightEvents.stream().noneMatch(e->e.key().equals("vote-results")));
        phase(s,GamePhase.DAY_VOTE);s.drainEvents();UUID wolf=role(s,RoleId.WEREWOLF);for(Participant p:s.alive())assertTrue(action(s,p.id(),ActionType.VOTE,wolf));until(s,g->!g.participants().get(wolf).alive());
        var results=s.drainEvents().stream().filter(e->e.key().equals("vote-results")).toList();assertEquals(1,results.size());assertNull(results.getFirst().recipient());assertTrue(results.getFirst().values().get("totals").contains(s.name(wolf)+" : 7"));assertEquals(s.name(wolf),results.getFirst().values().get("result"));
    }

    @Test void witchCannotSpendLifePotionOnAVictimWhoAbandonedDuringHerTurn(){
        GameSession s=lobby(8,new GameRules(Map.of(),6,5));s.start(new RoleAssignmentService().preset(8));UUID victim=role(s,RoleId.VILLAGER),witch=role(s,RoleId.WITCH);pack(s,victim);turn(s,NightTurn.WITCH);assertTrue(s.availableActions(witch).contains(ActionType.HEAL));
        s.disconnect(victim);for(int i=0;i<5;i++)s.tick();assertFalse(s.participants().get(victim).alive());assertNull(s.wolfVictim());assertFalse(s.availableActions(witch).contains(ActionType.HEAL));assertFalse(action(s,witch,ActionType.HEAL));assertTrue(s.participants().get(witch).lifePotion());
    }

    @Test void promptsOpenedByAbandonRetainFullDurationAtFifteenSecondsAndAtOneSecond() {
        // 15 s standard successor prompt
        GameSession standard = lobby(6, new GameRules(Map.of(), 6, 5));
        standard.start(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5));
        UUID captain = role(standard, RoleId.VILLAGER);
        phase(standard, GamePhase.MAYOR_ELECTION);
        for (Participant p : standard.alive()) assertTrue(action(standard, p.id(), ActionType.VOTE, captain));
        phase(standard, GamePhase.DAY_DISCUSSION);
        standard.disconnect(captain);
        for (int i = 0; i < 5; i++) standard.tick();
        assertEquals(GamePhase.DEATH_RESOLUTION, standard.phase());
        assertEquals(15, standard.remainingSeconds(), "Le prompt de succession ne doit pas perdre 1 s dans le tick d'abandon.");

        // 1 s accelerated shoot prompt via lover heartbreak on abandon
        GameRules oneSec = new GameRules(Map.of("shoot", 1, "successor", 1, "day-discussion", 10), 6, 5, true);
        GameSession fast = lobby(6, oneSec);
        fast.start(Map.of(RoleId.WEREWOLF, 1, RoleId.CUPID, 1, RoleId.HUNTER, 1, RoleId.VILLAGER, 3));
        UUID cupid = role(fast, RoleId.CUPID), hunter = role(fast, RoleId.HUNTER), wolf = role(fast, RoleId.WEREWOLF);
        UUID lover = role(fast, RoleId.VILLAGER);
        turn(fast, NightTurn.CUPID);
        assertTrue(action(fast, cupid, ActionType.CUPID, hunter, lover));
        turn(fast, NightTurn.PACK);
        assertTrue(fast.pass(wolf, fast.token()));
        phase(fast, GamePhase.MAYOR_ELECTION);
        for (Participant p : fast.alive()) assertTrue(action(fast, p.id(), ActionType.VOTE, cupid));
        phase(fast, GamePhase.DAY_DISCUSSION);
        fast.disconnect(lover);
        for (int i = 0; i < 5; i++) fast.tick();
        assertEquals(GamePhase.DEATH_RESOLUTION, fast.phase(), "Un prompt de 1 s ne doit pas expirer sur le tick qui le crée.");
        assertEquals(1, fast.remainingSeconds());
        assertEquals(Set.of(ActionType.SHOOT), fast.availableActions(hunter));
        assertTrue(action(fast, hunter, ActionType.SHOOT, wolf));
        assertEquals(GameResult.Outcome.VILLAGE, fast.result().outcome());
    }

    @Test void whiteWolfDuelSkipsTargetlessPackTurnAndSoloWhiteWolfSkipsWhiteKill() {
        GameSession duel = lobby(6);
        duel.start(Map.of(RoleId.WEREWOLF, 1, RoleId.WHITE_WOLF, 1, RoleId.VILLAGER, 4));
        UUID white = role(duel, RoleId.WHITE_WOLF), wolf = role(duel, RoleId.WEREWOLF);
        List<UUID> villagers = duel.alive().stream().filter(p -> p.role() == RoleId.VILLAGER).map(Participant::id).toList();

        pack(duel, villagers.get(0));
        phase(duel, GamePhase.MAYOR_ELECTION);
        for (Participant p : duel.alive()) assertTrue(action(duel, p.id(), ActionType.VOTE, white));
        phase(duel, GamePhase.DAY_VOTE);
        for (Participant p : duel.alive()) assertTrue(action(duel, p.id(), ActionType.VOTE, villagers.get(1)));
        until(duel, g -> g.night() == 2 && g.turn() == NightTurn.PACK);
        for (Participant p : duel.alive()) if (p.role().isWolf()) assertTrue(action(duel, p.id(), ActionType.PACK_VOTE, villagers.get(2)));
        turn(duel, NightTurn.WHITE_WOLF);
        assertTrue(duel.pass(white, duel.token()));
        phase(duel, GamePhase.DAY_VOTE);
        for (Participant p : duel.alive()) assertTrue(action(duel, p.id(), ActionType.VOTE, villagers.get(3)));

        // Night 3 (odd): only white + wolf alive -> PACK must be skipped directly to DAWN
        until(duel, g -> g.night() == 3 && g.phase() == GamePhase.NIGHT_TRANSITION);
        while (duel.phase() == GamePhase.NIGHT_TRANSITION) duel.tick();
        assertEquals(GamePhase.DAWN, duel.phase(), "Le tour PACK sans cible non-loup doit être sauté.");

        // Day 3 tie -> mayor passes -> Night 4 (even): PACK skipped directly to WHITE_WOLF
        phase(duel, GamePhase.DAY_VOTE);
        assertTrue(action(duel, white, ActionType.VOTE, wolf));
        assertTrue(action(duel, wolf, ActionType.VOTE, white));
        phase(duel, GamePhase.TIE_BREAK);
        assertTrue(duel.pass(white, duel.token()));
        while (duel.phase() == GamePhase.NIGHT_TRANSITION) duel.tick();
        assertEquals(GamePhase.NIGHT_ACTIONS, duel.phase());
        assertEquals(NightTurn.WHITE_WOLF, duel.turn());
        assertTrue(action(duel, white, ActionType.WHITE_KILL, wolf));
        assertEquals(GameResult.Outcome.WHITE_WOLF, duel.result().outcome());

        // Solo White Wolf on Night 2 skips WHITE_WOLF when no other wolf is alive
        GameSession solo = lobby(6);
        solo.start(Map.of(RoleId.WEREWOLF, 1, RoleId.WHITE_WOLF, 1, RoleId.VILLAGER, 4));
        UUID soloWhite = role(solo, RoleId.WHITE_WOLF), deadWolf = role(solo, RoleId.WEREWOLF);
        turn(solo, NightTurn.PACK);
        assertTrue(solo.pass(soloWhite, solo.token()));
        assertTrue(solo.pass(deadWolf, solo.token()));
        phase(solo, GamePhase.MAYOR_ELECTION);
        for (Participant p : solo.alive()) assertTrue(action(solo, p.id(), ActionType.VOTE, soloWhite));
        phase(solo, GamePhase.DAY_VOTE);
        for (Participant p : solo.alive()) assertTrue(action(solo, p.id(), ActionType.VOTE, deadWolf));
        until(solo, g -> g.night() == 2 && g.turn() == NightTurn.PACK);
        UUID targetVillager = role(solo, RoleId.VILLAGER);
        assertTrue(action(solo, soloWhite, ActionType.PACK_VOTE, targetVillager));
        while (solo.phase() == GamePhase.NIGHT_ACTIONS && solo.turn() == NightTurn.PACK) solo.tick();
        assertEquals(GamePhase.DAWN, solo.phase(), "Le tour WHITE_WOLF sans autre loup vivant doit être sauté.");
    }

    @Test void abandonOfLastPendingVoterStartsFullEightSecondReviewAndAbandonOfSoleActorAdvancesTurn() {
        GameSession voteGame = lobby(6, new GameRules(Map.of(), 6, 5));
        voteGame.start(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5));
        UUID wolf = role(voteGame, RoleId.WEREWOLF);
        List<UUID> villagers = voteGame.alive().stream().filter(p -> p.role() == RoleId.VILLAGER).map(Participant::id).toList();
        UUID afk = villagers.getLast();
        turn(voteGame, NightTurn.PACK);
        assertTrue(voteGame.pass(wolf, voteGame.token()));
        phase(voteGame, GamePhase.MAYOR_ELECTION);
        for (Participant p : voteGame.alive()) assertTrue(action(voteGame, p.id(), ActionType.VOTE, villagers.getFirst()));
        phase(voteGame, GamePhase.DAY_VOTE);
        for (Participant p : voteGame.alive()) {
            if (!p.id().equals(afk)) assertTrue(action(voteGame, p.id(), ActionType.VOTE, wolf));
        }
        assertTrue(voteGame.remainingSeconds() > 8);
        voteGame.disconnect(afk);
        for (int i = 0; i < 5; i++) voteGame.tick();
        assertEquals(GamePhase.DAY_VOTE, voteGame.phase());
        assertEquals(8, voteGame.remainingSeconds(), "La fenêtre de révision créée par un abandon doit conserver ses 8 s complètes.");

        // Sole night actor abandoning immediately advances the night turn
        GameSession nightGame = lobby(8, new GameRules(Map.of(), 6, 5));
        nightGame.start(new RoleAssignmentService().preset(8));
        turn(nightGame, NightTurn.SEER);
        UUID seer = role(nightGame, RoleId.SEER);
        nightGame.disconnect(seer);
        for (int i = 0; i < 5; i++) nightGame.tick();
        assertEquals(GamePhase.NIGHT_ACTIONS, nightGame.phase());
        assertEquals(NightTurn.PACK, nightGame.turn());
        assertEquals(30, nightGame.remainingSeconds());
    }

    @Test void voteBallotsAndJesterIndividualUuidContractAreExposed() {
        GameSession s = lobby(6);
        s.start(Map.of(RoleId.WEREWOLF, 1, RoleId.JESTER, 1, RoleId.VILLAGER, 4));
        assertTrue(s.voteBallots().isEmpty());
        UUID wolf = role(s, RoleId.WEREWOLF), jester = role(s, RoleId.JESTER), villager = role(s, RoleId.VILLAGER);
        turn(s, NightTurn.PACK);
        assertTrue(action(s, wolf, ActionType.PACK_VOTE, villager));
        assertEquals(Map.of(wolf, villager), s.voteBallots());
        assertThrows(UnsupportedOperationException.class, () -> s.voteBallots().clear());
        assertTrue(s.pass(wolf, s.token()));
        assertTrue(s.voteBallots().isEmpty());

        phase(s, GamePhase.MAYOR_ELECTION);
        for (Participant p : s.alive()) assertTrue(action(s, p.id(), ActionType.VOTE, villager));
        phase(s, GamePhase.DAY_VOTE);
        s.drainEvents();
        for (Participant p : s.alive()) assertTrue(action(s, p.id(), ActionType.VOTE, jester));
        until(s, g -> !g.participants().get(jester).alive());
        var individualEvents = s.drainEvents().stream().filter(e -> e.key().equals("individual")).toList();
        assertEquals(1, individualEvents.size());
        assertEquals(s.name(jester), individualEvents.getFirst().values().get("player"));
        assertEquals(jester.toString(), individualEvents.getFirst().values().get("uuid"));
    }

    @Test void devModeSupportsThreePlayerFullGameCycle() {
        GameRules dev = GameRules.devRules(Map.of(), 3, 5, true);
        GameSession s = lobby(3, dev);
        s.start(Map.of(RoleId.WEREWOLF, 1, RoleId.SEER, 1, RoleId.GUARD, 1));
        UUID guard = role(s, RoleId.GUARD), seer = role(s, RoleId.SEER), wolf = role(s, RoleId.WEREWOLF);
        turn(s, NightTurn.GUARD);
        assertTrue(action(s, guard, ActionType.PROTECT, seer));
        turn(s, NightTurn.SEER);
        assertTrue(action(s, seer, ActionType.INSPECT, wolf));
        turn(s, NightTurn.PACK);
        assertTrue(action(s, wolf, ActionType.PACK_VOTE, seer));
        phase(s, GamePhase.MAYOR_ELECTION);
        for (Participant p : s.alive()) assertTrue(action(s, p.id(), ActionType.VOTE, seer));
        phase(s, GamePhase.DAY_VOTE);
        assertTrue(action(s, guard, ActionType.VOTE, wolf));
        assertTrue(action(s, seer, ActionType.VOTE, wolf));
        assertTrue(action(s, wolf, ActionType.VOTE, guard));
        assertEquals(GamePhase.GAME_END, s.phase());
        assertEquals(GameResult.Outcome.VILLAGE, s.result().outcome());
        assertEquals(Set.of(guard, seer), s.result().winners());
    }
}
