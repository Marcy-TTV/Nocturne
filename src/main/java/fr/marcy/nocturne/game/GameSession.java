package fr.marcy.nocturne.game;

import fr.marcy.nocturne.game.action.*;
import fr.marcy.nocturne.game.seating.LogicalSeating;
import fr.marcy.nocturne.game.vote.VoteManager;
import fr.marcy.nocturne.game.village.*;
import fr.marcy.nocturne.game.win.*;
import fr.marcy.nocturne.game.office.*;
import fr.marcy.nocturne.game.spiritism.*;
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
    private final List<RoleId> thiefReserve = new ArrayList<>(), actorReserve = new ArrayList<>();
    private final Set<UUID> initialChoicePending = new HashSet<>(), infectionAttempts = new HashSet<>();
    private final Map<UUID, UUID> wildModels = new LinkedHashMap<>();
    private final Map<UUID, RoleId> borrowedCards = new HashMap<>();
    private boolean infectionSucceeded;
    private UUID pendingServant, servantVictim;
    private boolean mandatoryChoicePaused;
    private UUID bigBadVictim, colossusVictim;
    private boolean bigBadPowerLost, secondVotePending;
    private final Set<UUID> monkeySpent = new HashSet<>(), puppetRevealed = new HashSet<>(), angelWinners = new LinkedHashSet<>();
    private final Map<UUID, Set<UUID>> monkeyInspected = new HashMap<>();
    private final Map<UUID, RoleId> maskedVillageCards = new HashMap<>();
    private VillageHousing housing;
    private VillageActions villageActions;
    private final Map<UUID, VillageHousing.HousingOffer> housingOffers = new HashMap<>();
    private final Set<UUID> teacherExcluded = new HashSet<>(), teachersActed = new HashSet<>();
    private final Map<UUID, VillageActions.PyromaniacPower> firePowers = new HashMap<>();
    private final Set<UUID> fireRetaliations = new LinkedHashSet<>();
    private Map<UUID, UUID> finalVerdictBallots = Map.of();
    private UUID villageCondemned;
    private boolean pardonRequested;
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

    private SpiritismDeck spiritism;
    private PublicOffices offices;
    private final List<NocturneEvent> eventDeck = new ArrayList<>();
    private List<NocturneEvent> eventOffer = List.of();
    private NocturneEvent activeEvent;
    private int variantDay = -1, selectedQuestion = -1;
    private UUID firstEliminated, talisman;
    private SpiritismDeck.Question consultation;
    private String spiritAnswer;
    private boolean spiritApproved, spiritPublished;

    public Optional<NocturneEvent> activeNocturneEvent() { return Optional.ofNullable(activeEvent); }
    public Optional<UUID> townCrier() { return offices == null ? Optional.empty() : offices.townCrier(); }
    public int spiritismCardsRemaining() { return spiritism == null ? 0 : spiritism.remainingCards(); }
    private boolean event(NocturneEvent value) { return activeEvent == value; }

    /** These offers are private to the authenticated recipient; no secret identities are encoded in them. */
    public List<VariantChoice> variantChoices(UUID actor) {
        Participant p = participants.get(actor);
        if (!rules.nocturneVariants() || p == null || !p.connected() || phase() == GamePhase.PAUSED
                || remainingSeconds() <= 0) return List.of();
        if (phase() == GamePhase.DAWN && consultation != null && !spiritPublished) {
            if (!spiritApproved && actor.equals(consultation.firstEliminated()))
                return List.of(new VariantChoice("spirit:answer", "Consentir à transmettre : " + spiritAnswer,
                        List.of("Étape 3/5 · Consentement du premier mort", consultation.text(),
                                "Réponse exacte figée à l’aube.", "Destinataire privé : " + name(consultation.spiritMedium()),
                                "Vous pouvez garder le silence.")));
            if (spiritApproved && p.alive() && actor.equals(consultation.spiritMedium()))
                return List.of(new VariantChoice("spirit:relay", "Publier facultativement : " + spiritAnswer,
                        List.of("Étape 5/5 · Publication par le Spirite", consultation.text(),
                                "La réponse sera annoncée au Village uniquement si vous publiez.")));
        }
        if (!p.alive()) return List.of();
        if (phase() == GamePhase.NIGHT_ACTIONS && turn == NightTurn.GYPSY && p.powerRole() == RoleId.GYPSY
                && !acted.contains(actor) && spiritism != null) {
            var offer = spiritism.offerFor(actor);
            if (offer.isEmpty() || spiritism.hasPendingQuestion()) return List.of();
            if (selectedQuestion < 0) {
                List<VariantChoice> choices = new ArrayList<>();
                for (int i = 0; i < offer.get().questions().size(); i++)
                    choices.add(new VariantChoice("question:" + i, "Question : " + offer.get().questions().get(i),
                            List.of("Étape 1/5 · Choix de la question", "Spiritisme · variante Nocturne · "
                                    + spiritism.remainingCards() + " groupes restants", "Votre choix reste privé.")));
                return List.copyOf(choices);
            }
            return alive().stream().map(person -> new VariantChoice("medium:" + person.id(), "Spirite : " + person.name(),
                    List.of("Étape 2/5 · Désignation du Spirite", offer.get().questions().get(selectedQuestion),
                            "Seule la Gitane voit cette désignation."))).toList();
        }
        if (phase() != GamePhase.DAY_DISCUSSION || offices == null) return List.of();
        syncVariantCaptain();
        List<VariantChoice> choices = new ArrayList<>();
        for (UUID target : offices.eligibleTownCriers(actor))
            choices.add(new VariantChoice("appoint:" + target, "Nommer " + name(target),
                    "Garde Champêtre · pourra annoncer un événement dès demain."));
        if (offices.mayAnnounceEvent(actor)) for (NocturneEvent value : eventOffer)
            choices.add(new VariantChoice("event:" + value.name(), value.title(),
                    List.of(value.description(), "Variante Nocturne · jusqu’à la prochaine aube.", "Un seul événement par jour.")));
        return List.copyOf(choices);
    }

    /** Atomic validation of phase, recipient, choice and session revision. */
    public boolean chooseVariant(UUID actor, String choice, ActionToken token) {
        if (!valid(token) || choice == null || variantChoices(actor).stream().noneMatch(c -> c.id().equals(choice))) return false;
        if (choice.startsWith("question:")) { selectedQuestion = Integer.parseInt(choice.substring(9)); return true; }
        if (choice.startsWith("medium:")) {
            UUID medium = UUID.fromString(choice.substring(7));
            if (!spiritism.choose(actor, selectedQuestion, medium)) return false;
            note("spirit-chosen", actor, "player", name(medium));
            individualDone(actor); return true;
        }
        if (choice.equals("spirit:answer")) {
            spiritApproved = true;
            note("spirit-answer", consultation.spiritMedium(), "question", consultation.text(), "answer", spiritAnswer);
            emit("spirit-relay-turn", consultation.spiritMedium()); return true;
        }
        if (choice.equals("spirit:relay")) {
            spiritPublished = true;
            emit("spirit-public", null, "player", name(actor), "question", consultation.text(), "answer", spiritAnswer); return true;
        }
        if (choice.startsWith("appoint:")) {
            UUID target = UUID.fromString(choice.substring(8));
            if (!offices.appointTownCrier(actor, target)) return false;
            emit("town-crier", null, "player", name(target)); return true;
        }
        NocturneEvent selected = NocturneEvent.valueOf(choice.substring(6));
        if (!offices.recordEventAnnouncement(actor)) return false;
        eventDeck.remove(selected); activeEvent = selected; eventOffer = List.of();
        int adjusted = selected.duration("day-discussion", remainingSeconds, rules.accelerated());
        remainingSeconds = adjusted; phaseDuration = Math.max(phaseDuration, adjusted);
        emit("nocturne-event", null, "title", selected.title(), "effect", selected.description());
        if (event(NocturneEvent.TALISMAN)) {
            List<UUID> people = livingIds();
            talisman = people.get(new Random(seed ^ night ^ 0x54414c49L).nextInt(people.size()));
            emit("nocturne-talisman", null, "player", name(talisman));
        }
        Boolean omen = switch (selected) {
            case MEMOIRE -> participants.values().stream().anyMatch(person -> !person.alive() && person.wolfAligned());
            case RESONANCE -> alive().stream().anyMatch(Participant::charmed);
            case MUE -> alive().stream().anyMatch(person -> person.role() != person.initialRole());
            case CLOCHE -> alive().stream().filter(Participant::wolfAligned).count() >= 2;
            default -> null;
        };
        if (omen != null) emit("nocturne-omen", null, "answer", omen ? "Oui" : "Non");
        return true;
    }

    private void initializeVariants() {
        spiritism = rules.nocturneVariants() ? new SpiritismDeck(NocturneQuestions.CARDS) : null;
        offices = rules.nocturneVariants() ? new PublicOffices(rules.ruleProfile(), true, livingIds()) : null;
        eventDeck.clear(); if (rules.nocturneVariants()) eventDeck.addAll(List.of(NocturneEvent.values()));
        eventOffer = List.of(); activeEvent = null; variantDay = -1; firstEliminated = null; talisman = null;
        consultation = null; spiritAnswer = null; selectedQuestion = -1; spiritApproved = false; spiritPublished = false;
    }
    private void syncVariantCaptain() {
        if (offices == null) return;
        UUID previous = offices.captain().orElse(null);
        if (!Objects.equals(previous, mayor)) {
            if (previous != null) offices.retireCaptain(previous);
            if (mayor != null) offices.recordCaptain(mayor);
        }
    }
    private void openVariantDay() {
        if (offices == null) return;
        syncVariantCaptain();
        if (variantDay == night) return;
        variantDay = night; offices.startDay(night);
        List<NocturneEvent> shuffled = new ArrayList<>(eventDeck);
        Collections.shuffle(shuffled, new Random(seed ^ night ^ 0x4556454eL));
        eventOffer = shuffled.stream().limit(3).toList();
    }
    private void openSpiritDawn() {
        activeEvent = null; talisman = null;
        consultation = null; spiritApproved = false; spiritPublished = false;
        if (spiritism == null) return;
        consultation = spiritism.askAtDawn(firstEliminated).orElse(null);
        if (consultation == null) return;
        int index = NocturneQuestions.CARDS.stream().filter(card -> card.id().equals(consultation.cardId()))
                .findFirst().orElseThrow().questions().indexOf(consultation.text());
        spiritAnswer = NocturneQuestions.answer(consultation.cardId(), index, participants.values()) ? "Oui" : "Non";
        if (!alive(consultation.spiritMedium())) { spiritPublished = true; emit("spirit-silence", null); return; }
        remainingSeconds = Math.max(remainingSeconds, rules.accelerated() ? 4 : 30); phaseDuration = remainingSeconds;
        emit("spirit-question", null, "player", name(consultation.spiritMedium()), "question", consultation.text());
        note("spirit-answer", consultation.firstEliminated(), "question", consultation.text(), "answer", spiritAnswer);
        emit("spirit-dead-turn", consultation.firstEliminated());
    }

    private boolean packEventTarget(UUID target) {
        return !(event(NocturneEvent.PORTE_CAPITAINE) && target.equals(mayor))
                && !(event(NocturneEvent.PORTE_GARDE) && townCrier().filter(target::equals).isPresent())
                && !(event(NocturneEvent.TALISMAN) && target.equals(talisman));
    }
    private boolean guardEventTarget(UUID actor, UUID target) {
        return !(event(NocturneEvent.RONDE_SOLIDAIRE) && actor.equals(target))
                && (event(NocturneEvent.RONDE_FIDELE) || lastProtectionNight.getOrDefault(actor, 0) != night - 1
                        || !target.equals(lastProtection.get(actor)));
    }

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
        handlers.put(ActionType.WOLF_JOIN,(actor, unused) -> chooseWolfCamp(actor,true));
        handlers.put(ActionType.WOLF_STAY,(actor, unused) -> chooseWolfCamp(actor,false));
        handlers.put(ActionType.MODEL,this::chooseModel);
        handlers.put(ActionType.INFECT,(actor, unused) -> infectVictim(actor));
        handlers.put(ActionType.SERVE,(actor, unused) -> serve(actor));
        handlers.put(ActionType.BIG_BAD_WOLF,(actor, targets) -> {bigBadVictim=targets.getFirst();individualDone(actor);return true;});
        handlers.put(ActionType.CHARM,this::charm);
        handlers.put(ActionType.SECOND_VOTE,(actor, unused) -> {participants.get(actor).consumeJudgePower();secondVotePending=true;note("judge-ready",actor);return true;});
        handlers.put(ActionType.COLOSSUS_REVENGE,(actor, targets) -> {colossusVictim=targets.getFirst();note("colossus-choice",actor,"player",name(colossusVictim));individualDone(actor);return true;});
        handlers.put(ActionType.MONKEY_INSPECT,this::monkeyInspect);
        handlers.put(ActionType.MOTHER_SUPPRESS,this::motherSuppress);
        handlers.put(ActionType.CONFESS,this::confess);
        handlers.put(ActionType.SHAVE,this::shave);
        handlers.put(ActionType.TEACH,this::teach);
        handlers.put(ActionType.REQUEST_PARDON,(actor, unused) -> requestPardon(actor));
        handlers.put(ActionType.PARDON,(actor, unused) -> pardon(actor));
        handlers.put(ActionType.ACCEPT_HOUSING,(actor, unused) -> answerHousing(actor,true));
        handlers.put(ActionType.DECLINE_HOUSING,(actor, unused) -> answerHousing(actor,false));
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
    public boolean villageEnabled(){return rules.villageModule();}
    public List<VillageHousing.BuildingSnapshot> villageBuildings(){return housing==null?List.of():housing.publicBuildings();}
    public Optional<VillageProfession> villageProfession(UUID actor){return housing==null||actor==null?Optional.empty():housing.professionOf(actor);}
    public Optional<VillageHousing.HousingOffer> pendingHousingOffer(UUID actor){return Optional.ofNullable(housingOffers.get(actor));}
    public Optional<UUID> bakerObserver(){return villageActions==null?Optional.empty():villageActions.activeBakerObserver();}
    public boolean villageRunoff(){return verdictRunoff;}
    public UUID wolfVictim(){return packVictim;}
    public boolean canSpeak(UUID player){return !puppetRevealed.contains(player);}
    public Optional<RoleId> revealedRole(UUID player){
        Participant p=participants.get(player);
        if(p==null||p.role()==null)return Optional.empty();
        if(!publiclyAlive(player)||p.role()==RoleId.REVEALED_VILLAGER||p.idiotRevealed()||puppetRevealed.contains(player))return Optional.of(p.role());
        return Optional.empty();
    }
    public boolean packAttackWarded() {
        return rules.nightTactics() && packVictim != null && protectedByGuard(packVictim);
    }
    public List<NightClue> nightClues(UUID viewer) {
        var clues = nightClues.get(viewer);
        return clues == null ? List.of() : List.copyOf(clues);
    }
    public List<ChronicleEntry> chronicle() { return List.copyOf(chronicle); }
    public UUID ravenTarget(){return ravenTarget;}
    public CouncilEvent councilEvent() { return councilEvent; }
    public boolean publicVote(boolean configured) {
        if (phase() == GamePhase.DAY_NOMINATION || phase() == GamePhase.DAY_DEFENSE) return false;
        if (phase() == GamePhase.DAY_VOTE || phase() == GamePhase.TIE_BREAK && !electionRunoff) {
            if (event(NocturneEvent.BULLETIN_SECRET)) return false;
            if (event(NocturneEvent.BULLETIN_OUVERT)) return true;
            if (councilEvent == CouncilEvent.CHANDELLES) return false;
        }
        return configured;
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
        start(counts,fixedRoles,null);
    }
    public void start(Map<RoleId,Integer> counts, Map<UUID,RoleId> fixedRoles, Map<UUID,VillageBuilding> homes){
        start(counts, fixedRoles, homes, false);
    }
    /** Starts the tightly-scoped six-human D06 recipe while keeping ordinary role validation locked. */
    public void startLittleGirlHumanRecipe(Map<RoleId, Integer> counts, Map<UUID, RoleId> fixedRoles) {
        if (rules.ruleProfile() != RuleProfile.THIERCELIEUX || participants.size() != 6
                || counts == null || counts.getOrDefault(RoleId.LITTLE_GIRL, 0) != 1
                || fixedRoles == null || fixedRoles.values().stream().filter(RoleId.LITTLE_GIRL::equals).count() != 1) {
            throw new IllegalArgumentException("La recette Petite Fille exige six joueurs Thiercelieux et une attribution humaine fixe.");
        }
        start(counts, fixedRoles, null, true);
    }
    private void start(Map<RoleId,Integer> counts, Map<UUID,RoleId> fixedRoles,
                       Map<UUID,VillageBuilding> homes, boolean littleGirlHumanRecipe) {
        if(phase()!=GamePhase.LOBBY)throw new IllegalArgumentException("La partie doit être dans le lobby.");
        if(homes!=null&&(homes.values().stream().anyMatch(Objects::isNull)||!participants.keySet().containsAll(homes.keySet())
                ||new HashSet<>(homes.values()).size()!=homes.size()))throw new IllegalArgumentException("Logements initiaux invalides.");
        RoleRegistry registry = littleGirlHumanRecipe ? RoleRegistry.forLittleGirlHumanRecipe()
                : new RoleRegistry(rules.ruleProfile(), rules.villageModule(), rules.nocturneVariants());
        List<String> errors = startProblems(counts, registry);
        if(!errors.isEmpty())throw new IllegalArgumentException(String.join("\n",errors));
        RoleAssignmentService roleService = new RoleAssignmentService(registry);
        RoleDeal deal=roleService.deal(new ArrayList<>(participants.keySet()),counts,seed,fixedRoles,rules.devMode());
        deal.assignment().forEach((id,role)->{participants.get(id).assign(role);initialChoicePending.add(id);});
        thiefReserve.addAll(deal.thiefReserve());actorReserve.addAll(deal.actorReserve());
        seating=new LogicalSeating(List.copyOf(participants.keySet()));
        initializeVariants();
        if(villageEnabled())initializeVillage(homes);
        if(officialProfile()){
            if(participants.values().stream().anyMatch(p->p.role()==RoleId.ABOMINABLE_SECTARIAN)){
                List<UUID> groups=new ArrayList<>(participants.keySet());Collections.shuffle(groups,new Random(seed ^ 0x53454354L));
                for(int i=0;i<groups.size();i++)participants.get(groups.get(i)).assignSectarianGroup(i%2+1);
                for(int group=1;group<=2;group++){
                    final int current=group;
                    emit("sectarian-group",null,"group",Integer.toString(group),"members",participants.values().stream().filter(p->p.sectarianGroup()==current).map(Participant::name).collect(Collectors.joining(", ")),"opponents",participants.values().stream().filter(p->p.sectarianGroup()!=current).map(Participant::name).collect(Collectors.joining(", ")));
                }
            }
            if(!actorReserve.isEmpty())emit("comedian-reserve-public",null,"cards",actorReserve.stream().map(Enum::name).collect(Collectors.joining(", ")));
        }
        for(Participant p:participants.values())emit("role",p.id(),"role",p.role().name());
        if(officialProfile())participants.values().stream().filter(p->p.role()==RoleId.REVEALED_VILLAGER)
                .forEach(p->emit("revealed-villager",null,"player",p.name()));
        announcePack();
        enter(GamePhase.ROLE_REVEAL,rules.duration("role-reveal"));
    }
    /** Uses the launch rules without assigning roles, emitting events or changing the phase. */
    public List<String> startProblems(Map<RoleId, Integer> counts) {
        return startProblems(counts, new RoleRegistry(rules.ruleProfile(), rules.villageModule(), rules.nocturneVariants()));
    }
    private List<String> startProblems(Map<RoleId, Integer> counts, RoleRegistry registry) {
        if (phase() != GamePhase.IDLE && phase() != GamePhase.LOBBY) return List.of("La partie doit être dans le lobby.");
        RoleAssignmentService roleService = new RoleAssignmentService(registry);
        List<String> errors = new ArrayList<>(rules.devMode()
                ? roleService.validateDev(counts, participants.size())
                : roleService.validate(counts, participants.size(), rules.minimumPlayers()));
        if (rules.devMode() && participants.size() < rules.minimumPlayers()) {
            errors.add("Impossible de démarrer : il faut entre " + rules.minimumPlayers() + " et 24 participants, " + (participants.size() == 1 ? "1 seul est présent." : participants.size() + " sont présents."));
        }
        if (participants.values().stream().anyMatch(p -> !p.ready() || !p.connected())) {
            errors.add("Tous les participants doivent être connectés et prêts.");
        }
        return List.copyOf(errors);
    }

    private void initializeVillage(Map<UUID,VillageBuilding> requested){
        Map<UUID,VillageBuilding> homes=new LinkedHashMap<>();
        if(requested!=null)homes.putAll(requested);
        else{
            List<VillageBuilding> buildings=new ArrayList<>(List.of(VillageBuilding.values()));
            Collections.shuffle(buildings,new Random(seed ^ 0x484F555345L));
            int index=0;
            for(UUID id:participants.keySet())if(index<buildings.size())homes.put(id,buildings.get(index++));
        }
        List<VillageHousing.InitialPlace> places=new ArrayList<>();
        participants.keySet().forEach(id->places.add(homes.containsKey(id)
                ?VillageHousing.InitialPlace.house(homes.get(id),id):VillageHousing.InitialPlace.vagabond(id)));
        for(VillageBuilding building:VillageBuilding.values())if(!homes.containsValue(building))places.add(VillageHousing.InitialPlace.vacant(building));
        housing=new VillageHousing(places);villageActions=new VillageActions(housing);seating=housing.logicalSeating();
        participants.values().stream().filter(p->p.role()==RoleId.PYROMANIAC).forEach(p->firePowers.put(p.id(),new VillageActions.PyromaniacPower()));
        emit("village-housing",null);
    }
    public boolean pause(){
        if(!active()||phase()==GamePhase.PAUSED)return false;
        paused=snapshot();controller.transition(GamePhase.PAUSED);revision++;phaseEvent();return true;
    }
    public boolean resume(){
        if(phase()!=GamePhase.PAUSED||paused==null)return false;
        Snapshot previous=paused;
        if(mandatoryChoicePaused)previous=new Snapshot(previous.phase(),previous.turn(),Math.max(1,previous.duration()),previous.duration(),-1);
        mandatoryChoicePaused=false;restore(previous);paused=null;return true;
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
        else if(action==ActionType.CHARM){if(targets.isEmpty()||targets.size()>(event(NocturneEvent.MELODIE_COURTE)?1:2))return false;}
        else if(action==ActionType.TEACH){if(targets.size()>2)return false;}
        else if(action!=ActionType.ELECTORATE&&targets.size()!=required)return false;
        if(new HashSet<>(targets).size()!=targets.size())return false;
        if(action!=ActionType.HEAL&&!eligibleTargets(actor,action).containsAll(targets))return false;
        var handler=handlers.get(action);
        return handler!=null&&handler.test(actor,targets);
    }
    public boolean pass(UUID actor,ActionToken token){
        if(!valid(token)||availableActions(actor).isEmpty()&&!pendingRoleChoice(actor)&&variantChoices(actor).isEmpty())return false;
        if(villageEnabled()&&villageDay()&&votes!=null&&!innkeeperMayVote(actor))return false;
        if(roleChoiceRequired(actor)||phase()==GamePhase.NIGHT_ACTIONS&&turn==NightTurn.WILD_CHILD
                &&initialChoicePending.contains(actor))return false;
        if(phase()==GamePhase.SERVANT_CHOICE&&actor.equals(pendingServant)){finishServantVerdict();return true;}
        if(phase()==GamePhase.NIGHT_ACTIONS&&turn==NightTurn.PACK){
            if(!votes.abstain(actor))return false;
            emitPackVote("pack-abstained",actor,null); updateCollectiveDeadline(); return true;
        }
        if(phase()==GamePhase.DAY_NOMINATION)return votes.abstain(actor);
        if(phase()==GamePhase.MAYOR_ELECTION||phase()==GamePhase.DAY_VOTE||phase()==GamePhase.TIE_BREAK&&(electionRunoff||verdictRunoff)){boolean ok=votes.abstain(actor);updateCollectiveDeadline();return ok;}
        if(phase()==GamePhase.NIGHT_ACTIONS){
            if(turn==NightTurn.SAVANT_MONKEY)monkeySpent.add(actor);
            if(turn==NightTurn.THIEF||turn==NightTurn.WOLF_DOG||turn==NightTurn.CUPID)initialChoicePending.remove(actor);
            acted.add(actor);if(allNightActorsDone())nextNightTurn();return true;
        }
        if(phase()==GamePhase.DEATH_RESOLUTION){if(officialProfile()&&(actor.equals(pendingScapegoat)||actor.equals(pendingSuccessor)))return false;if(actor.equals(pendingScapegoat))return chooseElectorate(actor,livingIds());if(actor.equals(pendingHunter))pendingHunter=null;else if(actor.equals(pendingSuccessor)){chooseAutomaticSuccessor();pendingSuccessor=null;}else return false;nextDeathPrompt();return true;}
        if(phase()==GamePhase.TIE_BREAK&&!electionRunoff&&!verdictRunoff&&actor.equals(mayor)){finishDay();return true;}
        return false;
    }
    public Set<ActionType> availableActions(UUID actor){
        Set<ActionType> actions=EnumSet.noneOf(ActionType.class);
        actions.addAll(characterActions(actor));
        actions.addAll(professionActions(actor));
        if(villageEnabled()&&votes!=null&&phase()!=GamePhase.NIGHT_ACTIONS&&!innkeeperMayVote(actor)){
            actions.remove(ActionType.VOTE);actions.remove(ActionType.SECOND_VOTE);
        }
        return Collections.unmodifiableSet(actions);
    }
    private boolean villageDay(){return switch(phase()){
        case DAY_DISCUSSION,DAY_NOMINATION,DAY_DEFENSE,DAY_VOTE,TIE_BREAK,VILLAGE_VERDICT -> true;
        default -> false;
    };}
    private boolean innkeeperMayVote(UUID actor){
        if(housing==null||phase()==GamePhase.MAYOR_ELECTION||electionRunoff)return true;
        Optional<UUID> innkeeper=housing.occupantOf(VillageBuilding.INNKEEPER);
        if(innkeeper.isEmpty()||!housing.mustVoteBeforeOthers(innkeeper.get())||!votes.voters().contains(innkeeper.get()))return true;
        return actor.equals(innkeeper.get())||votes.choice(innkeeper.get())!=null||votes.abstained(innkeeper.get());
    }
    private Set<ActionType> professionActions(UUID actor){
        Participant player=participants.get(actor);
        if(housing==null||!villageDay()||player==null||!player.alive()||!player.connected())return Set.of();
        Set<ActionType> actions=EnumSet.noneOf(ActionType.class);
        VillageProfession job=housing.professionOf(actor).orElse(null);
        boolean charged=housing.playerHome(actor).map(housing::singleUsePowerAvailable).orElse(false);
        if(job==VillageProfession.CONFESSOR&&charged)actions.add(ActionType.CONFESS);
        if(phase()==GamePhase.VILLAGE_VERDICT){
            if(actor.equals(villageCondemned)&&!pardonRequested)actions.add(ActionType.REQUEST_PARDON);
            if(job==VillageProfession.CASTELLAN&&charged&&pardonRequested)actions.add(ActionType.PARDON);
            return actions;
        }
        if(job==VillageProfession.BARBER&&charged)actions.add(ActionType.SHAVE);
        if(job==VillageProfession.BONESETTER&&charged)actions.add(ActionType.RESTORE_BUILDING);
        if(job==VillageProfession.TEACHER&&!teachersActed.contains(actor))actions.add(ActionType.TEACH);
        if(job==VillageProfession.BAILIFF&&housing.distributionAvailable())actions.add(ActionType.OFFER_HOUSING);
        if(housingOffers.containsKey(actor)){actions.add(ActionType.ACCEPT_HOUSING);actions.add(ActionType.DECLINE_HOUSING);}
        return actions;
    }
    public List<VillageBuilding> eligibleBuildings(UUID actor,ActionType action){
        if(housing==null||!availableActions(actor).contains(action))return List.of();
        return housing.publicBuildings().stream().filter(building->!building.destroyed()).filter(building->switch(action){
            case OFFER_HOUSING -> building.occupant().isEmpty();
            case RESTORE_BUILDING -> building.building().profession().hasSingleUsePower()&&!building.singleUsePowerAvailable();
            case IGNITE,RAVEN -> true;
            default -> false;
        }).map(VillageHousing.BuildingSnapshot::building).toList();
    }
    public boolean submitBuilding(UUID actor,ActionType action,VillageBuilding building,UUID applicant,ActionToken token){
        if(!valid(token)||building==null||!eligibleBuildings(actor,action).contains(building))return false;
        if(action==ActionType.OFFER_HOUSING){
            if(applicant==null||!alive(applicant))return false;
            var offer=housing.offerBuilding(actor,applicant,building);
            if(offer.isEmpty())return false;
            housingOffers.put(applicant,offer.get());emit("village-housing-offer",applicant,"building",building.displayName(),"player",name(actor));return true;
        }
        if(applicant!=null)return false;
        if(action==ActionType.RESTORE_BUILDING){
            if(!housing.restoreBuildingPower(actor,building))return false;
            emit("village-restored",null,"building",building.displayName());return true;
        }
        if(action==ActionType.RAVEN){
            if(!housing.markForVote(building))return false;
            note("village-raven-marked",actor,"building",building.displayName());individualDone(actor);return true;
        }
        if(action!=ActionType.IGNITE)return false;
        var predation=new VillageActions.PackPredationSnapshot(effectivePackAttack(packVictim)?Set.of(packVictim):Set.of(),
                packAttackers.stream().filter(this::alive).collect(Collectors.toSet()));
        var fire=villageActions.ignite(actor,building,predation);
        if(!fire.accepted())return false;
        var intent=fire.intent().orElseThrow();
        if(intent.canceledCollectivePredationVictim().isPresent())packVictim=null;
        intent.retaliation().ifPresent(death->fireRetaliations.add(death.player()));
        // Fire and its public housing consequence are announced only when the night ends.
        pendingFireBuilding=building;
        seating=housing.logicalSeating();individualDone(actor);return true;
    }
    private VillageBuilding pendingFireBuilding;
    private boolean confess(UUID actor,List<UUID> targets){
        var confession=villageActions.confess(actor,targets.getFirst());
        if(!confession.accepted())return false;
        Participant target=participants.get(targets.getFirst());
        note("village-confession",actor,"target",target.name(),"role",target.role().name());return true;
    }
    private boolean shave(UUID actor,List<UUID> targets){
        var judgment=participants.get(targets.getFirst()).wolfAligned()?VillageActions.WolfJudgment.WOLF:VillageActions.WolfJudgment.NOT_WOLF;
        var shaved=villageActions.shave(actor,targets.getFirst(),judgment);
        if(!shaved.accepted())return false;
        beginResolution(shaved.intent().orElseThrow().deaths().stream().map(death->new NightActionResolver.Death(death.player(),DeathCause.BARBER)).toList(),Continuation.RESUME);
        return true;
    }
    private boolean teach(UUID actor,List<UUID> targets){
        if(!housing.validTeacherTargets(actor,new HashSet<>(targets))||!teachersActed.add(actor))return false;
        teacherExcluded.addAll(targets);
        if(votes!=null)targets.forEach(votes::removeVoter);
        if(targets.isEmpty())emit("village-teaching-none",null);
        else emit("village-teaching",null,"players",targets.stream().map(this::name).collect(Collectors.joining(", ")));
        if(votes!=null)resumeInterruptedPhase();return true;
    }
    private boolean answerHousing(UUID actor,boolean accepted){
        var offer=housingOffers.remove(actor);if(offer==null)return false;
        var response=housing.respondToOffer(offer,accepted);
        if(response==VillageHousing.HousingResponse.INVALID)return false;
        if(response==VillageHousing.HousingResponse.ACCEPTED){
            seating=housing.logicalSeating();
            if(votes!=null&&!housing.professionAllowsVoting(actor))votes.removeVoter(actor);
            emit("village-housed",null,"player",name(actor),"building",offer.building().displayName());
        }
        return true;
    }
    private boolean requestPardon(UUID actor){
        if(!villageActions.requestPardon(actor).accepted())return false;
        pardonRequested=true;emit("village-pardon-requested",null,"player",name(actor));return true;
    }
    private boolean pardon(UUID actor){
        if(!villageActions.pardon(actor).accepted())return false;
        emit("village-pardoned",null,"player",name(villageCondemned));finishVillageVerdict();return true;
    }
    private void finishVillageVerdict(){
        var verdict=villageActions.finishVerdictBeforeReveal();villageCondemned=null;pardonRequested=false;
        if(verdict.isEmpty()||verdict.get().pardoned()||!alive(verdict.get().condemned()))finishDay();
        else executeUnpardonedVerdict(verdict.get().condemned());
    }
    private Set<ActionType> characterActions(UUID actor){
        Participant p=participants.get(actor);if(p==null||!p.connected())return Set.of();
        if(phase()==GamePhase.DEATH_RESOLUTION){if(actor.equals(pendingScapegoat))return Set.of(ActionType.ELECTORATE);if(actor.equals(pendingHunter))return Set.of(ActionType.SHOOT);if(actor.equals(pendingSuccessor))return Set.of(ActionType.SUCCESSOR);return Set.of();}
        if(!p.alive())return Set.of();
        if(phase()==GamePhase.SERVANT_CHOICE)return actor.equals(pendingServant)&&servantEligible(p)?Set.of(ActionType.SERVE):Set.of();
        if (officialProfile() && (phase()==GamePhase.MAYOR_ELECTION||phase()==GamePhase.DAY_NOMINATION
                ||phase()==GamePhase.DAY_VOTE||phase()==GamePhase.TIE_BREAK) && (votes==null||!votes.voters().contains(actor))) return Set.of();
        if(phase() == GamePhase.DAY_DISCUSSION && rules.councilEvents() && !reprieveGranted
                && actor.equals(mayor) && alive().size() >= 2) return Set.of(ActionType.REPRIEVE);
        if (phase() == GamePhase.DAY_VOTE && rules.nightTactics() && actor.equals(ravenTarget)) {
            return ravenDefied ? Set.of() : Set.of(ActionType.VOTE, ActionType.DEFY_RAVEN);
        }
        if(phase()==GamePhase.DAY_VOTE&&officialProfile()&&p.powerRole()==RoleId.STUTTERING_JUDGE&&p.judgePowerAvailable()&&!event(NocturneEvent.JUSTICE_UNIQUE))return Set.of(ActionType.VOTE,ActionType.SECOND_VOTE);
        if(phase()==GamePhase.MAYOR_ELECTION||phase()==GamePhase.DAY_NOMINATION||phase()==GamePhase.DAY_VOTE)return Set.of(ActionType.VOTE);
        if(phase()==GamePhase.TIE_BREAK)return electionRunoff||verdictRunoff||actor.equals(mayor)?Set.of(ActionType.VOTE):Set.of();
        if(phase()!=GamePhase.NIGHT_ACTIONS||acted.contains(actor)||turn==null)return Set.of();
        RoleId power=p.powerRole();
        if(officialProfile()&&power==null&&turn!=NightTurn.PACK)return Set.of();
        return switch(turn){
            case THIEF,COMEDIAN -> Set.of();
            case WOLF_DOG -> power==RoleId.WOLF_DOG&&initialChoicePending.contains(actor)?Set.of(ActionType.WOLF_JOIN,ActionType.WOLF_STAY):Set.of();
            case WILD_CHILD -> power==RoleId.WILD_CHILD&&initialChoicePending.contains(actor)?Set.of(ActionType.MODEL):Set.of();
            case INFECTED_WOLF -> power==RoleId.INFECTED_WOLF&&!infectionAttempts.contains(actor)&&!infectionSucceeded&&alive(packVictim)?Set.of(ActionType.INFECT):Set.of();
            case CUPID -> power==RoleId.CUPID&&initialChoicePending.contains(actor)?Set.of(ActionType.CUPID):Set.of();
            case GUARD -> power==RoleId.GUARD?Set.of(ActionType.PROTECT):Set.of();
            case SEER -> power==RoleId.SEER?Set.of(ActionType.INSPECT):Set.of();
            case FOX -> power==RoleId.FOX&&p.foxPowerAvailable()?Set.of(ActionType.FOX_SNIFF):Set.of();
            case BIG_BAD_WOLF -> power==RoleId.BIG_BAD_WOLF&&!bigBadPowerLost?Set.of(ActionType.BIG_BAD_WOLF):Set.of();
            case FLUTE_PLAYER -> power==RoleId.FLUTE_PLAYER?Set.of(ActionType.CHARM):Set.of();
            case SAVANT_MONKEY -> power==RoleId.SAVANT_MONKEY&&!monkeySpent.contains(actor)?Set.of(ActionType.MONKEY_INSPECT):Set.of();
            case POWERFUL_WOLF_MOTHER -> power==RoleId.POWERFUL_WOLF_MOTHER&&night<=2?Set.of(ActionType.MOTHER_SUPPRESS):Set.of();
            case COLOSSUS -> power==RoleId.COLOSSUS&&effectivePackAttack(actor)?Set.of(ActionType.COLOSSUS_REVENGE):Set.of();
            case PACK -> p.wolfAligned()?Set.of(ActionType.PACK_VOTE):Set.of();
            case WHITE_WOLF -> power==RoleId.WHITE_WOLF?Set.of(ActionType.WHITE_KILL):Set.of();
            case WITCH -> {
                if(power!=RoleId.WITCH)yield Set.of();
                Set<ActionType> choices=EnumSet.noneOf(ActionType.class);
                if(canHeal(p))choices.add(ActionType.HEAL);
                if(p.deathPotion()&&!event(NocturneEvent.TREVE_POISON))choices.add(ActionType.POISON);
                yield Collections.unmodifiableSet(choices);
            }
            case RAVEN -> power==RoleId.RAVEN?Set.of(ActionType.RAVEN):Set.of();
            case PYROMANIAC -> power==RoleId.PYROMANIAC&&firePowers.computeIfAbsent(actor,unused->new VillageActions.PyromaniacPower()).available()?Set.of(ActionType.IGNITE):Set.of();
            case BAKER,GYPSY -> Set.of();
        };
    }
    public List<UUID> eligibleTargets(UUID actor,ActionType action){
        if(!availableActions(actor).contains(action))return List.of();
        List<UUID> candidates=alive().stream().map(Participant::id).toList();
        return candidates.stream().filter(target -> !officialProfile() || !lethalAction(action)
                || !loveComponent(actor).contains(target)).filter(target->switch(action){
            case VOTE -> votes!=null&&votes.candidates().contains(target)
                    && !(event(NocturneEvent.HUMILITE)&&phase()!=GamePhase.MAYOR_ELECTION&&!electionRunoff&&target.equals(actor));
            case CUPID,SHOOT,ELECTORATE,FOX_SNIFF -> true;
            case SUCCESSOR -> !villageEnabled()||housing.farmerCaptainCandidates(night).contains(target);
            case PROTECT -> guardEventTarget(actor,target);
            case INSPECT -> event(NocturneEvent.MIROIR)||!target.equals(actor);
            case POISON,REPRIEVE,MODEL -> !target.equals(actor);
            case RAVEN -> !villageEnabled()&&!target.equals(actor);
            case CONFESS -> true;
            case SHAVE -> housing.isHoused(target);
            case TEACH -> housing.isHoused(target);
            case OFFER_HOUSING -> housing.isVagabond(target);
            case PACK_VOTE -> !participants.get(target).wolfAligned()&&(housing==null||!housing.innkeeperImmune(target))&&packEventTarget(target);
            case WHITE_KILL -> !target.equals(actor)&&participants.get(target).wolfAligned();
            case HEAL -> target.equals(packVictim)&&!(event(NocturneEvent.SOIN_ALTRUISTE)&&actor.equals(target));
            case BIG_BAD_WOLF -> !target.equals(actor)&&!participants.get(target).wolfAligned();
            case CHARM -> !target.equals(actor)&&!participants.get(target).charmed();
            case COLOSSUS_REVENGE -> !target.equals(actor)&&participants.get(target).wolfAligned();
            case MONKEY_INSPECT -> !target.equals(actor)&&!monkeyInspected.getOrDefault(actor,Set.of()).contains(target);
            case MOTHER_SUPPRESS -> true;
            case DEFY_RAVEN,WOLF_JOIN,WOLF_STAY,INFECT,SERVE,SECOND_VOTE,
                    RESTORE_BUILDING,ACCEPT_HOUSING,DECLINE_HOUSING,REQUEST_PARDON,PARDON,IGNITE -> false;
        }).toList();
    }
    public boolean discoverLittleGirl(UUID wolf,UUID girl,ActionToken token){
        if(!officialProfile()||!valid(token)||phase()!=GamePhase.NIGHT_ACTIONS||turn!=NightTurn.PACK)return false;
        Participant observer=participants.get(wolf),target=participants.get(girl);
        if(observer==null||target==null||!observer.alive()||!observer.connected()||!observer.wolfAligned()
                ||!target.alive()||!target.connected()||target.wolfAligned()||target.powerRole()!=RoleId.LITTLE_GIRL)return false;
        packVictim=girl;
        packAttackers=alive().stream().filter(Participant::wolfAligned).map(Participant::id).collect(Collectors.toCollection(LinkedHashSet::new));
        votes=null;
        nextNightTurn();
        return true;
    }
    private boolean valid(ActionToken token){return token!=null&&token.equals(token())&&phase()!=GamePhase.PAUSED&&remainingSeconds()>0;}
    public boolean pendingRoleChoice(UUID actor){
        Participant p=participants.get(actor);
        if(p==null||!p.alive()||!p.connected()||!p.powersActive()||acted.contains(actor)||phase()!=GamePhase.NIGHT_ACTIONS)return false;
        return turn==NightTurn.THIEF&&p.role()==RoleId.THIEF&&initialChoicePending.contains(actor)&&!thiefReserve.isEmpty()
                ||turn==NightTurn.COMEDIAN&&p.role()==RoleId.COMEDIAN&&!actorReserve.isEmpty();
    }
    public List<RoleId> roleChoices(UUID actor){
        if(!pendingRoleChoice(actor))return List.of();
        return List.copyOf(turn==NightTurn.THIEF?thiefReserve:actorReserve);
    }
    public boolean roleChoiceRequired(UUID actor){
        return pendingRoleChoice(actor)&&turn==NightTurn.THIEF&&thiefReserve.size()==2
                &&thiefReserve.stream().allMatch(RoleId::isWolf);
    }
    public boolean chooseRole(UUID actor,RoleId role,ActionToken token){
        if(role==null||!valid(token)||!roleChoices(actor).contains(role))return false;
        Participant p=participants.get(actor);
        if(turn==NightTurn.THIEF){
            acquireRole(p,role);thiefReserve.clear();
            note("thief-role",actor,"role",role.name());
        }else{
            p.borrowPower(role,night+1);borrowedCards.put(actor,role);
            if(role==RoleId.WILD_CHILD||role==RoleId.WOLF_DOG)initialChoicePending.add(actor);
            note("comedian-power",actor,"role",role.name());
        }
        individualDone(actor);return true;
    }
    private void consumePower(UUID actor){
        RoleId borrowed=borrowedCards.remove(actor);
        if(borrowed!=null)actorReserve.remove(borrowed);
    }
    private void acquireRole(Participant player,RoleId role){
        player.replaceRole(role);initialChoicePending.add(player.id());
        if(role==RoleId.PYROMANIAC)firePowers.put(player.id(),new VillageActions.PyromaniacPower());
        wildModels.remove(player.id());infectionAttempts.remove(player.id());borrowedCards.remove(player.id());
        emit("role",player.id(),"role",role.name());
        if(role==RoleId.REVEALED_VILLAGER)emit("revealed-villager",null,"player",player.name());
        if(role==RoleId.TWO_SISTERS||role==RoleId.THREE_BROTHERS){
            List<Participant> siblings=alive().stream()
                    .filter(other->!other.id().equals(player.id())&&other.powerRole()==role).toList();
            siblings.forEach(other->note("siblings",other.id(),"members",player.name()));
            if(!siblings.isEmpty())note("siblings",player.id(),"members",siblings.stream()
                    .map(Participant::name).collect(Collectors.joining(", ")));
        }
        announcePack();
    }
    private void announcePack(){
        String members=alive().stream().filter(Participant::wolfAligned).map(Participant::name).collect(Collectors.joining(", "));
        alive().stream().filter(Participant::wolfAligned).forEach(p->emit("pack",p.id(),"members",members));
    }
    private boolean chooseWolfCamp(UUID actor,boolean wolves){
        if(wolves){participants.get(actor).joinWolves();announcePack();}
        initialChoicePending.remove(actor);
        note("wolf-dog-camp",actor,"camp",wolves?"WOLVES":"VILLAGE");individualDone(actor);return true;
    }
    private boolean chooseModel(UUID actor,List<UUID> targets){
        wildModels.put(actor,targets.getFirst());initialChoicePending.remove(actor);
        note("wild-child-model",actor,"player",name(targets.getFirst()));individualDone(actor);return true;
    }
    private boolean infectVictim(UUID actor){
        Participant target=participants.get(packVictim);
        if(target==null||!target.alive())return false;
        infectionAttempts.add(actor);consumePower(actor);
        note("infection-used",actor);
        if(!(target.powerRole()==RoleId.ELDER&&target.resistedWolfAttacks()==0)){
            if(target.role()==RoleId.FLUTE_PLAYER||target.role()==RoleId.ABOMINABLE_SECTARIAN)target.replaceRole(RoleId.WEREWOLF);
            target.infect();infectionSucceeded=true;packVictim=null;
            note("infected",target.id());announcePack();
        }
        individualDone(actor);return true;
    }
    private Set<UUID> loveComponent(UUID actor){
        Set<UUID> seen=new LinkedHashSet<>();ArrayDeque<UUID> pending=new ArrayDeque<>();pending.add(actor);
        while(!pending.isEmpty()){
            UUID id=pending.removeFirst();if(!seen.add(id))continue;
            Participant p=participants.get(id);if(p==null)continue;
            for(UUID partner:p.lovers())if(participants.containsKey(partner)&&participants.get(partner).lovers().contains(id))pending.add(partner);
        }
        seen.remove(actor);return seen;
    }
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
        for(Participant wolf:alive().stream().filter(Participant::wolfAligned).toList()){
            emit(key,wolf.id(),"voter",name(actor),"target",name(choice));
        }
    }
    private boolean cupid(UUID actor,List<UUID> targets){
        UUID a=targets.get(0),b=targets.get(1);
        if(!officialProfile()&&(participants.get(a).lover()!=null||participants.get(b).lover()!=null))return false;
        if(participants.get(a).lovers().contains(b))return false;
        participants.get(a).link(b);participants.get(b).link(a);
        initialChoicePending.remove(actor);consumePower(actor);
        note("lovers",a,"partner",name(b));note("lovers",b,"partner",name(a));individualDone(actor);return true;
    }
    private boolean protect(UUID actor,List<UUID> targets){UUID target=targets.getFirst();protectedPlayers.add(target);lastProtection.put(actor,target);lastProtectionNight.put(actor,night);individualDone(actor);return true;}
    private boolean inspect(UUID actor,List<UUID> targets){
        UUID target=targets.getFirst();
        if(event(NocturneEvent.ORACLE_VOILE))note("nocturne-oracle",actor,"target",name(target),"answer",participants.get(target).wolfAligned()?"Oui":"Non");
        else note("inspect",actor,"target",name(target),"role",participants.get(target).role().name());
        individualDone(actor);return true;
    }
    private boolean foxSniff(UUID actor,List<UUID> targets){
        List<UUID> trio=foxTrio(targets.getFirst());
        boolean wolf=trio.stream().anyMatch(id->participants.get(id).wolfAligned());
        note("fox-result",actor,"result",wolf?"oui":"non","players",trio.stream().map(this::name).collect(Collectors.joining(", ")));
        if(!wolf)participants.get(actor).exhaustFoxPower();
        individualDone(actor);return true;
    }
    private boolean whiteKill(UUID actor,List<UUID> targets){whiteVictim=targets.getFirst();individualDone(actor);return true;}
    private boolean charm(UUID actor,List<UUID> targets){
        targets.forEach(id->participants.get(id).charm());
        note("flute-charmed",actor,"players",targets.stream().map(this::name).collect(Collectors.joining(", ")));
        String members=alive().stream().filter(Participant::charmed).map(Participant::name).collect(Collectors.joining(", "));
        alive().stream().filter(Participant::charmed).forEach(p->note("charmed-members",p.id(),"members",members));
        individualDone(actor);return true;
    }
    private boolean monkeyInspect(UUID actor,List<UUID> targets){
        Participant target=participants.get(targets.getFirst());
        monkeyInspected.computeIfAbsent(actor,unused->new HashSet<>()).add(target.id());
        note("monkey-inspect",actor,"target",target.name(),"role",target.role().name());
        if(target.wolfAligned()){
            monkeySpent.add(actor);acted.add(actor);consumePower(actor);emit("monkey-scream",null);
            concealingDeaths=true;
            beginResolution(List.of(new NightActionResolver.Death(actor,DeathCause.MONKEY)),Continuation.RESUME);
            concealingDeaths=false;
        }else if(target.activeCamp()!=Camp.VILLAGE){monkeySpent.add(actor);individualDone(actor);}
        else note("monkey-continue",actor);
        return true;
    }
    private boolean motherSuppress(UUID actor,List<UUID> targets){
        Participant target=participants.get(targets.getFirst());
        note("mother-choice",actor,"player",target.name());
        if(target.activeCamp()==Camp.VILLAGE){
            maskedVillageCards.putIfAbsent(target.id(),target.powerRole()==null?target.role():target.powerRole());
            target.replaceRole(RoleId.VILLAGER);wildModels.remove(target.id());borrowedCards.remove(target.id());
            note("mother-targeted",target.id());
        }
        individualDone(actor);return true;
    }
    private boolean protectedByGuard(UUID target){
        Participant player=participants.get(target);
        return protectedPlayers.contains(target)&&!(officialProfile()&&player!=null&&player.powerRole()==RoleId.LITTLE_GIRL);
    }
    private boolean effectivePackAttack(UUID actor){return alive(actor)&&actor.equals(packVictim)&&!protectedByGuard(actor)&&!savedPlayers.contains(actor)
            &&(housing==null||!housing.innkeeperImmune(actor));}
    private boolean heal(UUID actor,List<UUID> targets){
        Participant witch=participants.get(actor);if(!canHeal(witch))return false;
        witch.consumeLife();consumePower(actor);savedPlayers.add(packVictim);note("potion-life",actor,"target",name(packVictim));if(!witch.deathPotion())individualDone(actor);return true;
    }
    private boolean poison(UUID actor,List<UUID> targets){
        Participant witch=participants.get(actor);if(!witch.deathPotion())return false;
        witch.consumeDeath();consumePower(actor);poisonedPlayers.add(targets.getFirst());note("potion-death",actor,"target",name(targets.getFirst()));if(!canHeal(witch))individualDone(actor);return true;
    }
    private boolean raven(UUID actor,List<UUID> targets){
        ravenTarget=targets.getFirst();
        if(rules.nightTactics())note("raven-marked",actor,"target",name(ravenTarget));
        individualDone(actor);return true;
    }
    private boolean shoot(UUID actor,List<UUID> targets){consumePower(actor);pendingHunter=null;enqueueDeath(targets.getFirst(),DeathCause.HUNTER);drainDeaths();nextDeathPrompt();return true;}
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
        return action==ActionType.PACK_VOTE||action==ActionType.WHITE_KILL||action==ActionType.POISON||action==ActionType.SHOOT||action==ActionType.BIG_BAD_WOLF||action==ActionType.COLOSSUS_REVENGE||action==ActionType.SHAVE;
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
    private void individualDone(UUID actor){
        if(turn!=NightTurn.COMEDIAN)consumePower(actor);
        acted.add(actor);if(allNightActorsDone())nextNightTurn();
    }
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
    private List<UUID> nightActors(){return alive().stream().filter(p->switch(turn){
        case THIEF -> p.powerRole()==RoleId.THIEF&&initialChoicePending.contains(p.id())&&!thiefReserve.isEmpty();
        case COMEDIAN -> p.powerRole()==RoleId.COMEDIAN&&!actorReserve.isEmpty();
        case WOLF_DOG -> p.powerRole()==RoleId.WOLF_DOG&&initialChoicePending.contains(p.id());
        case WILD_CHILD -> p.powerRole()==RoleId.WILD_CHILD&&initialChoicePending.contains(p.id());
        case INFECTED_WOLF -> p.powerRole()==RoleId.INFECTED_WOLF&&!infectionAttempts.contains(p.id())&&!infectionSucceeded&&alive(packVictim);
        case CUPID -> p.powerRole()==RoleId.CUPID&&initialChoicePending.contains(p.id());
        case GUARD -> p.powerRole()==RoleId.GUARD;case SEER -> p.powerRole()==RoleId.SEER;
        case FOX -> p.powerRole()==RoleId.FOX&&p.foxPowerAvailable();
        case BIG_BAD_WOLF -> p.powerRole()==RoleId.BIG_BAD_WOLF&&!bigBadPowerLost;
        case FLUTE_PLAYER -> p.powerRole()==RoleId.FLUTE_PLAYER;
        case SAVANT_MONKEY -> p.powerRole()==RoleId.SAVANT_MONKEY&&!monkeySpent.contains(p.id());
        case POWERFUL_WOLF_MOTHER -> p.powerRole()==RoleId.POWERFUL_WOLF_MOTHER&&night<=2;
        case COLOSSUS -> p.powerRole()==RoleId.COLOSSUS&&effectivePackAttack(p.id());
        case PACK -> p.wolfAligned();case WHITE_WOLF -> p.powerRole()==RoleId.WHITE_WOLF;
        case WITCH -> p.powerRole()==RoleId.WITCH;case RAVEN -> p.powerRole()==RoleId.RAVEN;
        case GYPSY -> spiritism!=null&&firstEliminated!=null&&spiritism.remainingCards()>0&&!spiritism.hasPendingQuestion()&&p.powerRole()==RoleId.GYPSY;
        case BAKER -> housing!=null&&housing.professionOf(p.id()).orElse(null)==VillageProfession.BAKER;
        case PYROMANIAC -> housing!=null&&p.powerRole()==RoleId.PYROMANIAC
                &&firePowers.computeIfAbsent(p.id(),unused->new VillageActions.PyromaniacPower()).available();
    }).map(Participant::id).toList();}
    private boolean hasGuardTarget(UUID guardId){
        return alive().stream().anyMatch(target->
                guardEventTarget(guardId,target.id()));
    }
    private boolean hasWitchAction(UUID witchId){
        Participant witch=participants.get(witchId);
        return witch!=null&&((witch.deathPotion()&&!event(NocturneEvent.TREVE_POISON)&&alive().size()>=2)||canHeal(witch));
    }
    private boolean canHeal(Participant witch) {
        return witch.lifePotion() && packVictim != null && !packAttackWarded()
                && !(event(NocturneEvent.SOIN_ALTRUISTE)&&witch.id().equals(packVictim));
    }
    private void beginNight(){
        if(villageActions!=null)villageActions.closeWindow();
        teacherExcluded.clear();teachersActed.clear();housingOffers.clear();finalVerdictBallots=Map.of();fireRetaliations.clear();pendingFireBuilding=null;
        if(housing!=null)housing.clearVoteMark();
        reprieved = null;
        ravenDefied = false;
        councilEvent = CouncilEvent.NONE;
        verdictRunoff = false;
        night++;participants.values().forEach(p->p.expireBorrowedPower(night));borrowedCards.clear();
        turn=null;nightTurnIndex=-1;acted.clear();protectedPlayers.clear();savedPlayers.clear();poisonedPlayers.clear();
        packVictim=null;whiteVictim=null;bigBadVictim=null;colossusVictim=null;ravenTarget=null;votes=null;electionRunoff=false;secondVotePending=false;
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
        if(turn==NightTurn.GYPSY&&spiritism!=null){spiritism.cancelOffer();selectedQuestion=-1;}
        if(villageActions!=null&&(turn==NightTurn.BAKER||turn==NightTurn.PYROMANIAC))villageActions.closeWindow();
        if(turn==NightTurn.SAVANT_MONKEY)monkeySpent.addAll(nightActors());
        if(turn==NightTurn.PACK&&votes!=null){List<UUID> leaders=votes.leaders();packVictim=leaders.size()==1?leaders.getFirst():null;
            packAttackers=alive().stream().filter(Participant::wolfAligned).map(Participant::id).collect(Collectors.toCollection(LinkedHashSet::new));}
        if(turn==NightTurn.THIEF||turn==NightTurn.WOLF_DOG||turn==NightTurn.CUPID){
            RoleId completed=switch(turn){case THIEF->RoleId.THIEF;case WOLF_DOG->RoleId.WOLF_DOG;default->RoleId.CUPID;};
            initialChoicePending.removeIf(id->participants.get(id).powerRole()==completed);
        }
        acted.clear();votes=null;
        while(++nightTurnIndex<NightTurn.values().length){
            turn=NightTurn.values()[nightTurnIndex];
            if(turn==NightTurn.BIG_BAD_WOLF&&event(NocturneEvent.GRAND_LOUP_REPOS)
                    ||turn==NightTurn.WHITE_WOLF&&event(NocturneEvent.LOUP_BLANC_REPOS))continue;
            if(turn==NightTurn.WHITE_WOLF&&night%2!=0)continue;
            List<UUID> actors=nightActors();
            boolean maskedCall=maskedVillageCards.entrySet().stream().anyMatch(entry->alive(entry.getKey())&&matchesTurn(entry.getValue(),turn));
            if(actors.isEmpty()&&!maskedCall)continue;
            if(turn==NightTurn.GYPSY){
                if(actors.isEmpty())continue;
                spiritism.propose(actors.getFirst(),spiritism.availableCardIds().getFirst());selectedQuestion=-1;
            }
            if(turn==NightTurn.BAKER&&!villageActions.openBakerObservationAfterWolvesSleep(night).accepted())continue;
            if(turn==NightTurn.PYROMANIAC&&!villageActions.openPyromaniacWindow(actors.getFirst(),night,firePowers.get(actors.getFirst())).accepted())continue;
            if((turn==NightTurn.CUPID||turn==NightTurn.SEER||turn==NightTurn.RAVEN)&&alive().size()<2)continue;
            if(turn==NightTurn.GUARD&&actors.stream().noneMatch(this::hasGuardTarget))continue;
            if(turn==NightTurn.WHITE_WOLF&&alive().stream().filter(Participant::wolfAligned).count()<2)continue;
            if(turn==NightTurn.WITCH){
                if(packAttackWarded())for(UUID witch:actors)note("witch-warded",witch,"target",name(packVictim));
                if(!maskedCall&&actors.stream().noneMatch(this::hasWitchAction))continue;
            }
            if(turn==NightTurn.PACK){
                List<UUID> packTargets=alive().stream().filter(p->!p.wolfAligned())
                        .filter(p->housing==null||!housing.innkeeperImmune(p.id())).filter(p->packEventTarget(p.id())).map(Participant::id).toList();
                if(packTargets.isEmpty())continue;
                votes=new VoteManager(actors,packTargets);
            }
            String key=turn.name().toLowerCase(Locale.ROOT).replace('_','-');
            enter(GamePhase.NIGHT_ACTIONS,activeEvent==null?rules.duration(key):activeEvent.duration(key,rules.duration(key),rules.accelerated()));
            if(turn==NightTurn.THIEF||turn==NightTurn.COMEDIAN)for(UUID actor:actors){
                List<RoleId> cards=roleChoices(actor);
                emit(turn==NightTurn.THIEF?"thief-reserve":"comedian-reserve",actor,"cards",cards.stream().map(Enum::name).collect(Collectors.joining(", ")));
            }
            if(turn==NightTurn.WITCH && !packAttackWarded()) {
                for(UUID witch:actors)emit("witch-victim",witch,"target",name(packVictim));
            }
            if(turn==NightTurn.COLOSSUS)for(UUID actor:actors){
                Set<UUID> audience=alive().stream().filter(Participant::wolfAligned).map(Participant::id).collect(Collectors.toCollection(LinkedHashSet::new));
                audience.add(actor);
                for(UUID viewer:audience)note("colossus-turn",viewer,"player",name(actor),"seconds",Integer.toString(remainingSeconds));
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
        Set<UUID> effectiveProtection=protectedPlayers.stream().filter(this::protectedByGuard).collect(Collectors.toSet());
        UUID effectivePack=housing!=null&&packVictim!=null&&housing.innkeeperImmune(packVictim)?null:packVictim;
        var intentions=new NightActionResolver.Intentions(effectivePack,whiteVictim,bigBadVictim,colossusVictim,effectiveProtection,savedPlayers,poisonedPlayers);
        var deaths=new NightActionResolver().resolve(intentions,new LinkedHashSet<>(livingIds()),rules.ruleProfile());
        if(!fireRetaliations.isEmpty()){
            deaths=new ArrayList<>(deaths);
            for(UUID wolf:fireRetaliations){
                var existing=deaths.stream().filter(death->death.player().equals(wolf)).findFirst();
                if(existing.isPresent()){
                    var causes=EnumSet.copyOf(existing.get().causes());causes.add(DeathCause.PYROMANIAC);
                    deaths.remove(existing.get());deaths.add(new NightActionResolver.Death(wolf,existing.get().cause(),causes));
                }else deaths.add(new NightActionResolver.Death(wolf,DeathCause.PYROMANIAC));
            }
        }
        if(pendingFireBuilding!=null){emit("village-fire",null,"building",pendingFireBuilding.displayName());pendingFireBuilding=null;}
        if(officialProfile())deaths=resistPuppet(resistAncien(deaths));
        beginResolution(deaths,Continuation.DAWN);
    }
    private boolean matchesTurn(RoleId role,NightTurn candidate){
        return switch(candidate){
            case THIEF -> role==RoleId.THIEF&&night==1;
            case COMEDIAN -> role==RoleId.COMEDIAN;
            case WOLF_DOG -> role==RoleId.WOLF_DOG&&night==1;
            case WILD_CHILD -> role==RoleId.WILD_CHILD&&night==1;
            case CUPID -> role==RoleId.CUPID&&night==1;
            case GUARD -> role==RoleId.GUARD;
            case SAVANT_MONKEY -> role==RoleId.SAVANT_MONKEY;
            case SEER -> role==RoleId.SEER;
            case FOX -> role==RoleId.FOX;
            case WITCH -> role==RoleId.WITCH;
            case COLOSSUS -> false;
            case RAVEN -> role==RoleId.RAVEN;
            default -> false;
        };
    }
    private boolean wolfAttack(DeathCause cause){return cause==DeathCause.PACK||cause==DeathCause.WHITE_WOLF||cause==DeathCause.BIG_BAD_WOLF;}
    private List<NightActionResolver.Death> resistPuppet(List<NightActionResolver.Death> deaths){
        List<NightActionResolver.Death> resolved=new ArrayList<>();
        for(var death:deaths){
            Participant target=participants.get(death.player());
            if(target.powerRole()==RoleId.PUPPET_MASTER&&!puppetRevealed.contains(target.id())&&death.causes().stream().anyMatch(this::wolfAttack)){
                puppetRevealed.add(target.id());consumePower(target.id());emit("puppet-revealed",null,"player",target.name());
                var causes=EnumSet.copyOf(death.causes());causes.removeIf(this::wolfAttack);
                if(!causes.isEmpty())resolved.add(new NightActionResolver.Death(target.id(),causes.iterator().next(),causes));
            }else resolved.add(death);
        }
        return resolved;
    }
    private List<NightActionResolver.Death> resistAncien(List<NightActionResolver.Death> deaths) {
        List<NightActionResolver.Death> result = new ArrayList<>();
        for (var death : deaths) {
            Participant target = participants.get(death.player());
            if(target.powerRole()==RoleId.ELDER && target.resistedWolfAttacks()==0
                    && death.causes().stream().anyMatch(this::wolfAttack)) {
                target.resistWolfAttack();
                consumePower(target.id());
                var causes = EnumSet.copyOf(death.causes());
                causes.remove(DeathCause.PACK);
                causes.remove(DeathCause.WHITE_WOLF);
                causes.remove(DeathCause.BIG_BAD_WOLF);
                if(!causes.isEmpty())result.add(new NightActionResolver.Death(death.player(),causes.iterator().next(),causes));
            } else result.add(death);
        }
        return result;
    }
    private List<UUID> eligibleVoters() {
        if(!officialProfile())return livingIds();
        return alive().stream().filter(p -> !p.idiotRevealed())
                .filter(p -> housing==null||housing.professionAllowsVoting(p.id())&&!teacherExcluded.contains(p.id()))
                .filter(p -> restrictedDay!=night||restrictedElectorate.contains(p.id())).map(Participant::id).toList();
    }
    private VoteManager villageVote(Collection<UUID> candidates, boolean weighted) {
        VoteManager ballot = new VoteManager(eligibleVoters(), candidates);
        if(officialProfile()&&weighted&&ballot.voters().contains(mayor)&&!event(NocturneEvent.EGALITE_CITOYENNE))ballot.weight(mayor,2);
        return ballot;
    }
    private void startElection(){
        electionRunoff=false;
        votes=villageVote(villageEnabled()?housing.farmerCaptainCandidates(night):livingIds(),false);
        if(villageEnabled()&&votes.candidates().isEmpty()){beginDiscussion();return;}
        if(officialProfile()&&votes.voters().isEmpty()){
            mayor=null;
            emit("no-electorate",null);
            beginDiscussion();
            return;
        }
        enter(GamePhase.MAYOR_ELECTION,rules.duration("mayor-election"));
    }
    private void openTribunal() {
        if(offices!=null)offices.closeForVillageVote();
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
                votes = villageVote(verdictCandidates(finalists), true);
                enter(GamePhase.DAY_DEFENSE, rules.defenseSeconds());
                return;
            }
        } else {
            emit("tribunal-open", null);
        }
        startDayVote(finalists);
    }
    private void startDayVote(Collection<UUID> finalists){
        votes=villageVote(verdictCandidates(finalists),true);
        openDayVote();
    }
    private List<UUID> verdictCandidates(Collection<UUID> finalists) {
        return finalists.stream()
                .filter(id->!event(NocturneEvent.CAPITAINE_ABRITE)||!id.equals(mayor))
                .filter(id->!event(NocturneEvent.GARDE_ABRITE)||townCrier().filter(id::equals).isEmpty()).filter(id->housing==null||!housing.innkeeperImmune(id)
                ||housing.markedOccupant().filter(id::equals).isPresent()).toList();
    }
    private void openDayVote() {
        int seconds = activeEvent==null?rules.duration("day-vote"):activeEvent.duration("day-vote",rules.duration("day-vote"),rules.accelerated());
        if (phase() == GamePhase.DAY_DEFENSE) {
            seconds = Math.max(rules.accelerated() ? 1 : 20, seconds - rules.defenseSeconds());
            if (votes.candidates().isEmpty()) {
                var living = livingIds();
                votes = villageVote(verdictCandidates(living), true);
                emit("tribunal-open", null);
            }
        }
        if(housing!=null)ravenTarget=housing.markedOccupant().orElse(null);
        if(alive(ravenTarget)){votes.bonus(ravenTarget,event(NocturneEvent.PLUME_MUETTE)?0:event(NocturneEvent.PLUME_LEGERE)?1:2);emit("raven",null,"player",name(ravenTarget));}
        enter(GamePhase.DAY_VOTE, seconds);
        if(officialProfile()&&votes.voters().isEmpty()){emit("no-electorate",null);secondVotePending=false;finishDay();}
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
        openVariantDay();
        if(villageActions!=null)villageActions.openDay();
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
        finalVerdictBallots=votes.ballots().isEmpty()?finalVerdictBallots:Map.copyOf(votes.ballots());
        List<UUID> leaders = councilEvent == CouncilEvent.GRACE || event(NocturneEvent.QUORUM) ? leadersWithQuorum() : votes.leaders();
        publishVoteResults(leaders);
        if (leaders.isEmpty() && councilEvent == CouncilEvent.GRACE) {
            emit("council-reprieve", null);
        }
        if(leaders.size()==1){executeVerdict(leaders.getFirst());return;}
        if(event(NocturneEvent.TREVE_EGALITES)&&leaders.size()>1){finishDay();return;}
        if(officialProfile()&&leaders.size()>1) {
            var scapegoat = alive().stream().filter(p -> p.role()==RoleId.SCAPEGOAT&&p.powersActive()).findFirst();
            if(scapegoat.isPresent()) {executeVerdict(scapegoat.get().id());return;}
            if(verdictRunoff){finishDay();return;}
            if(!alive(mayor)||event(NocturneEvent.CONSEIL_SANS_ARBITRE)) {
                verdictRunoff=true;votes=villageVote(leaders,true);
                enter(GamePhase.TIE_BREAK,rules.duration("tie-break"));return;
            }
        }
        if(leaders.size()>1&&alive(mayor)&&(!officialProfile()||votes.voters().contains(mayor))){
            electionRunoff=false;votes=new VoteManager(List.of(mayor),leaders);enter(GamePhase.TIE_BREAK,rules.duration("tie-break"));return;
        }
        finishDay();
    }
    private void finishDay(){
        Optional<GameResult> outcome=new WinConditionEvaluator().evaluate(participants.values(),individualWinners,rules.ruleProfile());
        if(outcome.isPresent()){finish(outcome.get());return;}
        if(secondVotePending){
            secondVotePending=false;verdictRunoff=false;electionRunoff=false;
            emit("judge-second-vote",null);startDayVote(livingIds());
        }else beginNight();
    }
    private void executeVerdict(UUID target) {
        if(housing!=null)housing.recordVerdictVotes(target,finalVerdictBallots);
        if(villageActions!=null&&villageActions.openVerdictAfterVote(target)){
            villageCondemned=target;pardonRequested=false;
            enter(GamePhase.VILLAGE_VERDICT,rules.duration("village-verdict"));
            emit("village-verdict",null,"player",name(target));return;
        }
        executeUnpardonedVerdict(target);
    }
    private void executeUnpardonedVerdict(UUID target) {
        if (target.equals(reprieved)) {
            emit("reprieve-used", null, "player", name(target));
            finishDay();
        } else {
            Participant condemned=participants.get(target);
            boolean publicCard=condemned.role()==RoleId.REVEALED_VILLAGER||condemned.idiotRevealed()||puppetRevealed.contains(target);
            Optional<Participant> servant=officialProfile()&&!publicCard?alive().stream()
                    .filter(p->!p.id().equals(target)&&servantEligible(p)).findFirst():Optional.empty();
            if(servant.isPresent()){
                pendingServant=servant.get().id();servantVictim=target;
                enter(GamePhase.SERVANT_CHOICE,rules.duration("servant"));
                emit("servant-turn",pendingServant,"player",name(target),"seconds",Integer.toString(remainingSeconds));
            }else completeVerdict(target);
        }
    }
    private boolean servantEligible(Participant p){
        return p!=null&&p.alive()&&p.powerRole()==RoleId.DEVOTED_SERVANT&&p.lovers().isEmpty();
    }
    private boolean serve(UUID actor){
        Participant servant=participants.get(actor),condemned=participants.get(servantVictim);
        if(!actor.equals(pendingServant)||!servantEligible(servant)||condemned==null||!condemned.alive())return false;
        RoleId acquired=condemned.role();
        VillageActions.PyromaniacPower inheritedFire=firePowers.remove(condemned.id());
        if(actor.equals(mayor)){successions.addLast(actor);mayor=null;}
        // The condemned card is taken before its public reveal; the discarded Servant card replaces it.
        condemned.replaceRole(RoleId.DEVOTED_SERVANT);
        acquireRole(servant,acquired);
        if(inheritedFire!=null)firePowers.put(actor,inheritedFire);
        emit("servant-used",null,"player",servant.name());
        note("servant-role",actor,"role",acquired.name());
        finishServantVerdict();return true;
    }
    private void finishServantVerdict(){
        UUID target=servantVictim;pendingServant=null;servantVictim=null;
        if(alive(target))completeVerdict(target);else finishDay();
    }
    private void completeVerdict(UUID target){
        if(officialProfile()&&participants.get(target).powerRole()==RoleId.IDIOT
                &&!participants.get(target).idiotRevealed()) {
            participants.get(target).revealIdiot();
            emit("idiot-revealed",null,"player",name(target));
            if(target.equals(mayor)){mayor=null;captainAbolished=true;emit("captain-abolished",null);}
            finishDay();
        } else {
            beginResolution(List.of(new NightActionResolver.Death(target, DeathCause.PUBLIC_VOTE)), Continuation.NEXT_NIGHT);
        }
    }
    public int graceMinimum() { return Math.ceilDiv(alive().size(), 3); }

    private List<UUID> leadersWithQuorum() {
        Map<UUID, Long> support = votes.ballots().values().stream().collect(Collectors.groupingBy(
                java.util.function.Function.identity(), Collectors.counting()));
        int required = event(NocturneEvent.QUORUM)?Math.max(1,Math.ceilDiv(votes.voters().size(),2)):graceMinimum();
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
            case ROLE_REVEAL -> {if(officialProfile()&&alive().stream().anyMatch(p->p.role()==RoleId.ANGEL))beginDiscussion();else beginNight();}
            case NIGHT_TRANSITION -> nextNightTurn();
            case NIGHT_ACTIONS -> {
                if(officialProfile()&&nightActors().stream().anyMatch(id->!acted.contains(id)
                        &&(roleChoiceRequired(id)||turn==NightTurn.WILD_CHILD&&initialChoicePending.contains(id)))){
                    suspendMandatoryChoice();return;
                }
                nextNightTurn();
            }
            case SERVANT_CHOICE -> finishServantVerdict();
            case VILLAGE_VERDICT -> finishVillageVerdict();
            case DAWN -> {
                if(consultation!=null&&!spiritPublished)emit("spirit-silence",null);
                consultation=null;
                if(rules.nightTactics() && alive(ravenTarget))note("raven-warning",ravenTarget);
                if((villageEnabled()?night>=2&&mayor==null:night==1)&&alive().size()>=3&&!captainAbolished)startElection();else beginDiscussion();
            }
            case MAYOR_ELECTION -> finishElection();
            case DAY_DISCUSSION -> openTribunal();
            case DAY_NOMINATION -> finishNominations();
            case DAY_DEFENSE -> openDayVote();
            case DAY_VOTE -> finishDayVote();
            case TIE_BREAK -> {if(electionRunoff)finishElection();else if(verdictRunoff)finishDayVote();else finishDay();}
            case DEATH_RESOLUTION -> {
                if(officialProfile()&&(pendingScapegoat!=null||pendingSuccessor!=null)){suspendMandatoryChoice();return;}
                if(pendingScapegoat!=null){chooseElectorate(pendingScapegoat,livingIds());return;}
                if(pendingHunter!=null)pendingHunter=null;
                else if(pendingSuccessor!=null){chooseAutomaticSuccessor();pendingSuccessor=null;}
                nextDeathPrompt();
            }
            case GAME_END -> resetLobby();
            default -> { }
        }
    }
    private void suspendMandatoryChoice(){
        if(pause()){mandatoryChoicePaused=true;emit("choice-paused",null);}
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
            if(officialProfile()&&p.powerRole()==RoleId.RUSTY_SWORD_KNIGHT&&death.causes().contains(DeathCause.PACK)){
                consumePower(p.id());
                seating.firstLeft(p.id(),packAttackers).ifPresent(target->rustDeadlines.putIfAbsent(target,night+1));
            }
            if(officialProfile()&&p.powerRole()==RoleId.ELDER
                    &&death.causes().stream().anyMatch(c -> c==DeathCause.PUBLIC_VOTE||c==DeathCause.POISON||c==DeathCause.HUNTER||c==DeathCause.BARBER)) {
                consumePower(p.id());
                participants.values().stream().filter(v -> v.activeCamp()==Camp.VILLAGE).forEach(Participant::suppressPowers);
                emit("village-powers-lost",null);
            }
            if(officialProfile()){
                if(p.role().isWolf()||p.role()==RoleId.WILD_CHILD||p.role()==RoleId.WOLF_DOG)bigBadPowerLost=true;
                if(p.powerRole()==RoleId.ANGEL&&night<=1&&death.causes().stream().anyMatch(c->c==DeathCause.PUBLIC_VOTE||c==DeathCause.PACK||c==DeathCause.POISON))angelWinners.add(p.id());
            }
            p.die();if(firstEliminated==null)firstEliminated=p.id();if(offices!=null)offices.recordDeath(p.id());disconnected.remove(p.id());if(votes!=null)votes.remove(p.id());
            if(housing!=null){
                housing.releaseOnDeath(p.id());housingOffers.remove(p.id());
                housingOffers.values().removeIf(offer->offer.bailiff().equals(p.id()));
                if(night>=2&&housing.farmerCaptainCandidates(night).isEmpty()&&!captainAbolished){
                    captainAbolished=true;mayor=null;pendingSuccessor=null;successions.clear();emit("captain-abolished",null);
                }
            }
            if(p.id().equals(packVictim))packVictim=null;
            if(concealingDeaths)concealedDeaths.add(new ConcealedDeath(p.id(),p.role(),death.cause()));
            else {
                announceDeath(p.id(),p.role(),death.cause());
                queueDeathReactions(p,death.cause());
            }
            for(UUID partner:p.lovers())if(alive(partner))enqueueDeath(partner,DeathCause.HEARTBREAK);
            for(var model:wildModels.entrySet())if(model.getValue().equals(p.id())){
                Participant child=participants.get(model.getKey());
                if(child!=null&&child.alive()&&child.powerRole()==RoleId.WILD_CHILD&&!child.wolfAligned()){
                    child.joinWolves();consumePower(child.id());note("wild-child-converted",child.id());announcePack();
                }
            }
        }
    }
    private void queueDeathReactions(Participant p,DeathCause cause){
        if(p.role()==RoleId.JESTER&&cause==DeathCause.PUBLIC_VOTE&&individualWinners.add(p.id()))emit("individual",null,"player",p.name(),"uuid",p.id().toString());
        if((officialProfile()?p.powerRole():p.role())==RoleId.HUNTER&&cause!=DeathCause.ABANDON&&hunterTriggered.add(p.id()))hunters.addLast(p.id());
        if(officialProfile()&&p.powerRole()==RoleId.SCAPEGOAT&&cause!=DeathCause.ABANDON)scapegoats.addLast(p.id());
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
            if(alive().isEmpty()||villageEnabled()&&housing.farmerCaptainCandidates(night).isEmpty())continue;
            pendingSuccessor=previous;pendingHunter=null;setPrompt(rules.duration("successor"));emit("successor-turn",previous,"seconds",Integer.toString(remainingSeconds));return;
        }
        pendingHunter=null;pendingSuccessor=null;
        if(!angelWinners.isEmpty()&&concealedDeaths.isEmpty()){
            finish(new GameResult(GameResult.Outcome.ANGEL,angelWinners,individualWinners));return;
        }
        if(continuation==Continuation.DAWN&&officialProfile()&&night==1)alive().stream().filter(p->p.role()==RoleId.ANGEL).forEach(p->p.replaceRole(RoleId.VILLAGER));
        if(continuation==Continuation.DAWN)announceBear();
        Optional<GameResult> outcome=concealedDeaths.isEmpty()
                ?new WinConditionEvaluator().evaluate(participants.values(),individualWinners,rules.ruleProfile())
                :Optional.empty();
        if(outcome.isPresent()){finish(outcome.get());return;}
        Continuation next=continuation;Snapshot original=suspended;suspended=null;continuation=null;
        if(next==Continuation.NEXT_NIGHT){controller.restore(GamePhase.DAY_VOTE);finishDay();}
        else if(next==Continuation.DAWN){controller.restore(GamePhase.DAWN);turn=null;remainingSeconds=rules.duration("dawn");phaseDuration=remainingSeconds;revision++;openSpiritDawn();phaseEvent();}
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
        List<Participant> bears=alive().stream().filter(p->p.powerRole()==RoleId.BEAR_TAMER).toList();
        boolean growl=bears.stream().anyMatch(bear->bear.wolfAligned()||seating.neighbors(bear.id(),living).stream()
                        .anyMatch(id->participants.get(id).wolfAligned()));
        bears.forEach(bear->consumePower(bear.id()));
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
                        ||turn==NightTurn.WHITE_WOLF&&alive().stream().filter(Participant::wolfAligned).count()<2
                        ||turn==NightTurn.WITCH&&nightActors().stream().noneMatch(this::hasWitchAction)){
                    nextNightTurn();
                }
            }
            case SERVANT_CHOICE -> {if(!alive(servantVictim)||!servantEligible(participants.get(pendingServant)))finishServantVerdict();}
            case VILLAGE_VERDICT -> {if(!alive(villageCondemned))finishVillageVerdict();}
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
                    finishDay();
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
        closeVillage();
        clearTransformationState();
        result=outcome;turn=null;votes=null;disconnected.clear();deathQueue.clear();hunters.clear();successions.clear();scapegoats.clear();pendingScapegoat=null;pendingHunter=null;pendingSuccessor=null;paused=null;suspended=null;
        enter(GamePhase.GAME_END,rules.duration("game-end"));emit("game-end",null,"result",outcome.outcome().name());
    }
    private void resetLobby(){
        spiritism=null;offices=null;eventDeck.clear();eventOffer=List.of();activeEvent=null;consultation=null;firstEliminated=null;talisman=null;
        closeVillage();housing=null;villageActions=null;firePowers.clear();
        participants.values().removeIf(p->!p.connected());participants.values().forEach(Participant::reset);
        turn=null;night=0;nightTurnIndex=-1;mayor=null;packVictim=null;whiteVictim=null;ravenTarget=null;result=null;
        protectedPlayers.clear();savedPlayers.clear();poisonedPlayers.clear();acted.clear();individualWinners.clear();hunterTriggered.clear();lastProtection.clear();lastProtectionNight.clear();
        auditTrail.clear();nightClues.clear();chronicle.clear();closedBallots.clear();councilEvent=CouncilEvent.NONE;random.setSeed(seed);
        reprieveGranted=false;reprieved=null;ravenDefied=false;
        scapegoats.clear();pendingScapegoat=null;restrictedElectorate=Set.of();restrictedDay=-1;captainAbolished=false;verdictRunoff=false;
        seating=null;packAttackers=Set.of();rustDeadlines.clear();concealedDeaths.clear();concealingDeaths=false;
        clearTransformationState();puppetRevealed.clear();
        enter(participants.isEmpty()?GamePhase.IDLE:GamePhase.LOBBY,0);emit("return-lobby",null);
    }
    private void closeVillage(){
        if(villageActions!=null){villageActions.finishVerdictBeforeReveal();villageActions.closeWindow();}
        housingOffers.clear();teacherExcluded.clear();teachersActed.clear();villageCondemned=null;pardonRequested=false;
        finalVerdictBallots=Map.of();fireRetaliations.clear();pendingFireBuilding=null;
    }
    private void clearTransformationState(){
        thiefReserve.clear();actorReserve.clear();initialChoicePending.clear();infectionAttempts.clear();wildModels.clear();borrowedCards.clear();
        infectionSucceeded=false;pendingServant=null;servantVictim=null;mandatoryChoicePaused=false;
        bigBadVictim=null;colossusVictim=null;bigBadPowerLost=false;secondVotePending=false;
        monkeySpent.clear();monkeyInspected.clear();maskedVillageCards.clear();angelWinners.clear();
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
