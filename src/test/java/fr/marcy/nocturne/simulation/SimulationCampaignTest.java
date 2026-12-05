package fr.marcy.nocturne.simulation;

import fr.marcy.nocturne.game.ActionToken;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GameEvent;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.game.NightTurn;
import fr.marcy.nocturne.game.win.GameResult;
import fr.marcy.nocturne.player.Participant;
import fr.marcy.nocturne.role.Camp;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.role.RoleId;
import fr.marcy.nocturne.role.RoleRegistry;
import fr.marcy.nocturne.simulation.engine.SimulationRun;
import fr.marcy.nocturne.simulation.preset.SimulationPreset;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Campagnes approfondies de tests automatisés (1 000 parties et stress test de 10 000 parties)
 * exploitant le simulateur de jeu et les politiques de bots de Nocturne.
 */
public class SimulationCampaignTest {

    private static final RoleAssignmentService ASSIGNMENT = new RoleAssignmentService();
    private static final Set<String> SECRET_EVENTS = Set.of(
            "role", "inspect", "lovers", "witch-victim", "potion-life", "potion-death", "hunter-turn", "successor-turn"
    );
    private static final Set<String> PACK_VOTE_EVENTS = Set.of(
            "selection", "pack-changed", "pack-cancelled", "pack-abstained"
    );

    public record Anomaly(
            int gameIndex,
            long seed,
            int playerCount,
            BotBehavior behavior,
            Map<RoleId, Integer> composition,
            String phase,
            String error,
            String suspectedComponent
    ) {}

    /**
     * Test 1 : Campagne massive de 1 000 parties simulées de 6 à 24 joueurs
     * avec différentes compositions et comportements.
     */
    @Test
    @DisplayName("Campagne de 1 000 parties simulées multi-formats (6 à 24 joueurs)")
    void testCampaignThousandGames() {
        int totalGames = 1000;
        int[] playerSizes = {6, 8, 10, 12, 14, 16, 18, 20, 22, 24};
        BotBehavior[] behaviors = {BotBehavior.RANDOM, BotBehavior.STANDARD, BotBehavior.STRATEGIC, BotBehavior.SCRIPTED};
        GameRules rules = SimulationPreset.minimalRules();

        Queue<Anomaly> anomalies = new ConcurrentLinkedQueue<>();
        AtomicInteger completedCount = new AtomicInteger(0);

        IntStream.range(0, totalGames).parallel().forEach(i -> {
            long seed = 100000L + i * 31L;
            int size = playerSizes[i % playerSizes.length];
            BotBehavior behavior = behaviors[(i / playerSizes.length) % behaviors.length];
            Map<RoleId, Integer> counts = ASSIGNMENT.preset(size);

            if (simulateAndVerify(i, seed, size, behavior, counts, rules, anomalies)) {
                completedCount.incrementAndGet();
            }
        });

        assertTrue(anomalies.isEmpty(), () -> "Des anomalies ont été détectées (" + anomalies.size() + ") : " + anomalies);
        assertEquals(totalGames, completedCount.get(), "Les 1 000 parties doivent toutes être simulées.");
    }

    /**
     * Test 1b : Stress test reproductible de 10 000 parties simulées en parallèle
     * couvrant tous les formats (6 à 24 joueurs), compositions équilibrées et aléatoires
     * (incluant Cupidon, Loup Blanc, Bouffon, Sorcière, Chasseur, Salvateur, Corbeau)
     * et les 4 politiques BotBehavior.
     */
    @Test
    @DisplayName("Stress test : 10 000 parties simulées (6 à 24 joueurs, équilibrées et aléatoires, 4 politiques)")
    void testStressTenThousandGames() {
        int totalGames = 10_000;
        BotBehavior[] behaviors = BotBehavior.values();
        GameRules rules = SimulationPreset.minimalRules();

        Queue<Anomaly> anomalies = new ConcurrentLinkedQueue<>();
        AtomicInteger completedCount = new AtomicInteger(0);
        Set<RoleId> coveredRoles = ConcurrentHashMap.newKeySet();

        IntStream.range(0, totalGames).parallel().forEach(i -> {
            long seed = 500_000L + i * 97L;
            int size = 6 + (i % 19); // Tous les formats de 6 à 24 joueurs inclus
            BotBehavior behavior = behaviors[(i / 19) % behaviors.length];
            SimulationPreset.Composition composition = ((i / (19 * behaviors.length)) % 2 == 0)
                    ? SimulationPreset.Composition.RANDOM
                    : SimulationPreset.Composition.BALANCED;

            Map<RoleId, Integer> counts = composition == SimulationPreset.Composition.BALANCED
                    ? ASSIGNMENT.preset(size)
                    : SimulationPreset.builder()
                            .name("Stress")
                            .participants(size)
                            .rules(rules)
                            .behavior(behavior)
                            .composition(SimulationPreset.Composition.RANDOM)
                            .build()
                            .roleCounts(seed);

            counts.forEach((role, qty) -> {
                if (qty != null && qty > 0) coveredRoles.add(role);
            });

            if (simulateAndVerify(i, seed, size, behavior, counts, rules, anomalies)) {
                completedCount.incrementAndGet();
            }
        });

        assertTrue(anomalies.isEmpty(), () -> "Des anomalies ont été détectées sur 10 000 parties (" + anomalies.size() + ") : "
                + anomalies.stream().limit(10).toList());
        assertEquals(totalGames, completedCount.get(), "Les 10 000 parties doivent toutes se terminer sans blocage ni exception.");
        Set<RoleId> classicRoles = new RoleRegistry().all().stream().map(role -> role.id()).collect(Collectors.toSet());
        assertEquals(classicRoles, coveredRoles,
                "Tous les rôles (Cupidon, Loup Blanc, Bouffon, Sorcière, Chasseur, Salvateur, Corbeau, Voyante, Loup, Villageois) doivent être exercés.");
    }

    private static boolean simulateAndVerify(
            int gameIndex,
            long seed,
            int size,
            BotBehavior behavior,
            Map<RoleId, Integer> counts,
            GameRules rules,
            Queue<Anomaly> anomalies
    ) {
        try {
            SimulationRun run = new SimulationRun(rules, seed, counts, null, null, behavior);

            int maxSteps = 600;
            int step = 0;
            while (step < maxSteps && !run.finished()) {
                boolean advanced = run.step();
                if (!advanced && !run.finished()) {
                    run.advance(1);
                }
                step++;
            }

            if (!run.finished()) {
                anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts,
                        run.session().phase().name(),
                        "Partie non terminée après " + maxSteps + " étapes (blocage de phase)",
                        "PhaseController / GameSession"));
                return false;
            }

            GameSession session = run.session();
            GameResult result = session.result();
            if (result == null) {
                anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts,
                        session.phase().name(),
                        "Le résultat de fin de partie est nul.",
                        "GameSession"));
                return false;
            }

            Map<UUID, Participant> all = session.participants();
            List<Participant> alive = session.alive();

            // 0. Cohérence de la mort en cascade des Amoureux (chagrin d'amour)
            for (Participant p : all.values()) {
                if (p.lover() != null) {
                    Participant partner = all.get(p.lover());
                    if (partner == null || !Objects.equals(partner.lover(), p.id()) || p.alive() != partner.alive()) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Incohérence d'état entre partenaires amoureux : " + p.name(),
                                "GameSession.drainDeaths"));
                    }
                }
            }

            // 1. Vérification stricte de la condition de victoire et des invariants B2
            long livingWolves = alive.stream().filter(p -> p.role().isWolf()).count();
            long livingWhite = alive.stream().filter(p -> p.role() == RoleId.WHITE_WOLF).count();
            long livingLoyalWolves = alive.stream().filter(p -> isLoyalWolf(p, all)).count();
            long livingLoyalVillagers = alive.stream().filter(p -> isLoyalVillager(p, all)).count();
            boolean hasLivingCrossCampLovers = alive.stream().anyMatch(a -> isLivingCrossCampLover(a, all));

            switch (result.outcome()) {
                case WHITE_WOLF -> {
                    if (alive.size() != 1 || alive.getFirst().role() != RoleId.WHITE_WOLF) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Victoire WHITE_WOLF alors que le Loup Blanc n'est pas l'unique survivant. Vivants : " + alive.size(),
                                "WinConditionEvaluator"));
                    } else if (!result.winners().equals(Set.of(alive.getFirst().id()))) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Ensemble winners invalide pour WHITE_WOLF : " + result.winners(),
                                "WinConditionEvaluator"));
                    }
                }
                case VILLAGE -> {
                    Set<UUID> expectedVillage = all.values().stream()
                            .filter(p -> isLoyalVillager(p, all))
                            .map(Participant::id)
                            .collect(Collectors.toSet());
                    if (livingWolves > 0) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Victoire VILLAGE alors qu'il reste " + livingWolves + " loups vivants.",
                                "WinConditionEvaluator"));
                    }
                    if (hasLivingCrossCampLovers) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Victoire VILLAGE prononcée alors qu'un couple d'Amoureux de camps opposés est encore vivant.",
                                "WinConditionEvaluator"));
                    }
                    if (livingLoyalVillagers == 0) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Victoire VILLAGE alors qu'il y a 0 villageois loyal vivant.",
                                "WinConditionEvaluator"));
                    }
                    if (!result.winners().equals(expectedVillage)) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Ensemble winners invalide pour VILLAGE : obtenu=" + result.winners() + ", attendu=" + expectedVillage,
                                "WinConditionEvaluator"));
                    }
                }
                case WOLVES -> {
                    Set<UUID> expectedWolves = all.values().stream()
                            .filter(p -> isLoyalWolf(p, all))
                            .map(Participant::id)
                            .collect(Collectors.toSet());
                    if (livingWhite > 0) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Victoire WOLVES alors qu'un Loup Blanc est encore vivant.",
                                "WinConditionEvaluator"));
                    }
                    if (hasLivingCrossCampLovers) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Victoire WOLVES prononcée alors qu'un couple d'Amoureux de camps opposés est encore vivant.",
                                "WinConditionEvaluator"));
                    }
                    if (livingLoyalWolves == 0) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Victoire WOLVES prononcée sans aucun WEREWOLF loyal vivant.",
                                "WinConditionEvaluator"));
                    }
                    if (livingLoyalWolves < livingLoyalVillagers) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Victoire WOLVES sans la parité loyale (" + livingLoyalWolves + " loups loyaux vs " + livingLoyalVillagers + " villageois loyaux).",
                                "WinConditionEvaluator"));
                    }
                    if (!result.winners().equals(expectedWolves)) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Ensemble winners invalide pour WOLVES : obtenu=" + result.winners() + ", attendu=" + expectedWolves,
                                "WinConditionEvaluator"));
                    }
                }
                case LOVERS -> {
                    if (alive.size() != 2
                            || !Objects.equals(alive.get(0).lover(), alive.get(1).id())
                            || alive.get(0).role().camp() == alive.get(1).role().camp()
                            || !result.winners().equals(Set.of(alive.get(0).id(), alive.get(1).id()))) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Victoire LOVERS alors que les survivants ou winners ne correspondent pas exactement au couple mixte.",
                                "WinConditionEvaluator"));
                    }
                }
                case DRAW -> {
                    if (!result.winners().isEmpty()) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Match nul prononcé avec des winners non vides : " + result.winners(),
                                "WinConditionEvaluator"));
                    }
                    if (hasLivingCrossCampLovers) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Match nul prononcé alors qu'un couple d'Amoureux de camps opposés est encore vivant.",
                                "WinConditionEvaluator"));
                    }
                }
                case FORCED -> anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                        "Partie normale terminée par FORCED sans demande d'arrêt forcé.",
                        "GameSession"));
            }

            // 2. Vérification des victoires individuelles du Bouffon
            for (UUID jesterId : session.individualWinners()) {
                Participant j = all.get(jesterId);
                if (j == null || j.role() != RoleId.JESTER) {
                    anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                            "Victoire individuelle attribuée à un non-Bouffon : " + (j == null ? "null" : j.role()),
                            "GameSession.drainDeaths"));
                }
            }

            // 3. Vérification de la confidentialité des événements
            for (GameEvent ev : run.drainEvents()) {
                if (SECRET_EVENTS.contains(ev.key()) && ev.recipient() == null) {
                    anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                            "Fuite d'événement secret diffusé publiquement : " + ev.key(),
                            "GameSession.emit"));
                }
                if (PACK_VOTE_EVENTS.contains(ev.key())) {
                    Participant recipient = all.get(ev.recipient());
                    if (recipient == null || !recipient.role().isWolf()) {
                        anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, session.phase().name(),
                                "Fuite du vote de meute envoyé à un non-loup : " + (recipient == null ? "null" : recipient.role()),
                                "GameSession.packVote"));
                    }
                }
            }

            return true;
        } catch (Exception e) {
            anomalies.add(new Anomaly(gameIndex, seed, size, behavior, counts, "CRASH",
                    "Exception non gérée : " + e.getClass().getSimpleName() + " - " + e.getMessage(),
                    "Engine"));
            return false;
        }
    }

    private static boolean isLivingCrossCampLover(Participant participant, Map<UUID, Participant> all) {
        if (!participant.alive() || participant.lover() == null) return false;
        Participant partner = all.get(participant.lover());
        return partner != null && partner.alive() && participant.role().camp() != partner.role().camp();
    }

    private static boolean isLoyalWolf(Participant participant, Map<UUID, Participant> all) {
        if (participant.role() != RoleId.WEREWOLF) return false;
        if (participant.lover() == null) return true;
        Participant partner = all.get(participant.lover());
        return partner == null || partner.role() == RoleId.WEREWOLF;
    }

    private static boolean isLoyalVillager(Participant participant, Map<UUID, Participant> all) {
        if (participant.role().camp() != Camp.VILLAGE) return false;
        if (participant.lover() == null) return true;
        Participant partner = all.get(participant.lover());
        return partner == null || partner.role().camp() == Camp.VILLAGE;
    }

    /**
     * Test 2 : Vérification approfondie des déconnexions, reconnexions et abandons
     */
    @Test
    @DisplayName("Résilience : Déconnexions, reconnexions et expiration du délai de grâce")
    void testDisconnectionsAndAbandons() {
        GameRules rules = new GameRules(Map.of(
                "role-reveal", 3, "night-transition", 3, "dawn", 3,
                "seer", 5, "pack", 5, "day-discussion", 30, "day-vote", 20
        ), 6, 5); // grâce de 5 secondes

        GameSession session = new GameSession(rules, 777L);
        List<UUID> players = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            UUID id = UUID.randomUUID();
            players.add(id);
            session.join(id, "P" + i);
            session.ready(id, true);
        }

        session.start(Map.of(RoleId.WEREWOLF, 1, RoleId.SEER, 1, RoleId.VILLAGER, 4));

        UUID seer = session.participants().values().stream()
                .filter(p -> p.role() == RoleId.SEER).findFirst().orElseThrow().id();
        UUID wolf = session.participants().values().stream()
                .filter(p -> p.role() == RoleId.WEREWOLF).findFirst().orElseThrow().id();

        // 1. Déconnexion puis reconnexion avant expiration
        session.disconnect(seer);
        assertFalse(session.participants().get(seer).connected());
        assertTrue(session.participants().get(seer).alive());

        // Tick 3 fois (délai de grâce = 5)
        for (int i = 0; i < 3; i++) session.tick();
        assertTrue(session.participants().get(seer).alive(), "Le joueur ne doit pas mourir avant la fin du délai.");

        // Reconnexion
        assertTrue(session.join(seer, "P_Reconnected"));
        assertTrue(session.participants().get(seer).connected());

        // 2. Déconnexion d'un autre joueur jusqu'à expiration (abandon)
        UUID victim = players.stream().filter(id -> !id.equals(seer) && !id.equals(wolf)).findFirst().orElseThrow();
        session.disconnect(victim);

        // Ticks jusqu'à expiration de la grâce (5 secondes)
        for (int i = 0; i < 6; i++) session.tick();

        // Le joueur doit être mort par abandon
        assertFalse(session.participants().get(victim).alive(), "Le joueur ayant expiré sa grâce doit être marqué mort.");
    }

    /**
     * Test 3 : Rejet strict des actions non autorisées et hors phase
     */
    @Test
    @DisplayName("Sécurité : Rejet strict des actions hors phase ou non autorisées")
    void testUnauthorizedAndIllegalActionsRejected() {
        GameRules rules = new GameRules(Map.of(
                "role-reveal", 3, "night-transition", 3, "seer", 15, "pack", 15,
                "dawn", 3, "day-discussion", 30, "day-vote", 20
        ), 6, 60);
        GameSession session = new GameSession(rules, 999L);

        List<UUID> players = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            UUID id = UUID.randomUUID();
            players.add(id);
            session.join(id, "J" + i);
            session.ready(id, true);
        }

        session.start(Map.of(RoleId.WEREWOLF, 1, RoleId.SEER, 1, RoleId.VILLAGER, 4));

        UUID seer = session.participants().values().stream().filter(p -> p.role() == RoleId.SEER).findFirst().orElseThrow().id();
        UUID villager = session.participants().values().stream().filter(p -> p.role() == RoleId.VILLAGER).findFirst().orElseThrow().id();

        // En phase ROLE_REVEAL : aucune action n'est autorisée
        ActionToken token = session.token();
        assertFalse(session.submit(villager, ActionType.VOTE, List.of(seer), token),
                "Le vote ne doit pas être accepté pendant ROLE_REVEAL.");
        assertFalse(session.submit(seer, ActionType.INSPECT, List.of(villager), token),
                "L'inspection ne doit pas être acceptée pendant ROLE_REVEAL.");

        // Avancer jusqu'au tour de la Voyante
        while (session.turn() != NightTurn.SEER) {
            session.tick();
        }

        token = session.token();
        // Cible invalide : la voyante ne peut pas s'inspecter elle-même
        assertFalse(session.submit(seer, ActionType.INSPECT, List.of(seer), token),
                "La voyante ne peut pas s'inspecter elle-même.");

        // Action non autorisée pour un villageois pendant le tour de la voyante
        assertFalse(session.submit(villager, ActionType.INSPECT, List.of(seer), token),
                "Un villageois ne peut pas inspecter.");
        assertFalse(session.submit(villager, ActionType.VOTE, List.of(seer), token),
                "Le vote n'est pas permis la nuit.");

        // Mauvais ActionToken (jeton périmé ou forgé)
        ActionToken fakeToken = new ActionToken(UUID.randomUUID(), 0);
        assertFalse(session.submit(seer, ActionType.INSPECT, List.of(villager), fakeToken),
                "Un jeton de session invalide doit être rejeté.");
    }

    /**
     * Test 4 : Réinitialisation propre et non-contamination entre parties consécutives
     */
    @Test
    @DisplayName("Isolation : Aucun état résiduel ne subsiste après retour au lobby")
    void testNoStateLeakageBetweenSuccessiveGames() {
        GameRules rules = SimulationPreset.minimalRules();
        GameSession session = new GameSession(rules, 1234L);

        List<UUID> players = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            UUID id = UUID.randomUUID();
            players.add(id);
            session.join(id, "P" + i);
            session.ready(id, true);
        }

        // Partie 1 : Lancement puis interruption propre
        session.start(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5));
        UUID wolf = session.participants().values().stream()
                .filter(p -> p.role() == RoleId.WEREWOLF).findFirst().orElseThrow().id();
        assertNotNull(wolf);

        session.stop();
        assertEquals(GamePhase.GAME_END, session.phase());

        // Attendre la fin du timer GAME_END pour retourner au lobby
        for (int i = 0; i < rules.duration("game-end"); i++) {
            session.tick();
        }

        // Vérifier l'état du lobby restauré
        assertEquals(GamePhase.LOBBY, session.phase(), "La session doit être retournée en LOBBY.");
        assertNull(session.result(), "Le résultat de la partie précédente doit être effacé.");
        assertNull(session.turn(), "Le tour de nuit doit être nul.");
        assertEquals(0, session.night(), "Le compteur de nuit doit être à 0.");
        assertNull(session.mayor(), "Le Capitaine doit être effacé.");
        assertNull(session.wolfVictim(), "La victime de la meute doit être effacée.");
        assertTrue(session.individualWinners().isEmpty(), "Les gagnants individuels doivent être effacés.");

        // Vérifier les participants réinitialisés
        for (Participant p : session.participants().values()) {
            assertNull(p.role(), "Les rôles secrets doivent être effacés.");
            assertTrue(p.alive(), "Tous les joueurs doivent redevenir vivants au lobby.");
            assertFalse(p.ready(), "L'état prêt doit être réinitialisé.");
            assertNull(p.lover(), "Les liens amoureux doivent être dissous.");
            assertEquals(0, p.votesCast(), "Les compteurs de votes doivent être à zéro.");
            assertTrue(p.lifePotion(), "La potion de vie doit être rechargée.");
            assertTrue(p.deathPotion(), "La potion de mort doit être rechargée.");
        }
    }

    /**
     * Test 5 : Cas particuliers d'égalités et départages du Capitaine
     */
    @Test
    @DisplayName("Scrutin : Égalités, second tour et départage du Capitaine")
    void testVoteTieBreakAndRunoff() {
        GameRules rules = new GameRules(Map.of(
                "role-reveal", 3, "night-transition", 3, "dawn", 3,
                "mayor-election", 20, "day-discussion", 30, "day-vote", 20, "tie-break", 10
        ), 6, 60);
        GameSession session = new GameSession(rules, 456L);

        List<UUID> players = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            UUID id = UUID.randomUUID();
            players.add(id);
            session.join(id, "V" + i);
            session.ready(id, true);
        }

        session.start(Map.of(RoleId.WEREWOLF, 1, RoleId.VILLAGER, 5));

        // Avancer jusqu'au vote du jour
        while (session.phase() != GamePhase.DAY_VOTE) {
            session.tick();
        }

        UUID mayor = session.mayor();
        assertNotNull(mayor, "Un Capitaine a été élu lors de l'aube.");

        UUID p0 = players.get(0);
        UUID p1 = players.get(1);
        UUID candidateA = players.get(2);
        UUID candidateB = players.get(3);

        ActionToken token = session.token();

        // 1 vote pour candidateA, 1 vote pour candidateB (égalité parfaite)
        session.submit(p0, ActionType.VOTE, List.of(candidateA), token);
        session.submit(p1, ActionType.VOTE, List.of(candidateB), token);

        // Faire expirer le vote du jour (20 secondes)
        for (int i = 0; i < 20; i++) session.tick();

        // Avec un Capitaine vivant, l'égalité déclenche la phase TIE_BREAK
        assertEquals(GamePhase.TIE_BREAK, session.phase(),
                "Une égalité avec un Capitaine vivant doit mener à la phase TIE_BREAK.");

        // Seul le Capitaine a le droit de voter au départage
        assertTrue(session.availableActions(mayor).contains(ActionType.VOTE));
        for (UUID p : players) {
            if (!p.equals(mayor)) {
                assertTrue(session.availableActions(p).isEmpty(), "Seul le Capitaine doit pouvoir agir lors du départage.");
            }
        }

        // Le Capitaine ne peut choisir que parmi les candidats à égalité
        List<UUID> eligible = session.eligibleTargets(mayor, ActionType.VOTE);
        assertTrue(eligible.contains(candidateA));
        assertTrue(eligible.contains(candidateB));

        // Le Capitaine départage en votant pour candidateA
        token = session.token();
        assertTrue(session.submit(mayor, ActionType.VOTE, List.of(candidateA), token));

        // candidateA doit avoir été éliminé par PUBLIC_VOTE
        assertFalse(session.participants().get(candidateA).alive(), "Le candidat départagé par le Capitaine doit mourir.");
    }

    /**
     * Test 6 : Règles exactes et cas particuliers du Loup-Garou Blanc
     */
    @Test
    @DisplayName("Rôles : Règles exactes et limites du Loup-Garou Blanc")
    void testWhiteWolfExactMechanics() {
        GameRules rules = new GameRules(Map.of(
                "role-reveal", 3, "night-transition", 3, "dawn", 3,
                "pack", 15, "white-wolf", 15, "day-discussion", 30, "day-vote", 20
        ), 6, 60);
        GameSession session = new GameSession(rules, 888L);

        List<UUID> players = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            UUID id = UUID.randomUUID();
            players.add(id);
            session.join(id, "W" + i);
            session.ready(id, true);
        }

        UUID whiteWolf = players.get(0);
        UUID normalWolf = players.get(1);

        session.start(
                Map.of(RoleId.WEREWOLF, 1, RoleId.WHITE_WOLF, 1, RoleId.VILLAGER, 4),
                Map.of(whiteWolf, RoleId.WHITE_WOLF, normalWolf, RoleId.WEREWOLF)
        );

        // Nuit 1 : le Loup Blanc ne doit PAS avoir de tour individuel (nuits paires uniquement)
        while (session.phase() == GamePhase.ROLE_REVEAL || session.phase() == GamePhase.NIGHT_TRANSITION) {
            session.tick();
        }

        assertEquals(NightTurn.PACK, session.turn(), "En Nuit 1, la meute agit.");
        // Le Loup Blanc vote avec la meute
        ActionToken token = session.token();
        assertTrue(session.availableActions(whiteWolf).contains(ActionType.PACK_VOTE));
        assertTrue(session.submit(whiteWolf, ActionType.PACK_VOTE, List.of(players.get(2)), token));
        assertTrue(session.submit(normalWolf, ActionType.PACK_VOTE, List.of(players.get(2)), token));

        // Avancer la nuit 1 : pas de tour WHITE_WOLF
        while (session.night() == 1) {
            assertNotEquals(NightTurn.WHITE_WOLF, session.turn(), "Le Loup Blanc ne doit pas agir lors d'une nuit impaire.");
            session.tick();
        }

        // Passer le jour 1 pour atteindre la Nuit 2
        while (session.night() < 2 || session.phase() != GamePhase.NIGHT_ACTIONS || session.turn() != NightTurn.WHITE_WOLF) {
            session.tick();
        }

        assertEquals(2, session.night(), "Nous sommes en Nuit 2.");
        assertEquals(NightTurn.WHITE_WOLF, session.turn(), "En Nuit 2, le Loup Blanc a son tour personnel.");

        token = session.token();
        assertTrue(session.availableActions(whiteWolf).contains(ActionType.WHITE_KILL));

        // Cibles illégales : un villageois (non-loup) ou lui-même
        assertFalse(session.submit(whiteWolf, ActionType.WHITE_KILL, List.of(players.get(3)), token),
                "Le Loup Blanc ne peut pas cibler un villageois lors de son tour personnel.");
        assertFalse(session.submit(whiteWolf, ActionType.WHITE_KILL, List.of(whiteWolf), token),
                "Le Loup Blanc ne peut pas se cibler lui-même.");

        // Cible légale : le loup normal
        assertTrue(session.submit(whiteWolf, ActionType.WHITE_KILL, List.of(normalWolf), token),
                "Le Loup Blanc peut secrètement éliminer un loup de sa meute.");
    }

    /**
     * Test 7 : Règles exactes et limites du Bouffon (Jester)
     */
    @Test
    @DisplayName("Rôles : Règles exactes et conditions de victoire du Bouffon")
    void testJesterExactMechanics() {
        GameRules rules = new GameRules(Map.of(
                "role-reveal", 3, "night-transition", 3, "dawn", 3,
                "pack", 15, "day-discussion", 30, "day-vote", 20
        ), 6, 60);
        GameSession session = new GameSession(rules, 333L);

        List<UUID> players = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            UUID id = UUID.randomUUID();
            players.add(id);
            session.join(id, "J" + i);
            session.ready(id, true);
        }

        UUID jester = players.get(0);
        UUID wolf = players.get(1);

        session.start(
                Map.of(RoleId.WEREWOLF, 1, RoleId.JESTER, 1, RoleId.VILLAGER, 4),
                Map.of(jester, RoleId.JESTER, wolf, RoleId.WEREWOLF)
        );

        // 1. Simuler une mort nocturne par les loups : NE DOIT PAS donner de victoire
        while (session.turn() != NightTurn.PACK) {
            session.tick();
        }

        ActionToken token = session.token();
        session.submit(wolf, ActionType.PACK_VOTE, List.of(jester), token);

        // Résoudre l'aube
        while (session.phase() != GamePhase.DEATH_RESOLUTION && session.phase() != GamePhase.DAY_DISCUSSION) {
            session.tick();
        }
        if (session.phase() == GamePhase.DEATH_RESOLUTION) {
            while (session.phase() == GamePhase.DEATH_RESOLUTION) session.tick();
        }

        assertFalse(session.participants().get(jester).alive(), "Le bouffon est mort dévoré.");
        assertFalse(session.individualWinners().contains(jester),
                "La mort nocturne du Bouffon ne doit JAMAIS lui accorder la victoire individuelle.");

        // 2. Deuxième session : mort par vote public -> VICTOIRE ACCORDÉE ET LA PARTIE CONTINUE
        GameSession sessionVote = new GameSession(rules, 334L);
        players.clear();
        for (int i = 0; i < 6; i++) {
            UUID id = UUID.randomUUID();
            players.add(id);
            sessionVote.join(id, "J" + i);
            sessionVote.ready(id, true);
        }
        jester = players.get(0);
        wolf = players.get(1);

        sessionVote.start(
                Map.of(RoleId.WEREWOLF, 1, RoleId.JESTER, 1, RoleId.VILLAGER, 4),
                Map.of(jester, RoleId.JESTER, wolf, RoleId.WEREWOLF)
        );

        // Passer la nuit sans victime
        while (sessionVote.turn() != NightTurn.PACK) sessionVote.tick();
        sessionVote.pass(wolf, sessionVote.token()); // Loup s'abstient

        // Atteindre le vote du jour
        while (sessionVote.phase() != GamePhase.DAY_VOTE) sessionVote.tick();

        // Tous votent contre le Bouffon
        token = sessionVote.token();
        for (UUID voter : players) {
            sessionVote.submit(voter, ActionType.VOTE, List.of(jester), token);
        }

        // Expirer le vote
        for (int i = 0; i < 20; i++) sessionVote.tick();

        // Le bouffon doit être mort, avoir sa victoire individuelle, et la partie doit CONTINUER
        assertFalse(sessionVote.participants().get(jester).alive());
        assertTrue(sessionVote.individualWinners().contains(jester),
                "Le vote public contre le Bouffon doit lui conférer sa victoire individuelle.");
        assertNull(sessionVote.result(), "La partie doit continuer après l'exécution du Bouffon.");
        assertNotEquals(GamePhase.GAME_END, sessionVote.phase(),
                "Le jeu ne doit pas s'arrêter immédiatement à la mort du Bouffon.");
    }

    /**
     * Test 8 : Règles exactes des Amoureux (Lovers & Heartbreak)
     */
    @Test
    @DisplayName("Rôles : Règles exactes des Amoureux et chagrin d'amour")
    void testLoversCascadeAndWinConditions() {
        GameRules rules = new GameRules(Map.of(
                "role-reveal", 3, "night-transition", 3, "cupid", 15, "pack", 15,
                "dawn", 3, "day-discussion", 30, "day-vote", 20
        ), 6, 60);
        GameSession session = new GameSession(rules, 555L);

        List<UUID> players = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            UUID id = UUID.randomUUID();
            players.add(id);
            session.join(id, "L" + i);
            session.ready(id, true);
        }

        UUID cupid = players.get(0);
        UUID loverA = players.get(1); // Loup
        UUID loverB = players.get(2); // Villageois

        session.start(
                Map.of(RoleId.WEREWOLF, 1, RoleId.CUPID, 1, RoleId.VILLAGER, 4),
                Map.of(cupid, RoleId.CUPID, loverA, RoleId.WEREWOLF, loverB, RoleId.VILLAGER)
        );

        while (session.turn() != NightTurn.CUPID) session.tick();

        ActionToken token = session.token();
        assertTrue(session.submit(cupid, ActionType.CUPID, List.of(loverA, loverB), token));

        assertEquals(loverB, session.participants().get(loverA).lover());
        assertEquals(loverA, session.participants().get(loverB).lover());

        // Si l'un des deux amoureux meurt (par abandon par exemple), l'autre doit mourir par HEARTBREAK
        session.disconnect(loverA);
        for (int i = 0; i < 65; i++) session.tick(); // Expirer la grâce

        assertFalse(session.participants().get(loverA).alive(), "LoverA doit être mort par abandon.");
        assertFalse(session.participants().get(loverB).alive(), "LoverB doit mourir en cascade par chagrin d'amour.");
    }

    /**
     * Test 9 : Campagne chaos avec déconnexions, reconnexions et abandons aléatoires en cours de partie
     */
    @Test
    @DisplayName("Chaos : 200 parties multi-rôles avec déconnexions, reconnexions et abandons en cours de partie")
    void testChaosCampaignWithDisconnectionsAndAbandons() {
        int totalGames = 200;
        GameRules rules = GameRules.acceleratedDefaults();
        Queue<Anomaly> anomalies = new ConcurrentLinkedQueue<>();

        IntStream.range(0, totalGames).parallel().forEach(i -> {
            long seed = 900_000L + i * 131L;
            int size = 8 + (i % 13); // 8 à 20 joueurs (inclut Cupidon, Chasseur, Sorcière, Loup Blanc, Bouffon)
            BotBehavior behavior = BotBehavior.values()[i % BotBehavior.values().length];
            Map<RoleId, Integer> counts = ASSIGNMENT.preset(size);

            try {
                SimulationRun run = new SimulationRun(rules, seed, counts, null, null, behavior);
                GameSession session = run.session();
                Random chaos = new Random(seed ^ 0x5DEECE66DL);
                List<UUID> roster = new ArrayList<>(session.participants().keySet());

                int ticks = 0;
                while (ticks < 1500 && !run.finished()) {
                    if (session.active() && chaos.nextInt(7) == 0) {
                        UUID pick = roster.get(chaos.nextInt(roster.size()));
                        Participant p = session.participants().get(pick);
                        if (p.alive()) {
                            if (p.connected()) {
                                session.disconnect(pick);
                            } else if (chaos.nextBoolean()) {
                                session.join(pick, p.name());
                            }
                        }
                    }
                    run.advance(1);
                    ticks++;
                }

                if (!run.finished()) {
                    anomalies.add(new Anomaly(i, seed, size, behavior, counts, session.phase().name(),
                            "Partie chaos bloquée après " + ticks + " secondes simulées", "GameSession"));
                    return;
                }
                GameResult result = session.result();
                assertNotNull(result);
                assertNotEquals(GameResult.Outcome.FORCED, result.outcome());
                for (Participant p : session.participants().values()) {
                    if (p.lover() != null) {
                        Participant partner = session.participants().get(p.lover());
                        assertEquals(p.alive(), partner.alive(), "Chagrin d'amour incohérent sous chaos");
                    }
                }
            } catch (Exception error) {
                anomalies.add(new Anomaly(i, seed, size, behavior, counts, "CRASH",
                        error.getClass().getSimpleName() + ": " + error.getMessage(), "GameSession"));
            }
        });

        assertTrue(anomalies.isEmpty(), () -> "Anomalies détectées en campagne chaos : " + anomalies);
    }
}
