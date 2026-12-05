package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.action.*;
import fr.marcy.nocturne.game.seating.LogicalSeating;
import fr.marcy.nocturne.game.vote.VoteManager;
import fr.marcy.nocturne.game.win.*;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.*;
import java.util.*;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;

/**
 * Deterministic, single-threaded rules engine. Paper calls tick once per second on its
 * scheduler. Inventory callbacks carry a session/phase token; no world API lives here.
 */
public final class GameSession {
    private final UUID sessionId=UUID.randomUUID();
    private final GameRules rules;
    private final long seed;
    private final Random random;
    private final PhaseController controller=new PhaseController();
    private final Map<UUID,Participant> participants=new LinkedHashMap<>();
    private final List<GameEvent> events=new ArrayList<>();
    private final Map<UUID, Integer> closedBallots = new HashMap<>();
    private final Map<UUID, ArrayDeque<NightClue>> nightClues = new HashMap<>();
    private static final int MAX_NIGHT_CLUES = 63;
    public record NightClue(int night, GameEvent event) {}
    public record ChronicleEntry(int night, String key, Map<String, String> values) {
        public static ChronicleEntry ending(int night, GameResult.Outcome outcome) {
            if (outcome == GameResult.Outcome.FORCED) return null;
            return visible(night, "end." + outcome.name().toLowerCase(Locale.ROOT).replace('_', '-'), Map.of());
        }

        public boolean isEnding() { return key.startsWith("end."); }

        public static ChronicleEntry visible(int night, String key, Map<?, ?> source) {
            String field = switch (key) {
                case "death.announced", "events.mayor", "events.raven", "events.individual", "events.reprieve-used",
                        "events.idiot-revealed", "events.revealed-villager" -> "player";
                case "events.tribunal-finalists", "events.electorate-chosen" -> "players";
                case "events.council-grace" -> "minimum";
                case "chronicle.vote-result" -> "result";
                case "end.village", "end.wolves", "end.white-wolf", "end.lovers", "end.draw" -> "";
                case "events.tribunal-open", "events.council-candles", "events.council-reprieve",
                        "events.village-powers-lost", "events.captain-abolished", "events.bear-growl" -> "";
                default -> null;
            };
            if (field == null || night < 0) return null;
            if (field.isEmpty()) return new ChronicleEntry(night, key, Map.of());
            if (!(source.get(field) instanceof String value) || value.isBlank() || value.length() > 512) return null;
            return new ChronicleEntry(night, key, Map.of(field, value));
        }
    }
    private final ArrayDeque<ChronicleEntry> chronicle = new ArrayDeque<>();
    private static final int MAX_CHRONICLE_ENTRIES = 84;
    private final List<AuditRecord> auditTrail=new ArrayList<>();
    /** Internal deterministic evidence. Never send this seed to participants or admin GUIs. */
    public record AuditRecord(String event, UUID player, long seed, long revision) {}
    private final Map<ActionType,BiPredicate<UUID,List<UUID>>> handlers=new EnumMap<>(ActionType.class);
    private final Map<UUID,Integer> disconnected=new HashMap<>();
    private final Map<UUID,UUID> lastProtection=new HashMap<>();
    private final Map<UUID,Integer> lastProtectionNight=new HashMap<>();
    private final Set<UUID> protectedPlayers=new LinkedHashSet<>(),savedPlayers=new LinkedHashSet<>(),poisonedPlayers=new LinkedHashSet<>();
    private final Set<UUID> acted=new HashSet<>(),individualWinners=new LinkedHashSet<>(),hunterTriggered=new HashSet<>();
    private final ArrayDeque<NightActionResolver.Death> deathQueue=new ArrayDeque<>();
    private final ArrayDeque<UUID> hunters=new ArrayDeque<>(),successions=new ArrayDeque<>();
    private VoteManager votes;
    private NightTurn turn;
    private long revision;
    private int remainingSeconds,phaseDuration,night;
    private int reviewSeconds=-1;
    private int nightTurnIndex=-1;
    private UUID mayor,packVictim,whiteVictim,ravenTarget,pendingHunter,pendingSuccessor;
    private final ArrayDeque<UUID> scapegoats = new ArrayDeque<>();
    private UUID pendingScapegoat;
    private Set<UUID> restrictedElectorate = Set.of();
    private int restrictedDay = -1;
    private boolean captainAbolished, verdictRunoff;
    private boolean electionRunoff;
    private LogicalSeating seating;
    private Set<UUID> packAttackers = Set.of();
    private final Map<UUID, Integer> rustDeadlines = new LinkedHashMap<>();
    private record ConcealedDeath(UUID player, RoleId role, DeathCause cause) {}
    private final List<ConcealedDeath> concealedDeaths = new ArrayList<>();
    private boolean concealingDeaths;
    public enum CouncilEvent { NONE, CHANDELLES, GRACE }
    private CouncilEvent councilEvent = CouncilEvent.NONE;
    private boolean reprieveGranted;
    private UUID reprieved;
    private boolean ravenDefied;
    private GameResult result;
    private Snapshot paused,suspended;
    private Continuation continuation;
    private enum Continuation { RESUME, DAWN, NEXT_NIGHT }
    private record Snapshot(GamePhase phase,NightTurn turn,int remaining,int duration,int review) {}

    public GameSession(GameRules rules,long seed){
        this.rules=Objects.requireNonNull(rules);this.seed=seed;this.random=new Random(seed);
        handlers.put(ActionType.VOTE,this::vote);
        handlers.put(ActionType.PACK_VOTE,this::packVote);
        handlers.put(ActionType.CUPID,this::cupid);
        handlers.put(ActionType.PROTECT,this::protect);
        handlers.put(ActionType.INSPECT,this::inspect);
        handlers.put(ActionType.FOX_SNIFF,this::foxSniff);
        handlers.put(ActionType.WHITE_KILL,this::whiteKill);
        handlers.put(ActionType.HEAL,this::heal);
        handlers.put(ActionType.POISON,this::poison);
        handlers.put(ActionType.RAVEN,this::raven);
        handlers.put(ActionType.SHOOT,this::shoot);
        handlers.put(ActionType.SUCCESSOR,this::successor);
        handlers.put(ActionType.ELECTORATE,this::chooseElectorate);
        handlers.put(ActionType.REPRIEVE,this::grantReprieve);
        handlers.put(ActionType.DEFY_RAVEN,(actor, unused) -> defyRaven(actor));
    }
    public UUID sessionId(){return sessionId;}
    /** Internal diagnostic seed, never a player-facing value. */
    public long seed(){return seed;}
    public List<AuditRecord> auditTrail(){return List.copyOf(auditTrail);}
    public long revision(){return revision;}
    public GameRules rules(){return rules;}
    public GamePhase phase(){return controller.phase();}
    public NightTurn turn(){return turn;}
    public int night(){return night;}
    public int remainingSeconds(){return reviewSeconds < 0 ? remainingSeconds : Math.min(remainingSeconds, reviewSeconds);}
    public int phaseDuration(){return phaseDuration;}
    public ActionToken token(){return new ActionToken(sessionId,revision);}
    public UUID mayor(){return mayor;}
    public boolean officialProfile(){return rules.ruleProfile()==RuleProfile.THIERCELIEUX;}
    public boolean villageRunoff(){return verdictRunoff;}
    public UUID wolfVictim(){return packVictim;}
    public boolean packAttackWarded() {
        return rules.nightTactics() && packVictim != null && protectedPlayers.contains(packVictim);
    }
    public List<NightClue> nightClues(UUID viewer) {
        var clues = nightClues.get(viewer);
        return clues == null ? List.of() : List.copyOf(clues);
    }
    public List<ChronicleEntry> chronicle() { return List.copyOf(chronicle); }
    public UUID ravenTarget(){return ravenTarget;}
    public CouncilEvent councilEvent() { return councilEvent; }
    public boolean publicVote(boolean configured) {
        return configured && phase() != GamePhase.DAY_NOMINATION && phase() != GamePhase.DAY_DEFENSE
                && (phase() != GamePhase.DAY_VOTE || councilEvent != CouncilEvent.CHANDELLES);
    }
    public boolean canPlead(UUID actor) {
        return phase() == GamePhase.DAY_DEFENSE && votes.candidates().contains(actor)
                && alive(actor) && participants.get(actor).connected();
    }
    public GameResult result(){return result;}
    public Map<UUID,Participant> participants(){return Collections.unmodifiableMap(participants);}
    public List<Participant> alive(){return participants.values().stream().filter(Participant::alive).toList();}
    /** Public status is held until dawn for deaths that take effect secretly at night. */
    public boolean publiclyAlive(UUID id) {
        return alive(id) || concealedDeaths.stream().anyMatch(death -> death.player().equals(id));
    }
    public int publicLivingCount() {
        return (int) participants.keySet().stream().filter(this::publiclyAlive).count();
    }
    public List<UUID> foxTrio(UUID center) {
        if(center==null)return List.of();
        LogicalSeating circle=seating==null?new LogicalSeating(List.copyOf(participants.keySet())):seating;
        return circle.trio(center,new LinkedHashSet<>(livingIds()));
    }
    public String name(UUID id){return id==null?"—":participants.containsKey(id)?participants.get(id).name():id.toString();}
    public List<GameEvent> drainEvents(){List<GameEvent> drained=List.copyOf(events);events.clear();return drained;}
    /** Counts for the server's statistics; neither this data nor its identities are public events. */
    Map<UUID, Integer> drainClosedBallots() {
        if (closedBallots.isEmpty()) return Map.of();
        var drained = Map.copyOf(closedBallots);
        closedBallots.clear();
        return drained;
    }
    public Map<UUID,Integer> voteCounts(){return votes==null?Map.of():votes.totals();}
    public Map<UUID,UUID> voteBallots(){return votes==null?Map.of():votes.ballots();}
    public UUID selectedVote(UUID actor){return votes==null?null:votes.choice(actor);}
    public boolean abstained(UUID actor) { return votes != null && votes.abstained(actor); }
    public boolean captainElectionRunoff() { return phase() == GamePhase.TIE_BREAK && electionRunoff; }
    public Set<UUID> individualWinners(){return Collections.unmodifiableSet(individualWinners);}
    public boolean active(){return phase()!=GamePhase.IDLE&&phase()!=GamePhase.LOBBY&&phase()!=GamePhase.GAME_END;}
    public boolean nightHidden(){
        GamePhase visiblePhase = phase();
        if (visiblePhase == GamePhase.PAUSED && paused != null) visiblePhase = paused.phase();
        if (visiblePhase == GamePhase.DEATH_RESOLUTION && suspended != null) visiblePhase = suspended.phase();
        return visiblePhase == GamePhase.NIGHT_TRANSITION || visiblePhase == GamePhase.NIGHT_ACTIONS;
    }

    /** New joins during a game are spectators and are deliberately not added here. */
    public boolean join(UUID id,String name){
        Objects.requireNonNull(id);Objects.requireNonNull(name);
        Participant existing=participants.get(id);
        if(existing!=null){
            existing.name(name);
            if(!existing.connected()){
                existing.connected(true);
                disconnected.remove(id);
                emit("reconnect",null,"player",name);
            }
            return true;
        }
        if(phase()!=GamePhase.IDLE&&phase()!=GamePhase.LOBBY)return false;
        if(participants.size()>=24)return false;
        participants.put(id,new Participant(id,name));
        if(phase()==GamePhase.IDLE)enter(GamePhase.LOBBY,0);
        return true;
    }
    public boolean leaveLobby(UUID id){
        if(phase()!=GamePhase.IDLE&&phase()!=GamePhase.LOBBY)return false;
        boolean removed=participants.remove(id)!=null;
        if(participants.isEmpty()&&phase()==GamePhase.LOBBY)enter(GamePhase.IDLE,0);
        return removed;
    }
    public boolean ready(UUID id,boolean value){Participant p=participants.get(id);if(phase()!=GamePhase.LOBBY||p==null)return false;p.ready(value);return true;}
    public void disconnect(UUID id){
        Participant p=participants.get(id);if(p==null||!p.connected())return;
        p.connected(false);
        if(phase()==GamePhase.LOBBY||phase()==GamePhase.IDLE){leaveLobby(id);return;}
        if(active()&&p.alive()){disconnected.put(id,rules.reconnectGraceSeconds());emit("disconnect",null,"player",p.name());}
    }
    public void start(Map<RoleId,Integer> counts){
        start(counts, Map.of());
    }
    public void start(Map<RoleId,Integer> counts, Map<UUID,RoleId> fixedRoles){
        if(phase()!=GamePhase.LOBBY)throw new IllegalArgumentException("La partie doit être dans le lobby.");
        RoleAssignmentService roleService = new RoleAssignmentService(rules.ruleProfile());
        List<String> errors = new ArrayList<>(rules.devMode()
                ? roleService.validateDev(counts, participants.size())
                : roleService.validate(counts, participants.size(), rules.minimumPlayers()));
        if (rules.devMode() && participants.size() < rules.minimumPlayers()) {
            errors.add("Impossible de démarrer : il faut entre " + rules.minimumPlayers() + " et 24 participants, " + participants.size() + " sont présents.");
        }
        if(!errors.isEmpty())throw new IllegalArgumentException(String.join("\n",errors));
        if(participants.values().stream().anyMatch(p->!p.ready()||!p.connected()))throw new IllegalArgumentException("Tous les participants doivent être connectés et prêts.");
        var assignment = rules.devMode()
                ? roleService.assignDev(new ArrayList<>(participants.keySet()), counts, seed, fixedRoles)
                : roleService.assign(new ArrayList<>(participants.keySet()), counts, seed, fixedRoles);
        assignment.forEach((id,role)->participants.get(id).assign(role));
        seating=new LogicalSeating(List.copyOf(participants.keySet()));
        for(Participant p:participants.values())emit("role",p.id(),"role",p.role().name());
        if(officialProfile())participants.values().stream().filter(p->p.role()==RoleId.REVEALED_VILLAGER)
                .forEach(p->emit("revealed-villager",null,"player",p.name()));
        String members=participants.values().stream().filter(p->p.role().isWolf()).map(Participant::name).collect(Collectors.joining(", "));
        participants.values().stream().filter(p->p.role().isWolf()).forEach(p->emit("pack",p.id(),"members",members));
        enter(GamePhase.ROLE_REVEAL,rules.duration("role-reveal"));
    }
    public boolean pause(){
        if(!active()||phase()==GamePhase.PAUSED)return false;
        paused=snapshot();controller.transition(GamePhase.PAUSED);revision++;phaseEvent();return true;
    }
    public boolean resume(){
        if(phase()!=GamePhase.PAUSED||paused==null)return false;
        restore(paused);paused=null;return true;
    }
    public void stop(){
        if(phase()==GamePhase.IDLE||phase()==GamePhase.GAME_END)return;
        finish(new GameResult(GameResult.Outcome.FORCED,Set.of(),individualWinners));
    }
    public void tick(){
        if(phase()==GamePhase.PAUSED||phase()==GamePhase.IDLE||phase()==GamePhase.LOBBY)return;
        int prevReview=reviewSeconds;
        if(active()&&!disconnected.isEmpty()){
            List<NightActionResolver.Death> abandoned=new ArrayList<>();
            var entries=disconnected.entrySet().iterator();
            while(entries.hasNext()){
                var entry=entries.next();
                UUID id=entry.getKey();
                int left=entry.getValue()-1;
                if(left<=0){entries.remove();if(alive(id))abandoned.add(new NightActionResolver.Death(id,DeathCause.ABANDON));}
                else entry.setValue(left);
            }
            if(!abandoned.isEmpty()){
                GamePhase prevPhase=phase();
                NightTurn prevTurn=turn;
                UUID prevHunter=pendingHunter;
                UUID prevSuccessor=pendingSuccessor;
                beginResolution(abandoned,Continuation.RESUME);
                if(phase()==GamePhase.GAME_END
                        ||phase()!=prevPhase
                        ||turn!=prevTurn
                        ||!Objects.equals(pendingHunter,prevHunter)
                        ||!Objects.equals(pendingSuccessor,prevSuccessor)){
                    return;
                }
            }
        }
        if(remainingSeconds>0)remainingSeconds--;
        if(prevReview>0&&reviewSeconds>0)reviewSeconds--;
        if(remainingSeconds()==0)timeout();
    }
    public boolean submit(UUID actor,ActionType action,List<UUID> targets,ActionToken token){
        if(actor==null||action==null||targets==null||!valid(token)||!availableActions(actor).contains(action))return false;
        if(targets.stream().anyMatch(Objects::isNull))return false;
        int required=action.targetCount();
        if(action==ActionType.HEAL){if(targets.size()>1||targets.size()==1&&!Objects.equals(targets.getFirst(),packVictim))return false;}
        else if(action!=ActionType.ELECTORATE&&targets.size()!=required)return false;
        if(new HashSet<>(targets).size()!=targets.size())return false;
        if(action!=ActionType.HEAL&&!eligibleTargets(actor,action).containsAll(targets))return false;
        return handlers.get(action).test(actor,targets);
    }
    public boolean pass(UUID actor,ActionToken token){
        if(!valid(token)||availableActions(actor).isEmpty())return false;
        if(phase()==GamePhase.NIGHT_ACTIONS&&turn==NightTurn.PACK){
            if(!votes.abstain(actor))return false;
            emitPackVote("pack-abstained",actor,null); updateCollectiveDeadline(); return true;
        }
        if(phase()==GamePhase.DAY_NOMINATION)return votes.abstain(actor);
        if(phase()==GamePhase.MAYOR_ELECTION||phase()==GamePhase.DAY_VOTE||phase()==GamePhase.TIE_BREAK&&(electionRunoff||verdictRunoff)){boolean ok=votes.abstain(actor);updateCollectiveDeadline();return ok;}
        if(phase()==GamePhase.NIGHT_ACTIONS){acted.add(actor);if(allNightActorsDone())nextNightTurn();return true;}
        if(phase()==GamePhase.DEATH_RESOLUTION){if(actor.equals(pendingScapegoat))return chooseElectorate(actor,livingIds());if(actor.equals(pendingHunter))pendingHunter=null;else if(actor.equals(pendingSuccessor)){chooseAutomaticSuccessor();pendingSuccessor=null;}else return false;nextDeathPrompt();return true;}
        if(phase()==GamePhase.TIE_BREAK&&!electionRunoff&&!verdictRunoff&&actor.equals(mayor)){beginNight();return true;}
        return false;
    }
    public Set<ActionType> availableActions(UUID actor){
        Participant p=participants.get(actor);if(p==null||!p.connected())return Set.of();
        if(phase()==GamePhase.DEATH_RESOLUTION){if(actor.equals(pendingScapegoat))return Set.of(ActionType.ELECTORATE);if(actor.equals(pendingHunter))return Set.of(ActionType.SHOOT);if(actor.equals(pendingSuccessor))return Set.of(ActionType.SUCCESSOR);return Set.of();}
        if(!p.alive())return Set.of();
        if (officialProfile() && (phase()==GamePhase.MAYOR_ELECTION||phase()==GamePhase.DAY_NOMINATION
                ||phase()==GamePhase.DAY_VOTE||phase()==GamePhase.TIE_BREAK) && (votes==null||!votes.voters().contains(actor))) return Set.of();
        if(phase() == GamePhase.DAY_DISCUSSION && rules.councilEvents() && !reprieveGranted
                && actor.equals(mayor) && alive().size() >= 2) return Set.of(ActionType.REPRIEVE);
        if (phase() == GamePhase.DAY_VOTE && rules.nightTactics() && actor.equals(ravenTarget)) {
            return ravenDefied ? Set.of() : Set.of(ActionType.VOTE, ActionType.DEFY_RAVEN);
        }
        if(phase()==GamePhase.MAYOR_ELECTION||phase()==GamePhase.DAY_NOMINATION||phase()==GamePhase.DAY_VOTE)return Set.of(ActionType.VOTE);
        if(phase()==GamePhase.TIE_BREAK)return electionRunoff||verdictRunoff||actor.equals(mayor)?Set.of(ActionType.VOTE):Set.of();
        if(phase()!=GamePhase.NIGHT_ACTIONS||acted.contains(actor)||turn==null)return Set.of();
        if(officialProfile()&&!p.powersActive()&&!p.role().isWolf())return Set.of();
        return switch(turn){
            case CUPID -> p.role()==RoleId.CUPID?Set.of(ActionType.CUPID):Set.of();
            case GUARD -> p.role()==RoleId.GUARD?Set.of(ActionType.PROTECT):Set.of();
            case SEER -> p.role()==RoleId.SEER?Set.of(ActionType.INSPECT):Set.of();
            case FOX -> p.role()==RoleId.FOX?Set.of(ActionType.FOX_SNIFF):Set.of();
            case PACK -> p.role().isWolf()?Set.of(ActionType.PACK_VOTE):Set.of();
            case WHITE_WOLF -> p.role()==RoleId.WHITE_WOLF?Set.of(ActionType.WHITE_KILL):Set.of();
            case WITCH -> {
                if(p.role()!=RoleId.WITCH)yield Set.of();
                Set<ActionType> choices=EnumSet.noneOf(ActionType.class);
                if(canHeal(p))choices.add(ActionType.HEAL);
                if(p.deathPotion())choices.add(ActionType.POISON);
                yield Collections.unmodifiableSet(choices);
            }
            case RAVEN -> p.role()==RoleId.RAVEN?Set.of(ActionType.RAVEN):Set.of();
        };
    }
    public List<UUID> eligibleTargets(UUID actor,ActionType action){
        if(!availableActions(actor).contains(action))return List.of();
        List<UUID> candidates=alive().stream().map(Participant::id).toList();
        return candidates.stream().filter(target -> !officialProfile() || !lethalAction(action)
                || !target.equals(participants.get(actor).lover())).filter(target->switch(action){
            case VOTE -> votes!=null&&votes.candidates().contains(target);
            case CUPID,SUCCESSOR,SHOOT,ELECTORATE,FOX_SNIFF -> true;
            case PROTECT -> lastProtectionNight.getOrDefault(actor,0)!=night-1||!target.equals(lastProtection.get(actor));
            case INSPECT,POISON,RAVEN,REPRIEVE -> !target.equals(actor);
            case PACK_VOTE -> !participants.get(target).role().isWolf();
            case WHITE_KILL -> !target.equals(actor)&&participants.get(target).role().isWolf();
            case HEAL -> target.equals(packVictim);
            case DEFY_RAVEN -> false;
        }).toList();
    }
    private boolean valid(ActionToken token){return token!=null&&token.equals(token())&&phase()!=GamePhase.PAUSED&&remainingSeconds()>0;}
    private boolean alive(UUID id){return id!=null&&participants.containsKey(id)&&participants.get(id).alive();}
    private boolean vote(UUID actor,List<UUID> targets){
        UUID target=targets.getFirst();
        if(phase()==GamePhase.TIE_BREAK&&!electionRunoff&&!verdictRunoff){
            if(!actor.equals(mayor)||!votes.candidates().contains(target))return false;
            executeVerdict(target);return true;
        }
        if(!votes.cast(actor,target))return false;
        if(phase()==GamePhase.DAY_NOMINATION) {
            return true;
        }
        if (publicVote(true)) emit("vote",null,"voter",name(actor),"target",name(votes.choice(actor)));
        updateCollectiveDeadline();return true;
    }
    private boolean packVote(UUID actor,List<UUID> targets){
        UUID previous = votes.choice(actor);
        if(!votes.cast(actor,targets.getFirst()))return false;
        UUID choice = votes.choice(actor);
        emitPackVote(choice == null ? "pack-cancelled" : previous == null ? "selection" : "pack-changed", actor, choice);
        updateCollectiveDeadline(); return true;
    }
    private void emitPackVote(String key, UUID actor, UUID choice) {
        for(Participant wolf:alive().stream().filter(p->p.role().isWolf()).toList()){
            emit(key,wolf.id(),"voter",name(actor),"target",name(choice));
        }
    }
    private boolean cupid(UUID actor,List<UUID> targets){
        UUID a=targets.get(0),b=targets.get(1);
        if(participants.get(a).lover()!=null||participants.get(b).lover()!=null)return false;
        participants.get(a).link(b);participants.get(b).link(a);
        note("lovers",a,"partner",name(b));note("lovers",b,"partner",name(a));individualDone(actor);return true;
    }
    private boolean protect(UUID actor,List<UUID> targets){UUID target=targets.getFirst();protectedPlayers.add(target);lastProtection.put(actor,target);lastProtectionNight.put(actor,night);individualDone(actor);return true;}
    private boolean inspect(UUID actor,List<UUID> targets){UUID target=targets.getFirst();note("inspect",actor,"target",name(target),"role",participants.get(target).role().name());individualDone(actor);return true;}
    private boolean foxSniff(UUID actor,List<UUID> targets){
        List<UUID> trio=foxTrio(targets.getFirst());
        boolean wolf=trio.stream().anyMatch(id->participants.get(id).role().isWolf());
        note("fox-result",actor,"result",wolf?"oui":"non","players",trio.stream().map(this::name).collect(Collectors.joining(", ")));
        if(!wolf)participants.get(actor).suppressPowers();
        individualDone(actor);return true;
    }
    private boolean whiteKill(UUID actor,List<UUID> targets){whiteVictim=targets.getFirst();individualDone(actor);return true;}
    private boolean heal(UUID actor,List<UUID> targets){
        Participant witch=participants.get(actor);if(!canHeal(witch))return false;
        witch.consumeLife();savedPlayers.add(packVictim);note("potion-life",actor,"target",name(packVictim));if(!witch.deathPotion())individualDone(actor);return true;
    }
    private boolean poison(UUID actor,List<UUID> targets){
        Participant witch=participants.get(actor);if(!witch.deathPotion())return false;
        witch.consumeDeath();poisonedPlayers.add(targets.getFirst());note("potion-death",actor,"target",name(targets.getFirst()));if(!canHeal(witch))individualDone(actor);return true;
    }
    private boolean raven(UUID actor,List<UUID> targets){
        ravenTarget=targets.getFirst();
        if(rules.nightTactics())note("raven-marked",actor,"target",name(ravenTarget));
        individualDone(actor);return true;
    }
    private boolean shoot(UUID actor,List<UUID> targets){pendingHunter=null;enqueueDeath(targets.getFirst(),DeathCause.HUNTER);drainDeaths();nextDeathPrompt();return true;}
    private boolean successor(UUID actor,List<UUID> targets){mayor=targets.getFirst();pendingSuccessor=null;emit("mayor",null,"player",name(mayor));nextDeathPrompt();return true;}
    private boolean chooseElectorate(UUID actor, List<UUID> targets) {
        if (!actor.equals(pendingScapegoat)) return false;
        restrictedElectorate = Set.copyOf(targets);
        boolean nightDeath = suspended != null && (suspended.phase()==GamePhase.NIGHT_ACTIONS
                || suspended.phase()==GamePhase.NIGHT_TRANSITION);
        restrictedDay = night + (nightDeath ? 0 : 1);
        pendingScapegoat = null;
        emit("electorate-chosen", null, "players", targets.isEmpty() ? "personne"
                : targets.stream().map(this::name).collect(Collectors.joining(", ")));
        nextDeathPrompt();
        return true;
    }
    private static boolean lethalAction(ActionType action) {
        return action==ActionType.PACK_VOTE||action==ActionType.WHITE_KILL||action==ActionType.POISON||action==ActionType.SHOOT;
    }
    private boolean grantReprieve(UUID captain, List<UUID> targets) {
        UUID target = targets.getFirst();
        reprieved = target;
        reprieveGranted = true;
        emit("reprieve-granted", captain, "player", name(target));
        emit("reprieve-received", target);
        return true;
    }
    private boolean defyRaven(UUID actor) {
        if (!votes.abstain(actor)) return false;
        votes.removeBonus(actor);
        ravenDefied = true;
        emit("raven-defied", actor);
        updateCollectiveDeadline();
        return true;
    }
    private void individualDone(UUID actor){acted.add(actor);if(allNightActorsDone())nextNightTurn();}
    private boolean allNightActorsDone(){return nightActors().stream().allMatch(acted::contains);}
    private void updateCollectiveDeadline() {
        if (votes != null && votes.complete()) {
            if (rules.accelerated()) {
                remainingSeconds = 0;
                timeout();
            } else if (reviewSeconds < 0) reviewSeconds = 8;
        } else reviewSeconds = -1;
    }
    private List<UUID> livingIds(){return alive().stream().map(Participant::id).toList();}
    private List<UUID> nightActors(){return alive().stream().filter(p -> !officialProfile()||p.powersActive()||p.role().isWolf()).filter(p->switch(turn){
        case CUPID -> p.role()==RoleId.CUPID;case GUARD -> p.role()==RoleId.GUARD;case SEER -> p.role()==RoleId.SEER;
        case FOX -> p.role()==RoleId.FOX;
        case PACK -> p.role().isWolf();case WHITE_WOLF -> p.role()==RoleId.WHITE_WOLF;
        case WITCH -> p.role()==RoleId.WITCH;case RAVEN -> p.role()==RoleId.RAVEN;
    }).map(Participant::id).toList();}
    private boolean hasGuardTarget(UUID guardId){
        return alive().stream().anyMatch(target->
                lastProtectionNight.getOrDefault(guardId,0)!=night-1||!target.id().equals(lastProtection.get(guardId)));
    }
    private boolean hasWitchAction(UUID witchId){
        Participant witch=participants.get(witchId);
        return witch!=null&&((witch.deathPotion()&&alive().size()>=2)||canHeal(witch));
    }
    private boolean canHeal(Participant witch) {
        return witch.lifePotion() && packVictim != null && !packAttackWarded();
    }
    private void beginNight(){
        reprieved = null;
        ravenDefied = false;
        councilEvent = CouncilEvent.NONE;
        verdictRunoff = false;
        night++;turn=null;nightTurnIndex=-1;acted.clear();protectedPlayers.clear();savedPlayers.clear();poisonedPlayers.clear();
        packVictim=null;whiteVictim=null;ravenTarget=null;votes=null;electionRunoff=false;
        enter(GamePhase.NIGHT_TRANSITION,rules.duration("night-transition"));
        if(officialProfile()){
            if(night==1)recognizeSiblings();
            concealingDeaths=true;
            for(var entry:rustDeadlines.entrySet())if(entry.getValue()<=night)enqueueDeath(entry.getKey(),DeathCause.RUST);
            rustDeadlines.entrySet().removeIf(entry->entry.getValue()<=night);
            drainDeaths();
            concealingDeaths=false;
        }
    }
    private void recognizeSiblings(){
        for(RoleId role:List.of(RoleId.TWO_SISTERS,RoleId.THREE_BROTHERS)){
            List<Participant> siblings=alive().stream().filter(p->p.role()==role&&p.powersActive()).toList();
            for(Participant member:siblings)note("siblings",member.id(),"members",siblings.stream()
                    .filter(other->!other.id().equals(member.id())).map(Participant::name).collect(Collectors.joining(", ")));
        }
    }
    private void nextNightTurn(){
        if(turn==NightTurn.PACK&&votes!=null){List<UUID> leaders=votes.leaders();packVictim=leaders.size()==1?leaders.getFirst():null;
            packAttackers=alive().stream().filter(p->p.role().isWolf()).map(Participant::id).collect(Collectors.toCollection(LinkedHashSet::new));}
        acted.clear();votes=null;
        while(++nightTurnIndex<NightTurn.values().length){
            turn=NightTurn.values()[nightTurnIndex];
            if(turn==NightTurn.CUPID&&night!=1||turn==NightTurn.WHITE_WOLF&&night%2!=0)continue;
            List<UUID> actors=nightActors();
            if(actors.isEmpty())continue;
            if((turn==NightTurn.CUPID||turn==NightTurn.SEER||turn==NightTurn.RAVEN)&&alive().size()<2)continue;
            if(turn==NightTurn.GUARD&&actors.stream().noneMatch(this::hasGuardTarget))continue;
            if(turn==NightTurn.WHITE_WOLF&&alive().stream().filter(p->p.role().isWolf()).count()<2)continue;
            if(turn==NightTurn.WITCH){
                if(packAttackWarded())for(UUID witch:actors)note("witch-warded",witch,"target",name(packVictim));
                if(actors.stream().noneMatch(this::hasWitchAction))continue;
            }
            if(turn==NightTurn.PACK){
                List<UUID> packTargets=alive().stream().filter(p->!p.role().isWolf()).map(Participant::id).toList();
                if(packTargets.isEmpty())continue;
                votes=new VoteManager(actors,packTargets);
            }
            String key=turn.name().toLowerCase(Locale.ROOT).replace('_','-');
            enter(GamePhase.NIGHT_ACTIONS,rules.duration(key));
            if(turn==NightTurn.WITCH && !packAttackWarded()) {
                for(UUID witch:actors)emit("witch-victim",witch,"target",name(packVictim));
            }
            return;
        }
        turn=null;
        if(rules.nightTactics()) {
            for (var entry : lastProtection.entrySet()) {
                UUID guard = entry.getKey();
                UUID target = entry.getValue();
                if(alive(guard) && lastProtectionNight.get(guard) == night
                        && (target.equals(packVictim) || target.equals(whiteVictim))) {
                    note("guard-intercepted",guard,"target",name(target));
                }
            }
        }
        var intentions=new NightActionResolver.Intentions(packVictim,whiteVictim,protectedPlayers,savedPlayers,poisonedPlayers);
        var deaths=new NightActionResolver().resolve(intentions,new LinkedHashSet<>(livingIds()),rules.ruleProfile());
        if(officialProfile())deaths=resistAncien(deaths);
        beginResolution(deaths,Continuation.DAWN);
    }
    private List<NightActionResolver.Death> resistAncien(List<NightActionResolver.Death> deaths) {
        List<NightActionResolver.Death> result = new ArrayList<>();
        for (var death : deaths) {
            Participant target = participants.get(death.player());
            if(target.role()==RoleId.ELDER && target.powersActive() && target.resistedWolfAttacks()==0
                    && death.causes().stream().anyMatch(c -> c==DeathCause.PACK||c==DeathCause.WHITE_WOLF)) {
                target.resistWolfAttack();
                var causes = EnumSet.copyOf(death.causes());
                causes.remove(DeathCause.PACK);
                causes.remove(DeathCause.WHITE_WOLF);
                if(!causes.isEmpty())result.add(new NightActionResolver.Death(death.player(),causes.iterator().next(),causes));
            } else result.add(death);
        }
        return result;
    }
    private List<UUID> eligibleVoters() {
        if(!officialProfile())return livingIds();
        return alive().stream().filter(p -> !p.idiotRevealed())
                .filter(p -> restrictedDay!=night||restrictedElectorate.contains(p.id())).map(Participant::id).toList();
    }
    private VoteManager villageVote(Collection<UUID> candidates, boolean weighted) {
        VoteManager ballot = new VoteManager(eligibleVoters(), candidates);
        if(officialProfile()&&weighted&&ballot.voters().contains(mayor))ballot.weight(mayor,2);
        return ballot;
    }
    private void startElection(){
        electionRunoff=false;
        votes=villageVote(livingIds(),false);
        if(officialProfile()&&votes.voters().isEmpty()){
            mayor=null;
            emit("no-electorate",null);
            beginDiscussion();
            return;
        }
        enter(GamePhase.MAYOR_ELECTION,rules.duration("mayor-election"));
    }
    private void openTribunal() {
        List<UUID> living = livingIds();
        if (rules.tribunal() && living.size() >= 4) {
            votes = villageVote(living, false);
            enter(GamePhase.DAY_NOMINATION, rules.nominationSeconds());
        } else startDayVote(living);
    }
    private void finishNominations() {
        var totals = votes.totals();
        int threshold = totals.values().stream().filter(total -> total > 0)
                .sorted(Comparator.reverseOrder()).skip(1).findFirst().orElse(0);
        Set<UUID> finalists = new LinkedHashSet<>();
        for (UUID id : livingIds()) {
            if (threshold == 0 || totals.getOrDefault(id, 0) >= threshold || id.equals(ravenTarget)) {
                finalists.add(id);
            }
        }
        if (finalists.size() < alive().size()) {
            emit("tribunal-finalists", null, "players", finalists.stream().map(this::name).collect(Collectors.joining(", ")));
            if (rules.councilEvents() && finalists.stream().anyMatch(id -> participants.get(id).connected())) {
                votes = villageVote(finalists, true);
                enter(GamePhase.DAY_DEFENSE, rules.defenseSeconds());
                return;
            }
        } else {
            emit("tribunal-open", null);
        }
        startDayVote(finalists);
    }
    private void startDayVote(Collection<UUID> finalists){
        votes=villageVote(finalists,true);
        openDayVote();
    }
    private void openDayVote() {
        int seconds = rules.duration("day-vote");
        if (phase() == GamePhase.DAY_DEFENSE) {
            seconds = Math.max(rules.accelerated() ? 1 : 20, seconds - rules.defenseSeconds());
            if (votes.candidates().isEmpty()) {
                var living = livingIds();
                votes = villageVote(living, true);
                emit("tribunal-open", null);
            }
        }
        if(alive(ravenTarget)){votes.bonus(ravenTarget,2);emit("raven",null,"player",name(ravenTarget));}
        enter(GamePhase.DAY_VOTE, seconds);
        if(officialProfile()&&votes.voters().isEmpty()){emit("no-electorate",null);beginNight();}
    }
    private void finishElection(){
        publishVoteResults();
        List<UUID> leaders=votes.leaders();
        if (officialProfile() && leaders.isEmpty()) {
            mayor = null;
            beginDiscussion();
            return;
        }
        if(leaders.size()>1&&!electionRunoff){
            electionRunoff=true;votes=villageVote(leaders,false);enter(GamePhase.TIE_BREAK,rules.duration("tie-break"));return;
        }
        List<UUID> choices=leaders.isEmpty()?List.copyOf(votes.candidates()):leaders;
        if(choices.isEmpty())choices=livingIds();
        if(!choices.isEmpty()){
            mayor=deterministicChoice(choices);emit("mayor",null,"player",name(mayor));
        }
        beginDiscussion();
    }
    private void beginDiscussion() {
        votes = null;
        electionRunoff = false;
        if (rules.councilEvents() && night >= 2 && night % 2 == 0) {
            councilEvent = Math.floorMod(seed + night / 2, 2) == 0 ? CouncilEvent.CHANDELLES : CouncilEvent.GRACE;
            if (councilEvent == CouncilEvent.CHANDELLES) emit("council-candles", null);
            else emit("council-grace", null, "minimum", Integer.toString(graceMinimum()));
        }
        int seconds = rules.duration("day-discussion");
        if (rules.tribunal() && alive().size() >= 4 && !rules.accelerated()) {
            seconds = Math.max(15, seconds - rules.nominationSeconds());
        }
        enter(GamePhase.DAY_DISCUSSION, seconds);
    }
    private void finishDayVote(){
        List<UUID> leaders = councilEvent == CouncilEvent.GRACE ? leadersWithQuorum() : votes.leaders();
        publishVoteResults(leaders);
        if (leaders.isEmpty() && councilEvent == CouncilEvent.GRACE) {
            emit("council-reprieve", null);
        }
        if(leaders.size()==1){executeVerdict(leaders.getFirst());return;}
        if(officialProfile()&&leaders.size()>1) {
            var scapegoat = alive().stream().filter(p -> p.role()==RoleId.SCAPEGOAT&&p.powersActive()).findFirst();
            if(scapegoat.isPresent()) {executeVerdict(scapegoat.get().id());return;}
            if(verdictRunoff){beginNight();return;}
            if(!alive(mayor)) {
                verdictRunoff=true;votes=villageVote(leaders,true);
                enter(GamePhase.TIE_BREAK,rules.duration("tie-break"));return;
            }
        }
        if(leaders.size()>1&&alive(mayor)&&(!officialProfile()||votes.voters().contains(mayor))){
            electionRunoff=false;votes=new VoteManager(List.of(mayor),leaders);enter(GamePhase.TIE_BREAK,rules.duration("tie-break"));return;
        }
        beginNight();
    }
    private void executeVerdict(UUID target) {
        if (target.equals(reprieved)) {
            emit("reprieve-used", null, "player", name(target));
            beginNight();
        } else if(officialProfile()&&participants.get(target).role()==RoleId.IDIOT
                &&participants.get(target).powersActive()&&!participants.get(target).idiotRevealed()) {
            participants.get(target).revealIdiot();
            emit("idiot-revealed",null,"player",name(target));
            if(target.equals(mayor)){mayor=null;captainAbolished=true;emit("captain-abolished",null);}
            beginNight();
        } else {
            beginResolution(List.of(new NightActionResolver.Death(target, DeathCause.PUBLIC_VOTE)), Continuation.NEXT_NIGHT);
        }
    }
    public int graceMinimum() { return Math.ceilDiv(alive().size(), 3); }

    private List<UUID> leadersWithQuorum() {
        Map<UUID, Long> support = votes.ballots().values().stream().collect(Collectors.groupingBy(
                java.util.function.Function.identity(), Collectors.counting()));
        int required = graceMinimum();
        Map<UUID, Integer> totals = votes.totals();
        int top = totals.entrySet().stream().filter(entry -> support.getOrDefault(entry.getKey(), 0L) >= required)
                .mapToInt(Map.Entry::getValue).max().orElse(0);
        if (top == 0) return List.of();
        return totals.entrySet().stream().filter(entry -> entry.getValue() == top
                && support.getOrDefault(entry.getKey(), 0L) >= required).map(Map.Entry::getKey).toList();
    }
    private void publishVoteResults(){
        publishVoteResults(votes.leaders());
    }
    private void publishVoteResults(List<UUID> qualified){
        for (UUID voter : votes.ballots().keySet()) {
            participants.get(voter).recordVote();
            closedBallots.merge(voter, 1, Integer::sum);
        }
        String totals=votes.totals().entrySet().stream().map(e->name(e.getKey())+" : "+e.getValue()).collect(Collectors.joining(" · "));
        String leaders=qualified.stream().map(this::name).collect(Collectors.joining(", "));
        emit("vote-results",null,"totals",totals,"result",leaders.isEmpty()?"aucune cible":leaders);
    }
    private UUID deterministicChoice(List<UUID> choices){
        List<UUID> sorted = choices.stream().sorted().toList();
        // Keep the seeded sequence stable for later choices, even with one candidate.
        UUID selected = sorted.get(random.nextInt(sorted.size()));
        if (sorted.size() > 1) {
            auditTrail.add(new AuditRecord("deterministic-choice", selected, seed, revision));
            emit("deterministic-choice", null, "player", name(selected));
        }
        return selected;
    }
    private void timeout(){
        switch(phase()){
            case ROLE_REVEAL -> beginNight();
            case NIGHT_TRANSITION,NIGHT_ACTIONS -> nextNightTurn();
            case DAWN -> {
                if(rules.nightTactics() && alive(ravenTarget))note("raven-warning",ravenTarget);
                if(night==1&&alive().size()>=3&&!captainAbolished)startElection();else beginDiscussion();
            }
            case MAYOR_ELECTION -> finishElection();
            case DAY_DISCUSSION -> openTribunal();
            case DAY_NOMINATION -> finishNominations();
            case DAY_DEFENSE -> openDayVote();
            case DAY_VOTE -> finishDayVote();
            case TIE_BREAK -> {if(electionRunoff)finishElection();else if(verdictRunoff)finishDayVote();else beginNight();}
            case DEATH_RESOLUTION -> {
                if(pendingScapegoat!=null){chooseElectorate(pendingScapegoat,livingIds());return;}
                if(pendingHunter!=null)pendingHunter=null;
                else if(pendingSuccessor!=null){chooseAutomaticSuccessor();pendingSuccessor=null;}
                nextDeathPrompt();
            }
            case GAME_END -> resetLobby();
            default -> { }
        }
    }
    private void beginResolution(List<NightActionResolver.Death> deaths,Continuation requested){
        if(requested==Continuation.DAWN)revealConcealedDeaths();
        boolean alreadyResolving=phase()==GamePhase.DEATH_RESOLUTION;
        if(!alreadyResolving){suspended=snapshot();continuation=requested;controller.transition(GamePhase.DEATH_RESOLUTION);revision++;remainingSeconds=0;reviewSeconds=-1;phaseEvent();}
        for(var death:deaths)if(alive(death.player()))deathQueue.addLast(death);
        drainDeaths();
        if(alreadyResolving&&alive().isEmpty()){pendingHunter=null;pendingSuccessor=null;}
        if(pendingHunter==null&&pendingSuccessor==null&&pendingScapegoat==null)nextDeathPrompt();
    }
    private void enqueueDeath(UUID player,DeathCause cause){if(alive(player))deathQueue.addLast(new NightActionResolver.Death(player,cause));}
    private void drainDeaths(){
        // Each successful death removes a living participant. Duplicate queued deaths are harmless.
        while(!deathQueue.isEmpty()){
            var death=deathQueue.removeFirst();Participant p=participants.get(death.player());
            if(p==null||!p.alive())continue;
            if(officialProfile()&&p.role()==RoleId.RUSTY_SWORD_KNIGHT&&p.powersActive()&&death.causes().contains(DeathCause.PACK))
                seating.firstLeft(p.id(),packAttackers).ifPresent(target->rustDeadlines.putIfAbsent(target,night+1));
            if(officialProfile()&&p.role()==RoleId.ELDER&&p.powersActive()
                    &&death.causes().stream().anyMatch(c -> c==DeathCause.PUBLIC_VOTE||c==DeathCause.POISON||c==DeathCause.HUNTER)) {
                participants.values().stream().filter(v -> v.role()!=null&&v.role().camp()==Camp.VILLAGE).forEach(Participant::suppressPowers);
                emit("village-powers-lost",null);
            }
            p.die();disconnected.remove(p.id());if(votes!=null)votes.remove(p.id());
            if(p.id().equals(packVictim))packVictim=null;
            if(concealingDeaths)concealedDeaths.add(new ConcealedDeath(p.id(),p.role(),death.cause()));
            else {
                announceDeath(p.id(),p.role(),death.cause());
                queueDeathReactions(p,death.cause());
            }
            if(alive(p.lover()))enqueueDeath(p.lover(),DeathCause.HEARTBREAK);
        }
    }
    private void queueDeathReactions(Participant p,DeathCause cause){
        if(p.role()==RoleId.JESTER&&cause==DeathCause.PUBLIC_VOTE&&individualWinners.add(p.id()))emit("individual",null,"player",p.name(),"uuid",p.id().toString());
        if(p.role()==RoleId.HUNTER&&(!officialProfile()||p.powersActive())&&cause!=DeathCause.ABANDON&&hunterTriggered.add(p.id()))hunters.addLast(p.id());
        if(officialProfile()&&p.role()==RoleId.SCAPEGOAT&&p.powersActive()&&cause!=DeathCause.ABANDON)scapegoats.addLast(p.id());
        if(p.id().equals(mayor)){successions.addLast(p.id());mayor=null;}
    }
    private void nextDeathPrompt(){
        if(phase()!=GamePhase.DEATH_RESOLUTION)return;
        drainDeaths();
        while(!scapegoats.isEmpty()) {
            UUID scapegoat=scapegoats.removeFirst();
            if(alive().isEmpty()||!participants.get(scapegoat).powersActive())continue;
            pendingScapegoat=scapegoat;pendingHunter=null;pendingSuccessor=null;
            setPrompt(rules.duration("scapegoat"));
            emit("scapegoat-turn",scapegoat,"seconds",Integer.toString(remainingSeconds));return;
        }
        while(!hunters.isEmpty()){
            UUID hunter=hunters.removeFirst();
            if(alive().isEmpty()||officialProfile()&&!participants.get(hunter).powersActive())continue;
            pendingHunter=hunter;pendingSuccessor=null;setPrompt(rules.duration("shoot"));emit("hunter-turn",hunter,"seconds",Integer.toString(remainingSeconds));return;
        }
        while(!successions.isEmpty()){
            UUID previous=successions.removeFirst();
            if(alive().isEmpty())continue;
            pendingSuccessor=previous;pendingHunter=null;setPrompt(rules.duration("successor"));emit("successor-turn",previous,"seconds",Integer.toString(remainingSeconds));return;
        }
        pendingHunter=null;pendingSuccessor=null;
        if(continuation==Continuation.DAWN)announceBear();
        Optional<GameResult> outcome=concealedDeaths.isEmpty()
                ?new WinConditionEvaluator().evaluate(participants.values(),individualWinners,rules.ruleProfile())
                :Optional.empty();
        if(outcome.isPresent()){finish(outcome.get());return;}
        Continuation next=continuation;Snapshot original=suspended;suspended=null;continuation=null;
        if(next==Continuation.NEXT_NIGHT){controller.restore(GamePhase.DAY_VOTE);beginNight();}
        else if(next==Continuation.DAWN){controller.restore(GamePhase.DAWN);turn=null;remainingSeconds=rules.duration("dawn");phaseDuration=remainingSeconds;revision++;phaseEvent();}
        else{restore(original);resumeInterruptedPhase();}
    }
    private void announceDeath(UUID id,RoleId role,DeathCause cause){
        emit("death",null,"player",name(id),"uuid",id.toString(),"role",role.name(),"cause",cause.name());
    }
    private void revealConcealedDeaths(){
        for(var death:concealedDeaths){
            announceDeath(death.player(),death.role(),death.cause());
            queueDeathReactions(participants.get(death.player()),death.cause());
        }
        concealedDeaths.clear();
    }
    private void announceBear(){
        if(!officialProfile())return;
        Set<UUID> living=new LinkedHashSet<>(livingIds());
        boolean growl=alive().stream().filter(p->p.role()==RoleId.BEAR_TAMER&&p.powersActive())
                .anyMatch(bear->bear.role().isWolf()||seating.neighbors(bear.id(),living).stream()
                        .anyMatch(id->participants.get(id).role().isWolf()));
        if(growl)emit("bear-growl",null);
    }
    private void resumeInterruptedPhase(){
        switch(phase()){
            case NIGHT_ACTIONS -> {
                if(turn==NightTurn.PACK){
                    if(votes==null||votes.voters().isEmpty()||votes.candidates().isEmpty())nextNightTurn();
                    else updateCollectiveDeadline();
                }else if(turn==null
                        ||nightActors().isEmpty()
                        ||allNightActorsDone()
                        ||((turn==NightTurn.CUPID||turn==NightTurn.SEER||turn==NightTurn.RAVEN)&&alive().size()<2)
                        ||turn==NightTurn.GUARD&&nightActors().stream().noneMatch(this::hasGuardTarget)
                        ||turn==NightTurn.WHITE_WOLF&&alive().stream().filter(p->p.role().isWolf()).count()<2
                        ||turn==NightTurn.WITCH&&nightActors().stream().noneMatch(this::hasWitchAction)){
                    nextNightTurn();
                }
            }
            case DAY_NOMINATION -> {
                if(votes==null||votes.voters().isEmpty()||votes.candidates().isEmpty())timeout();
            }
            case DAY_DEFENSE -> {
                if (votes.candidates().stream().noneMatch(this::canPlead)) openDayVote();
            }
            case MAYOR_ELECTION,DAY_VOTE -> {
                if(votes==null||votes.voters().isEmpty()||votes.candidates().isEmpty())timeout();
                else updateCollectiveDeadline();
            }
            case TIE_BREAK -> {
                if(electionRunoff||verdictRunoff){
                    if(votes==null||votes.voters().isEmpty()||votes.candidates().isEmpty()) {
                        if(verdictRunoff)finishDayVote();else finishElection();
                    }
                    else updateCollectiveDeadline();
                }else if(!alive(mayor)||votes==null||votes.candidates().isEmpty()){
                    beginNight();
                }
            }
            default -> { }
        }
    }
    private void chooseAutomaticSuccessor(){
        List<UUID> choices=livingIds();if(choices.isEmpty())return;
        if(officialProfile()) {
            mayor=null;
            emit("successor-unset",null);
        } else mayor=deterministicChoice(choices);
        if(mayor!=null)emit("mayor",null,"player",name(mayor));
    }
    private void setPrompt(int duration){remainingSeconds=duration;phaseDuration=duration;revision++;phaseEvent();}
    private void finish(GameResult outcome){
        result=outcome;turn=null;votes=null;disconnected.clear();deathQueue.clear();hunters.clear();successions.clear();scapegoats.clear();pendingScapegoat=null;pendingHunter=null;pendingSuccessor=null;paused=null;suspended=null;
        enter(GamePhase.GAME_END,rules.duration("game-end"));emit("game-end",null,"result",outcome.outcome().name());
    }
    private void resetLobby(){
        participants.values().removeIf(p->!p.connected());participants.values().forEach(Participant::reset);
        turn=null;night=0;nightTurnIndex=-1;mayor=null;packVictim=null;whiteVictim=null;ravenTarget=null;result=null;
        protectedPlayers.clear();savedPlayers.clear();poisonedPlayers.clear();acted.clear();individualWinners.clear();hunterTriggered.clear();lastProtection.clear();lastProtectionNight.clear();
        auditTrail.clear();nightClues.clear();chronicle.clear();closedBallots.clear();councilEvent=CouncilEvent.NONE;random.setSeed(seed);
        reprieveGranted=false;reprieved=null;ravenDefied=false;
        scapegoats.clear();pendingScapegoat=null;restrictedElectorate=Set.of();restrictedDay=-1;captainAbolished=false;verdictRunoff=false;
        seating=null;packAttackers=Set.of();rustDeadlines.clear();concealedDeaths.clear();concealingDeaths=false;
        enter(participants.isEmpty()?GamePhase.IDLE:GamePhase.LOBBY,0);emit("return-lobby",null);
    }
    private Snapshot snapshot(){return new Snapshot(phase(),turn,remainingSeconds,phaseDuration,reviewSeconds);}
    private void restore(Snapshot snapshot){controller.restore(snapshot.phase());turn=snapshot.turn();remainingSeconds=snapshot.remaining();phaseDuration=snapshot.duration();reviewSeconds=votes!=null&&votes.complete()?snapshot.review():-1;revision++;phaseEvent();}
    private void enter(GamePhase phase,int seconds){controller.transition(phase);remainingSeconds=seconds;phaseDuration=seconds;reviewSeconds=-1;revision++;phaseEvent();}
    private void phaseEvent(){emit("phase",null,"phase",phase().name(),"turn",turn==null?"":turn.name(),"seconds",Integer.toString(remainingSeconds()));}
    private void note(String key,UUID recipient,String...pairs) {
        var clues = nightClues.computeIfAbsent(recipient, unused -> new ArrayDeque<>());
        clues.addFirst(new NightClue(night, emit(key, recipient, pairs)));
        if(clues.size()>MAX_NIGHT_CLUES)clues.removeLast();
    }
    private GameEvent emit(String key,UUID recipient,String...pairs) {
        Map<String,String> values=new LinkedHashMap<>();
        for(int i=0;i<pairs.length;i+=2)values.put(pairs[i],pairs[i+1]);
        var event=new GameEvent(key,recipient,values);
        events.add(event);
        if (recipient == null) recordPublicEvent(event);
        return event;
    }
    private void recordPublicEvent(GameEvent event) {
        if (event.key().equals("game-end")) {
            appendChronicle(ChronicleEntry.ending(night, result.outcome()));
            return;
        }
        String key = switch (event.key()) {
            case "death" -> "death.announced";
            case "vote-results" -> "chronicle.vote-result";
            default -> "events." + event.key();
        };
        appendChronicle(ChronicleEntry.visible(night, key, event.values()));
    }
    private void appendChronicle(ChronicleEntry entry) {
        if (entry == null) return;
        chronicle.addFirst(entry);
        if (chronicle.size() > MAX_CHRONICLE_ENTRIES) chronicle.removeLast();
    }
}
