package fr.marcy.nocturne.connected;

import com.google.gson.JsonParser;
import fr.marcy.nocturne.game.ActionType;
import fr.marcy.nocturne.game.GamePhase;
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
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ConnectedBotTransportTest {
    @TempDir Path temporary;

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

    private static HttpResponse<String> poll(HttpClient http, URI endpoint, String token, String body) throws Exception {
        return http.send(HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(4))
                .header("Authorization", "Bearer " + token).POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
