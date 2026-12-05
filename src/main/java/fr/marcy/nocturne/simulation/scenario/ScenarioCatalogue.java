package fr.marcy.nocturne.simulation.scenario;

import fr.marcy.nocturne.game.ActionToken;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;

/** Deterministic scenarios run against the production rules engine. */
public final class ScenarioCatalogue {
    public enum Suite { ROLES, VICTORY, EXTREME }

    private static final GameRules RULES = new GameRules(Map.ofEntries(
            Map.entry("role-reveal", 3), Map.entry("night-transition", 3), Map.entry("dawn", 3), Map.entry("game-end", 3),
            Map.entry("cupid", 5), Map.entry("guard", 5), Map.entry("seer", 5), Map.entry("pack", 5),
            Map.entry("white-wolf", 5), Map.entry("witch", 5), Map.entry("raven", 5),
            Map.entry("mayor-election", 20), Map.entry("day-discussion", 30), Map.entry("day-vote", 20),
            Map.entry("tie-break", 5), Map.entry("shoot", 5), Map.entry("successor", 5)), 6, 5);
    private static final RoleAssignmentService ASSIGNMENT = new RoleAssignmentService();
    private static final Map<RoleId, Integer> VILLAGE = Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5);
    private static final Map<RoleId, Integer> WHITE = Map.of(RoleId.WEREWOLF, 1, RoleId.WHITE_WOLF, 1, RoleId.VILLAGER, 4);
    private static final List<Scenario> SCENARIOS = List.of(
            scenario("attribution", "Attribution des dix rôles", "Vérifie la composition et la confidentialité des révélations.",
                    Suite.ROLES, ASSIGNMENT.preset(20), ScenarioCatalogue::assignment),
            scenario("voyante", "Vision privée", "Vérifie la cible, le destinataire et l’usage unique par nuit.",
                    Suite.ROLES, ASSIGNMENT.preset(8), ScenarioCatalogue::inspection),
            scenario("salvateur", "Protection du Salvateur", "Protège une victime et refuse la même cible deux nuits de suite.",
                    Suite.ROLES, ASSIGNMENT.preset(6), ScenarioCatalogue::protection),
            scenario("sorciere", "Potions de la Sorcière", "Utilise les deux potions et vérifie leurs limites.",
                    Suite.ROLES, ASSIGNMENT.preset(8), ScenarioCatalogue::potions),
            scenario("cupidon-chasseur", "Cupidon et Chasseur", "Déclenche la mort en cascade et le dernier tir.",
                    Suite.ROLES, ASSIGNMENT.preset(12), ScenarioCatalogue::hunterCascade),
            scenario("corbeau", "Marque du Corbeau", "Applique deux voix au vote du jour et vérifie leur disparition.",
                    Suite.ROLES, ASSIGNMENT.preset(16), ScenarioCatalogue::raven),
            scenario("loup-blanc", "Tour du Loup-Garou Blanc", "Vérifie l’alternance des nuits et les cibles autorisées.",
                    Suite.ROLES, WHITE, ScenarioCatalogue::whiteWolf),
            scenario("victoire-village", "Victoire du Village", "Élimine le dernier Loup-Garou par le vote public.",
                    Suite.VICTORY, VILLAGE, ScenarioCatalogue::villageVictory),
            scenario("victoire-loups", "Victoire de la meute", "Atteint la parité par une attaque et un vote public.",
                    Suite.VICTORY, Map.of(RoleId.WEREWOLF, 2, RoleId.VILLAGER, 4), ScenarioCatalogue::packVictory, Suite.ROLES),
            scenario("victoire-loup-blanc", "Victoire du Loup-Garou Blanc", "Le Loup-Garou Blanc survit seul après deux nuits.",
                    Suite.VICTORY, WHITE, ScenarioCatalogue::whiteVictory),
            scenario("victoire-amoureux", "Victoire des Amoureux", "Un couple de camps différents survit seul.",
                    Suite.VICTORY, Map.of(RoleId.WEREWOLF, 1, RoleId.CUPID, 1, RoleId.VILLAGER, 4), ScenarioCatalogue::loversVictory),
            scenario("victoire-bouffon", "Victoire individuelle du Bouffon", "Le vote public attribue une victoire individuelle qui survit à la fin collective.",
                    Suite.VICTORY, Map.of(RoleId.WEREWOLF, 1, RoleId.JESTER, 1, RoleId.VILLAGER, 4), ScenarioCatalogue::jesterVictory, Suite.ROLES),
            scenario("match-nul", "Match nul", "Le Loup-Garou Blanc et un Loup-Garou liés survivent seuls.",
                    Suite.VICTORY, Map.of(RoleId.WEREWOLF, 1, RoleId.WHITE_WOLF, 1, RoleId.CUPID, 1, RoleId.VILLAGER, 3), ScenarioCatalogue::draw),
            scenario("egalites", "Égalités et départage", "Teste un second tour reproductible et le départage du Capitaine.",
                    Suite.EXTREME, ASSIGNMENT.preset(8), ScenarioCatalogue::ties),
            scenario("effets-simultanes", "Protection, vie et poison", "Résout plusieurs effets sur la même victime à l’aube.",
                    Suite.EXTREME, Map.of(RoleId.WEREWOLF, 1, RoleId.GUARD, 1, RoleId.WITCH, 1, RoleId.JESTER, 1, RoleId.VILLAGER, 2),
                    ScenarioCatalogue::conflictingEffects),
            scenario("erreurs-nettoyage", "Actions invalides et nettoyage", "Refuse une composition invalide, des actions périmées et restaure le lobby.",
                    Suite.EXTREME, ASSIGNMENT.preset(8), ScenarioCatalogue::errorsAndCleanup));

    private ScenarioCatalogue() {}

    public static List<Scenario> scenarios() { return SCENARIOS; }
    public static List<Scenario> forSuite(Suite suite) { return SCENARIOS.stream().filter(s -> s.suites.contains(suite)).toList(); }
    public static Optional<Scenario> byId(String id) { return SCENARIOS.stream().filter(s -> s.id().equals(id)).findFirst(); }

    private static Scenario scenario(String id, String name, String description, Suite suite,
                                     Map<RoleId, Integer> roles, Consumer<ScenarioExecution> script, Suite... otherSuites) {
        var suites = EnumSet.of(suite);
        Collections.addAll(suites, otherSuites);
        return new Scenario(id, name, description, suite, suites, roles, script);
    }

    public static final class Scenario {
        private final String id;
        private final String name;
        private final String description;
        private final Suite suite;
        private final Set<Suite> suites;
        private final Map<RoleId, Integer> roles;
        private final Consumer<ScenarioExecution> script;

        private Scenario(String id, String name, String description, Suite suite, Set<Suite> suites, Map<RoleId, Integer> roles,
                         Consumer<ScenarioExecution> script) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.suite = suite;
            this.suites = Set.copyOf(suites);
            this.roles = Map.copyOf(roles);
            this.script = script;
        }

        public String id() { return id; }
        public String name() { return name; }
        public String description() { return description; }
        public Suite suite() { return suite; }

        public Result execute(long seed) {
            Map<String, Integer> composition = new TreeMap<>();
            roles.forEach((role, quantity) -> composition.put(role.name(), quantity));
            Map<String, Object> config = new LinkedHashMap<>();
            config.put("participants", roles.values().stream().mapToInt(Integer::intValue).sum());
            config.put("roles", Map.copyOf(composition));
            config.put("timers", RULES.timers());
            config.put("minimum-players", RULES.minimumPlayers());
            config.put("reconnect-grace-seconds", RULES.reconnectGraceSeconds());
            ScenarioExecution run = new ScenarioExecution(RULES, seed, roles);
            try {
                run.joinBots();
                script.accept(run);
                return new Result(true, config, run.actions, run.assertions, List.of(), run.outcome());
            } catch (RuntimeException | AssertionError error) {
                run.collectEvents();
                String details = error.getClass().getSimpleName() + " — " + error.getMessage();
                if (error.getStackTrace().length != 0) details += " (" + error.getStackTrace()[0] + ")";
                return new Result(false, config, run.actions, run.assertions, List.of(details), run.position());
            }
        }
    }

    public record Result(boolean passed, Map<String, Object> configuration, List<String> actions,
                         List<String> assertions, List<String> errors, String outcome) {
        public Result {
            configuration = Map.copyOf(configuration);
            actions = List.copyOf(actions);
            assertions = List.copyOf(assertions);
            errors = List.copyOf(errors);
        }
    }

    private static void assignment(ScenarioExecution run) {
        run.start();
        for (RoleId role : new RoleRegistry().all().stream().map(definition -> definition.id()).toList()) {
            run.check(run.players(role).size() == run.roles.getOrDefault(role, 0), "Quantité attribuée conforme pour " + role + ".");
        }
        var revelations = run.events("role");
        run.check(revelations.size() == run.game.participants().size() && revelations.stream().allMatch(event ->
                event.recipient() != null && run.game.participants().get(event.recipient()).role().name().equals(event.values().get("role"))),
                "Chaque révélation correspond au rôle de son destinataire et reste privée.");
        var pack = run.events("pack");
        run.check(pack.size() == run.game.participants().values().stream().filter(p -> p.role().isWolf()).count()
                && pack.stream().allMatch(event -> event.recipient() != null && run.game.participants().get(event.recipient()).role().isWolf()),
                "La liste de la meute est réservée aux loups.");
    }

    private static void inspection(ScenarioExecution run) {
        run.start();
        run.turn(1, NightTurn.SEER);
        UUID seer = run.player(RoleId.SEER), wolf = run.player(RoleId.WEREWOLF), villager = run.player(RoleId.VILLAGER);
        run.reject(villager, ActionType.INSPECT, wolf);
        run.reject(seer, ActionType.INSPECT, seer);
        ActionToken token = run.game.token();
        run.submit(seer, ActionType.INSPECT, wolf);
        run.reject(token, seer, ActionType.INSPECT, villager);
        var visions = run.events("inspect");
        run.check(visions.size() == 1 && seer.equals(visions.getFirst().recipient())
                && RoleId.WEREWOLF.name().equals(visions.getFirst().values().get("role")), "La Voyante seule reçoit le rôle exact.");
    }

    private static void protection(ScenarioExecution run) {
        run.start();
        UUID guard = run.player(RoleId.GUARD);
        run.turn(1, NightTurn.GUARD);
        run.submit(guard, ActionType.PROTECT, guard);
        run.pack(1, guard);
        run.phase(GamePhase.DAWN);
        run.check(run.alive(guard), "La protection empêche l’attaque de la meute.");
        run.turn(2, NightTurn.GUARD);
        run.reject(guard, ActionType.PROTECT, guard);
        run.submit(guard, ActionType.PROTECT, run.player(RoleId.VILLAGER));
    }

    private static void potions(ScenarioExecution run) {
        run.start();
        UUID victim = run.player(RoleId.VILLAGER), witch = run.player(RoleId.WITCH), wolf = run.player(RoleId.WEREWOLF);
        run.pack(1, victim);
        run.turn(1, NightTurn.WITCH);
        run.submit(witch, ActionType.HEAL);
        run.reject(witch, ActionType.HEAL);
        run.submit(witch, ActionType.POISON, wolf);
        run.reject(witch, ActionType.POISON, wolf);
        run.phase(GamePhase.DAWN);
        run.check(run.alive(victim) && !run.alive(wolf), "Le soin annule l’attaque et le poison élimine sa propre cible.");
        Participant player = run.game.participants().get(witch);
        run.check(!player.lifePotion() && !player.deathPotion(), "Les deux potions sont consommées.");
    }

    private static void hunterCascade(ScenarioExecution run) {
        run.start();
        UUID cupid = run.player(RoleId.CUPID), hunter = run.player(RoleId.HUNTER), victim = run.player(RoleId.VILLAGER);
        UUID wolf = run.player(RoleId.WEREWOLF);
        run.turn(1, NightTurn.CUPID);
        run.reject(cupid, ActionType.CUPID, hunter, hunter);
        run.submit(cupid, ActionType.CUPID, hunter, victim);
        var links = run.events("lovers");
        run.check(links.size() == 2 && links.stream().allMatch(event -> event.recipient() != null && !event.values().containsKey("role")),
                "Les liens sont privés et n’exposent pas les rôles.");
        run.pack(1, victim);
        run.phase(GamePhase.DEATH_RESOLUTION);
        run.check(!run.alive(victim) && !run.alive(hunter) && run.game.result() == null, "La mort entraîne celle du partenaire avant tout verdict.");
        ActionToken token = run.game.token();
        run.submit(hunter, ActionType.SHOOT, wolf);
        run.reject(token, hunter, ActionType.SHOOT, run.players(RoleId.WEREWOLF).get(1));
        run.check(!run.alive(wolf) && run.events("death").size() == 3, "Le tir provoque une seule mort supplémentaire.");
    }

    private static void raven(ScenarioExecution run) {
        run.start();
        UUID raven = run.player(RoleId.RAVEN), target = run.player(RoleId.VILLAGER), wolf = run.player(RoleId.WEREWOLF);
        run.turn(1, NightTurn.RAVEN);
        run.reject(raven, ActionType.RAVEN, raven);
        run.submit(raven, ActionType.RAVEN, target);
        run.elect(raven);
        run.phase(GamePhase.DAY_VOTE);
        run.check(run.game.voteCounts().getOrDefault(target, 0) == 2, "La marque ajoute exactement deux voix.");
        run.execute(wolf);
        run.phase(GamePhase.DAY_VOTE);
        run.check(run.game.night() == 2 && run.game.voteCounts().getOrDefault(target, 0) == 0, "La marque disparaît au vote suivant.");
    }

    private static void whiteWolf(ScenarioExecution run) {
        run.start();
        UUID white = run.player(RoleId.WHITE_WOLF), wolf = run.player(RoleId.WEREWOLF), villager = run.player(RoleId.VILLAGER);
        run.turn(1, NightTurn.PACK);
        run.reject(white, ActionType.WHITE_KILL, wolf);
        run.turn(2, NightTurn.WHITE_WOLF);
        run.reject(white, ActionType.WHITE_KILL, white);
        run.reject(white, ActionType.WHITE_KILL, villager);
        run.submit(white, ActionType.WHITE_KILL, wolf);
        run.check(!run.alive(wolf), "Le loup visé par le pouvoir meurt à l’aube.");
    }

    private static void villageVictory(ScenarioExecution run) {
        run.start();
        run.elect(run.player(RoleId.VILLAGER));
        run.execute(run.player(RoleId.WEREWOLF));
        run.outcome(GameResult.Outcome.VILLAGE);
        run.check(run.game.result().winners().equals(Set.copyOf(run.players(RoleId.VILLAGER))), "Le résultat désigne les cinq Villageois.");
    }

    private static void packVictory(ScenarioExecution run) {
        run.start();
        var villagers = run.players(RoleId.VILLAGER);
        var wolves = run.players(RoleId.WEREWOLF);
        run.turn(1, NightTurn.PACK);
        run.reject(wolves.getFirst(), ActionType.PACK_VOTE, wolves.getLast());
        run.reject(villagers.getLast(), ActionType.PACK_VOTE, villagers.getFirst());
        run.pack(1, villagers.get(0));
        var selections = run.events("selection");
        run.check(selections.size() == wolves.size() * wolves.size() && wolves.stream().allMatch(wolf -> selections.stream()
                .anyMatch(event -> wolf.equals(event.recipient()))),
                "Les sélections de la meute sont partagées entre tous les membres de la meute.");
        run.elect(run.player(RoleId.WEREWOLF));
        run.execute(villagers.get(1));
        run.outcome(GameResult.Outcome.WOLVES);
        run.check(run.game.result().winners().equals(Set.copyOf(run.players(RoleId.WEREWOLF))), "Les deux loups remportent la partie à parité.");
    }

    private static void whiteVictory(ScenarioExecution run) {
        run.start();
        var villagers = run.players(RoleId.VILLAGER);
        UUID white = run.player(RoleId.WHITE_WOLF), wolf = run.player(RoleId.WEREWOLF);
        run.pack(1, villagers.get(0));
        run.elect(white);
        run.execute(villagers.get(1));
        run.pack(2, villagers.get(2));
        run.turn(2, NightTurn.WHITE_WOLF);
        run.submit(white, ActionType.WHITE_KILL, wolf);
        run.check(!run.alive(wolf) && !run.alive(villagers.get(2)) && run.game.result() == null,
                "Les deux attaques sont résolues avant le verdict et le Loup-Garou Blanc n’est pas seul.");
        run.execute(villagers.get(3));
        run.outcome(GameResult.Outcome.WHITE_WOLF);
        run.check(run.game.result().winners().equals(Set.of(white)), "Le Loup-Garou Blanc est l’unique gagnant.");
    }

    private static void loversVictory(ScenarioExecution run) {
        run.start();
        var villagers = run.players(RoleId.VILLAGER);
        UUID cupid = run.player(RoleId.CUPID), wolf = run.player(RoleId.WEREWOLF), lover = villagers.get(0);
        run.turn(1, NightTurn.CUPID);
        run.submit(cupid, ActionType.CUPID, wolf, lover);
        run.pack(1, villagers.get(1));
        run.elect(lover);
        run.execute(villagers.get(2));
        run.pack(2, villagers.get(3));
        run.execute(cupid);
        run.outcome(GameResult.Outcome.LOVERS);
        run.check(run.game.result().winners().equals(Set.of(wolf, lover)), "Les deux partenaires de camps différents gagnent ensemble.");
    }

    private static void jesterVictory(ScenarioExecution run) {
        run.start();
        UUID jester = run.player(RoleId.JESTER);
        run.elect(run.player(RoleId.VILLAGER));
        run.execute(jester);
        run.check(run.game.individualWinners().equals(Set.of(jester)) && run.game.result() == null,
                "La victoire du Bouffon est individuelle et la partie continue.");
        run.execute(run.player(RoleId.WEREWOLF));
        run.outcome(GameResult.Outcome.VILLAGE);
        run.check(run.game.result().individualWinners().equals(Set.of(jester)), "Le résultat collectif conserve la victoire individuelle.");
    }

    private static void draw(ScenarioExecution run) {
        run.start();
        var villagers = run.players(RoleId.VILLAGER);
        UUID white = run.player(RoleId.WHITE_WOLF), wolf = run.player(RoleId.WEREWOLF), cupid = run.player(RoleId.CUPID);
        run.turn(1, NightTurn.CUPID);
        run.submit(cupid, ActionType.CUPID, white, wolf);
        run.pack(1, villagers.get(0));
        run.elect(white);
        run.execute(villagers.get(1));
        run.pack(2, villagers.get(2));
        run.execute(cupid);
        run.outcome(GameResult.Outcome.DRAW);
        run.check(run.game.result().winners().isEmpty(), "Aucun camp ne reçoit de victoire dans cette impasse.");
    }

    private static void ties(ScenarioExecution run) {
        run.start();
        List<UUID> players = run.game.alive().stream().map(Participant::id).toList();
        UUID a = players.get(0), b = players.get(1), c = players.get(2);
        run.phase(GamePhase.MAYOR_ELECTION);
        splitVotes(run, players, a, b);
        run.phase(GamePhase.TIE_BREAK);
        run.reject(a, ActionType.VOTE, c);
        splitVotes(run, players, a, b);
        run.phase(GamePhase.DAY_DISCUSSION);
        UUID captain = run.game.mayor();
        run.check(Set.of(a, b).contains(captain) && run.game.auditTrail().stream().anyMatch(e -> e.seed() == run.game.seed()),
                "Le second tour à égalité élit un des finalistes avec un tirage auditable.");
        run.phase(GamePhase.DAY_VOTE);
        UUID wolf = run.player(RoleId.WEREWOLF), villager = run.player(RoleId.VILLAGER);
        splitVotes(run, players, wolf, villager);
        run.check(run.game.voteCounts().get(wolf) == 4 && run.game.voteCounts().get(villager) == 4,
                "Le Capitaine dispose d’une seule voix au scrutin ordinaire.");
        run.phase(GamePhase.TIE_BREAK);
        run.reject(players.stream().filter(id -> !id.equals(captain)).findFirst().orElseThrow(), ActionType.VOTE, wolf);
        run.submit(captain, ActionType.VOTE, wolf);
        run.check(!run.alive(wolf) && run.alive(villager), "Le Capitaine tranche seul le vote public.");
    }

    private static void splitVotes(ScenarioExecution run, List<UUID> players, UUID first, UUID second) {
        for (int i = 0; i < players.size(); i++) run.submit(players.get(i), ActionType.VOTE, i < players.size() / 2 ? first : second);
    }

    private static void conflictingEffects(ScenarioExecution run) {
        run.start();
        UUID victim = run.player(RoleId.JESTER), witch = run.player(RoleId.WITCH), guard = run.player(RoleId.GUARD);
        run.turn(1, NightTurn.GUARD);
        run.submit(guard, ActionType.PROTECT, victim);
        run.pack(1, victim);
        run.turn(1, NightTurn.WITCH);
        run.submit(witch, ActionType.HEAL);
        run.submit(witch, ActionType.POISON, victim);
        run.phase(GamePhase.DAWN);
        var deaths = run.events("death");
        run.check(deaths.size() == 1 && victim.toString().equals(deaths.getFirst().values().get("uuid"))
                && "POISON".equals(deaths.getFirst().values().get("cause")), "Le poison l’emporte sur les deux protections et ne compte qu’une mort.");
        run.check(run.game.individualWinners().isEmpty(), "Le Bouffon empoisonné ne reçoit pas de victoire individuelle.");
    }

    private static void errorsAndCleanup(ScenarioExecution run) {
        run.actions.add("Tentative de lancement avec huit Villageois et aucun loup.");
        try {
            run.game.start(Map.of(RoleId.VILLAGER, 8));
            run.check(false, "Le lancement sans loup doit être refusé.");
        } catch (IllegalArgumentException expected) {
            run.actions.add(expected.getMessage());
            run.check(run.game.phase() == GamePhase.LOBBY && run.game.alive().stream().allMatch(p -> p.role() == null),
                    "Le lancement invalide conserve le lobby intact.");
        }
        run.start();
        run.turn(1, NightTurn.SEER);
        UUID seer = run.player(RoleId.SEER), target = run.player(RoleId.VILLAGER);
        ActionToken token = run.game.token();
        ActionToken foreign = new ActionToken(new UUID(0, 0), token.revision());
        run.reject(foreign, seer, ActionType.INSPECT, target);
        int remaining = run.game.remainingSeconds();
        run.actions.add("Pause puis cinq secondes simulées.");
        run.check(run.game.pause(), "La pause est acceptée dans un tour actif.");
        for (int i = 0; i < 5; i++) run.tick();
        run.check(run.game.remainingSeconds() == remaining, "La pause suspend le compteur.");
        run.reject(token, seer, ActionType.INSPECT, target);
        run.actions.add("Reprise de la partie.");
        run.check(run.game.resume() && run.game.remainingSeconds() == remaining, "La reprise restaure le temps restant.");
        run.reject(token, seer, ActionType.INSPECT, target);
        run.submit(seer, ActionType.INSPECT, target);
        run.stop();
        run.outcome(GameResult.Outcome.FORCED);
        run.reject(token, seer, ActionType.INSPECT, target);
        run.phase(GamePhase.LOBBY);
        run.check(run.game.result() == null && run.game.night() == 0 && run.game.mayor() == null && run.game.voteCounts().isEmpty()
                && run.game.alive().stream().allMatch(p -> p.role() == null && !p.ready()), "Le lobby revient sans résultat, rôle, vote ni Capitaine.");
    }
}
