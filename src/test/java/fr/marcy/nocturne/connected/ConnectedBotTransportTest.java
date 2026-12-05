package fr.marcy.nocturne.connected;

import com.google.gson.JsonParser;
import fr.marcy.nocturne.connected.preset.ConnectedPreset;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GamePhase;
import fr.marcy.nocturne.game.GameRules;
import fr.marcy.nocturne.game.GameSession;
import fr.marcy.nocturne.role.RoleAssignmentService;
import fr.marcy.nocturne.simulation.engine.BotPolicy;
import fr.marcy.nocturne.simulation.preset.SimulationPreset.BotBehavior;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ConnectedBotTransportTest {
    @TempDir Path temporary;

    @Test void onlyTheNonPlayingHostOfAnAllBotTestCanInspectPrivateBotDecisions() {
        assertTrue(ConnectedBots.canInspectTest(true, true, 0, false));
        assertFalse(ConnectedBots.canInspectTest(false, true, 0, false));
        assertFalse(ConnectedBots.canInspectTest(true, false, 0, false));
        assertFalse(ConnectedBots.canInspectTest(true, true, 0, true));
        assertFalse(ConnectedBots.canInspectTest(true, true, 1, false));
        assertFalse(ConnectedBots.canInspectTest(true, true, 1, true));
    }

    @Test void mainOfflineRequiresOptInOfflinePaperAndPort25565() throws Exception {
        assertTrue(ConnectedBots.allowsMainOffline(true, false, 25565));
        assertFalse(ConnectedBots.allowsMainOffline(false, false, 25565));
        assertFalse(ConnectedBots.allowsMainOffline(true, true, 25565));
        assertFalse(ConnectedBots.allowsMainOffline(true, false, 25576));
        try (var _ = new BotBridge(temporary, Logger.getAnonymousLogger(), false, true, false, 25565)) {
            var manifest = JsonParser.parseString(Files.readString(temporary.resolve("connected-bots-bridge.json"))).getAsJsonObject();
            assertTrue(manifest.get("mainOffline").getAsBoolean());
            assertFalse(manifest.get("localOffline").getAsBoolean());
            assertFalse(manifest.get("onlineMode").getAsBoolean());
            assertEquals(25565, manifest.get("minecraftPort").getAsInt());
        }
    }

    @Test void mainOfflineStrictlyRequiresIpv4LoopbackAndNeverTrustsWhitelistAlone() {
        // Even with white-list=true, wildcard, LAN or IPv6 bindings must be rejected in offline mode because a whitelist does not authenticate usernames.
        for (String exposedIp : List.of("", "0.0.0.0", "192.168.1.25", "::1")) {
            assertFalse(ConnectedBots.allowsMainOffline(true, false, 25565, exposedIp),
                    "IP non-loopback IPv4 doit toujours être refusée en mode offline : " + exposedIp);
        }
        assertFalse(ConnectedBots.allowsMainOffline(true, false, 25565, null));

        // Only exact IPv4 loopback on offline port 25565 is accepted when explicitly enabled.
        assertTrue(ConnectedBots.allowsMainOffline(true, false, 25565, "127.0.0.1"));

        // Base preconditions (explicit opt-in, offline-mode, port 25565) remain mandatory.
        assertFalse(ConnectedBots.allowsMainOffline(false, false, 25565, "127.0.0.1"));
        assertFalse(ConnectedBots.allowsMainOffline(true, true, 25565, "127.0.0.1"));
        assertFalse(ConnectedBots.allowsMainOffline(true, false, 25576, "127.0.0.1"));
    }

    @Test void offlineModeRequiresBothExplicitOptInAndTheExactIpv4Loopback() {
        assertTrue(ConnectedBots.allowsLocalOffline(true, false, "127.0.0.1"));
        assertFalse(ConnectedBots.allowsLocalOffline(false, false, "127.0.0.1"));
        assertFalse(ConnectedBots.allowsLocalOffline(true, true, "127.0.0.1"));
        for (String ip : List.of("", "0.0.0.0", "192.168.0.2", "::1")) {
            assertFalse(ConnectedBots.allowsLocalOffline(true, false, ip));
        }
    }

    @Test void bridgeRequiresItsTokenAndOnlyReturnsCommandsForConfiguredNames() throws Exception {
        Path descriptor = temporary.resolve("connected-bots-bridge.json");
        try (var bridge = new BotBridge(temporary, Logger.getAnonymousLogger());
             var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()) {
            var settings = JsonParser.parseString(Files.readString(descriptor)).getAsJsonObject();
            String token = settings.get("token").getAsString();
            URI endpoint = URI.create("http://127.0.0.1:" + settings.get("port").getAsInt() + "/nocturne-bots/poll");
            bridge.publish(List.of(new BotBridge.Command("one", "NightBot", "connect", null, null, null, null),
                    new BotBridge.Command("two", "OtherBot", "connect", null, null, null, null)));
            String body = """
                    {"bots":[{"name":"NightBot","connected":false}]}
                    """;
            assertEquals(401, poll(http, endpoint, "incorrect", body).statusCode());
            assertTrue(bridge.heartbeat().bots().isEmpty());
            var ok = poll(http, endpoint, token, body);
            assertEquals(200, ok.statusCode());
            var commands = JsonParser.parseString(ok.body()).getAsJsonObject().getAsJsonArray("commands");
            assertEquals(1, commands.size());
            assertEquals("one", commands.get(0).getAsJsonObject().get("id").getAsString());
            assertFalse(bridge.heartbeat().bots().get("nightbot").connected());
            assertEquals(400, poll(http, endpoint, token, """
                    {"bots":[{"name":"NightBot"},{"name":"nightbot"}]}
                    """).statusCode());
            assertEquals(413, poll(http, endpoint, token, " ".repeat(49 * 1024)).statusCode());
        }
        assertFalse(Files.exists(descriptor));
    }

    @Test void journalRoutingDistinguishesReadyPassAndTheTwoCupidSelections() {
        UUID first = new UUID(0, 1);
        UUID second = new UUID(0, 2);
        var targets = List.of(first, second);
        assertEquals("ready", ConnectedBots.control("journal", true, null, List.of()));
        assertEquals("actions", ConnectedBots.control("journal", false, ActionType.CUPID, targets));
        assertEquals("CUPID", ConnectedBots.control("actions", false, ActionType.CUPID, targets));
        assertEquals(first.toString(), ConnectedBots.control("targets:CUPID:[]", false, ActionType.CUPID, targets));
        assertEquals(second.toString(), ConnectedBots.control("targets:CUPID:" + List.of(first), false, ActionType.CUPID, targets));
        assertEquals("back", ConnectedBots.control("targets:CUPID:" + List.of(second), false, ActionType.CUPID, targets));
        assertEquals("confirm", ConnectedBots.control("confirm:CUPID:" + targets, false, ActionType.CUPID, targets));
        assertEquals("confirm", ConnectedBots.control("confirm:HEAL:[]", false, ActionType.HEAL, List.of()));
        assertEquals("pass", ConnectedBots.control("actions", false, null, List.of()));
    }

    @Test void aLostAgentCanRecoverBeforeTheConnectedTestIsReleased() {
        var watchdog = new ConnectedBots.AgentWatchdog();
        long second = Duration.ofSeconds(1).toNanos();
        assertFalse(watchdog.expired(false, 0));
        assertFalse(watchdog.expired(false, 29 * second));
        assertFalse(watchdog.expired(true, 30 * second));
        assertFalse(watchdog.expired(false, 31 * second));
        assertFalse(watchdog.expired(false, 60 * second));
        assertTrue(watchdog.expired(false, 61 * second));
    }

    @Test void connectedPoliciesVaryLegalChoicesAndRepeatThemWithTheSameSeed() {
        UUID actor = new UUID(0, 1);
        List<BotPolicy.Candidate> candidates = List.of(new BotPolicy.Candidate(new UUID(0, 2), "Alpha"),
                new BotPolicy.Candidate(new UUID(0, 3), "Beta"), new BotPolicy.Candidate(new UUID(0, 4), "Gamma"));
        var options = Map.of(ActionType.VOTE, candidates);
        for (BotBehavior behavior : List.of(BotBehavior.STANDARD, BotBehavior.STRATEGIC)) {
            var policy = new BotPolicy(behavior, 9107L, 1, true);
            var replay = new BotPolicy(behavior, 9107L, 1, true);
            var selected = new java.util.HashSet<UUID>();
            for (int round = 0; round < 20; round++) {
                var decision = policy.choose(GamePhase.DAY_VOTE, 1, actor, options);
                assertEquals(decision, replay.choose(GamePhase.DAY_VOTE, 1, actor, options));
                assertEquals(ActionType.VOTE, decision.action());
                UUID target = decision.targets().getFirst();
                assertTrue(candidates.stream().anyMatch(candidate -> candidate.id().equals(target)));
                selected.add(target);
            }
            assertTrue(selected.size() > 1);
        }
    }

    @Test void localServerTemplateAllowsUpTo30ConnectionsOnLocalhostOnly() throws Exception {
        var props = new Properties();
        try (var reader = Files.newBufferedReader(Path.of("tools/connected-bots/server.example.properties"))) {
            props.load(reader);
        }
        assertEquals("127.0.0.1", props.getProperty("server-ip"));
        assertEquals("25576", props.getProperty("server-port"));
        assertEquals("false", props.getProperty("online-mode"));
        assertEquals("30", props.getProperty("max-players"));
    }

    @Test void hostLobbySeatSyncSupports11Bots24SpectatorBotsCancellationAndSuccessiveRuns() {
        UUID host = UUID.randomUUID();
        var session = new GameSession(GameRules.acceleratedDefaults(), 42L);

        // Admin joins initially in the lobby.
        assertTrue(session.join(host, "Admin"));

        // Run 1: 1 admin + 11 bots (12 active participants <= 24).
        var classic = ConnectedPreset.balanced("Classique", 1, 11);
        assertTrue(classic.validationErrors(6).isEmpty());
        ConnectedBots.syncHostLobbySeat(session, host, "Admin", classic.humans());
        assertTrue(session.participants().containsKey(host));
        assertTrue(session.ready(host, true));
        for (int i = 1; i <= 11; i++) {
            UUID bot = ConnectedBots.offlineUuid("BOT" + i);
            assertTrue(session.join(bot, "BOT" + i));
            assertTrue(session.ready(bot, true));
        }
        assertEquals(12, session.participants().size());
        session.start(classic.roleCounts());
        assertEquals(GamePhase.ROLE_REVEAL, session.phase());

        // Cancel Run 1 and return to lobby.
        session.stop();
        for (int i = 0; i < session.rules().duration("game-end"); i++) session.tick();
        assertEquals(GamePhase.LOBBY, session.phase());
        for (int i = 1; i <= 11; i++) {
            assertTrue(session.leaveLobby(ConnectedBots.offlineUuid("BOT" + i)));
        }

        // Run 2: 0 humans (spectator admin) + 24 bots -> host seat freed, 24 bots fit, 25th rejected.
        var full24 = ConnectedPreset.balanced("VingtQuatre", 0, 24);
        assertTrue(full24.validationErrors(6).isEmpty());
        ConnectedBots.syncHostLobbySeat(session, host, "Admin", full24.humans());
        assertFalse(session.participants().containsKey(host));
        for (int i = 1; i <= 24; i++) {
            UUID bot = ConnectedBots.offlineUuid("BOT" + i);
            assertTrue(session.join(bot, "BOT" + i), "BOT" + i + " doit entrer dans le lobby");
            assertTrue(session.ready(bot, true));
        }
        assertEquals(24, session.participants().size());
        assertFalse(session.join(UUID.randomUUID(), "Extra"), "La limite de 24 participants ne doit jamais être dépassée");
        session.start(new RoleAssignmentService().preset(24));
        assertEquals(GamePhase.ROLE_REVEAL, session.phase());
        assertEquals(24, session.participants().size());

        // Cancel Run 2 before completion, clear bots and re-admit host for Run 3.
        session.stop();
        for (int i = 0; i < session.rules().duration("game-end"); i++) session.tick();
        for (int i = 1; i <= 24; i++) session.leaveLobby(ConnectedBots.offlineUuid("BOT" + i));
        ConnectedBots.syncHostLobbySeat(session, host, "Admin", 1);
        assertTrue(session.participants().containsKey(host));
        assertEquals(1, session.participants().size());
    }

    private static HttpResponse<String> poll(HttpClient http, URI endpoint, String token, String body) throws Exception {
        return http.send(HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(4))
                .header("Authorization", "Bearer " + token).POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
