package fr.marcy.nocturne.connected;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import fr.marcy.nocturne.config.ConfigService;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

/** The local client process owns Microsoft credentials. Only window state and packet requests cross this bridge. */
final class BotBridge implements AutoCloseable {
    private static final int MAX_REQUEST = 48 * 1024;
    private static final Gson JSON = new Gson();
    private final HttpServer server;
    private final ExecutorService executor;
    private final Path descriptor;
    private final Logger logger;
    private final String token;
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile Heartbeat heartbeat = new Heartbeat(0, Map.of());
    private volatile List<Command> commands = List.of();

    record BotState(String name, boolean connected, Integer windowId, String title, String ack, String error) {}
    record Heartbeat(long received, Map<String, BotState> bots) {}
    record Command(String id, String name, String kind, Integer slot, Integer button, String title, Integer windowId) {}
    private record Poll(List<BotState> bots) {}
    private record Response(List<Command> commands) {}

    BotBridge(Path directory, Logger logger) throws IOException {
        this(directory, logger, false, false, true, 0);
    }

    BotBridge(Path directory, Logger logger, boolean localOffline, boolean mainOffline, boolean onlineMode, int minecraftPort) throws IOException {
        this.logger = logger;
        descriptor = directory.resolve("connected-bots-bridge.json");
        byte[] random = new byte[32];
        new SecureRandom().nextBytes(random);
        token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 8);
        executor = Executors.newFixedThreadPool(2, task -> {
            var thread = new Thread(task, "Nocturne-clients-HTTP");
            thread.setDaemon(true);
            return thread;
        });
        try {
            server.setExecutor(executor);
            server.createContext("/nocturne-bots/poll", this::poll);
            server.start();
            ConfigService.atomicWrite(descriptor, JSON.toJson(Map.of("port", server.getAddress().getPort(),
                    "token", token, "localOffline", localOffline, "mainOffline", mainOffline,
                    "onlineMode", onlineMode, "minecraftPort", minecraftPort)));
        } catch (IOException | RuntimeException error) {
            server.stop(0);
            executor.shutdownNow();
            throw error;
        }
    }

    Heartbeat heartbeat() { return heartbeat; }
    void publish(List<Command> pending) { commands = List.copyOf(pending); }
    boolean isExecutorTerminated() { return executor.isTerminated(); }
    static String key(String name) { return name.toLowerCase(Locale.ROOT); }

    private void poll(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!exchange.getRequestURI().getPath().equals("/nocturne-bots/poll")) { reply(exchange, 404, ""); return; }
            if (!exchange.getRequestMethod().equals("POST")) { reply(exchange, 405, ""); return; }
            String authorization = exchange.getRequestHeaders().getFirst("Authorization");
            if (authorization == null || !MessageDigest.isEqual(("Bearer " + token).getBytes(StandardCharsets.UTF_8),
                    authorization.getBytes(StandardCharsets.UTF_8))) {
                reply(exchange, 401, "");
                return;
            }
            byte[] body = exchange.getRequestBody().readNBytes(MAX_REQUEST + 1);
            if (body.length > MAX_REQUEST) { reply(exchange, 413, ""); return; }
            try {
                Poll data = JSON.fromJson(new String(body, StandardCharsets.UTF_8), Poll.class);
                if (data == null || data.bots() == null || data.bots().size() > 96) {
                    reply(exchange, 400, "");
                    return;
                }
                Map<String, BotState> byName = new LinkedHashMap<>();
                for (BotState bot : data.bots()) {
                    if (bot == null || bot.name() == null || !bot.name().matches("[A-Za-z0-9_]{3,16}")
                            || !shortText(bot.title(), 140) || !shortText(bot.ack(), 48) || !shortText(bot.error(), 420)
                            || byName.putIfAbsent(key(bot.name()), bot) != null) {
                        reply(exchange, 400, "");
                        return;
                    }
                }
                heartbeat = new Heartbeat(System.nanoTime(), Map.copyOf(byName));
                reply(exchange, 200, JSON.toJson(new Response(commands.stream()
                        .filter(command -> byName.containsKey(key(command.name()))).toList())));
            } catch (JsonParseException error) {
                reply(exchange, 400, "");
            }
        }
    }

    private static boolean shortText(String text, int max) { return text == null || text.length() <= max; }

    private static void reply(HttpExchange exchange, int status, String content) throws IOException {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) exchange.getResponseBody().write(bytes);
    }

    @Override public void close() {
        if (!closed.compareAndSet(false, true)) return;
        server.stop(0);
        executor.shutdownNow();
        try { executor.awaitTermination(2, TimeUnit.SECONDS); }
        catch (InterruptedException error) { Thread.currentThread().interrupt(); }
        try { Files.deleteIfExists(descriptor); }
        catch (IOException error) { logger.log(Level.WARNING, "Suppression impossible du fichier de liaison des bots.", error); }
    }
}
