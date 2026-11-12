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
            assertEquals(counts.get(role).longValue(), first.alive().stream().filter(player -> player.role() == role).count());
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
    @Test void captainBreaksPublicTieButHasOneOrdinaryVote(){
        GameSession s=game(8);UUID captain=role(s,RoleId.SEER);phase(s,GamePhase.MAYOR_ELECTION);for(Participant p:s.alive())assertTrue(action(s,p.id(),ActionType.VOTE,captain));phase(s,GamePhase.DAY_VOTE);
        UUID wolf=role(s,RoleId.WEREWOLF),village=role(s,RoleId.VILLAGER);List<Participant> players=s.alive();
        for(int i=0;i<players.size();i++)assertTrue(action(s,players.get(i).id(),ActionType.VOTE,i<4?wolf:village));
        assertEquals(4,s.voteCounts().get(wolf));assertEquals(4,s.voteCounts().get(village));phase(s,GamePhase.TIE_BREAK);
        assertFalse(action(s,village,ActionType.VOTE,wolf));assertTrue(action(s,captain,ActionType.VOTE,wolf));assertFalse(s.participants().get(wolf).alive());assertEquals(GamePhase.NIGHT_TRANSITION,s.phase());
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

}
