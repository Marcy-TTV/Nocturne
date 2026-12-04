package fr.marcy.nocturne.presentation;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.bukkit.plugin.java.JavaPlugin;

/** Serves the bundled pack solely to the isolated local test client. */
public final class LocalResourcePack implements AutoCloseable {
    private static final String PATH = "/nocturne-resource-pack.zip";
    private final byte[] archive;
    private final byte[] digest;
    private final HttpServer http;

    public LocalResourcePack(JavaPlugin plugin) throws IOException {
        try (var stream = plugin.getResource("pack/Nocturne-resource-pack.zip")) {
            if (stream == null) throw new IOException("Pack intégré absent.");
            archive = stream.readAllBytes();
        }
        try {
            digest = MessageDigest.getInstance("SHA-1").digest(archive);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-1 indisponible.", error);
        }
        http = HttpServer.create(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), 0), 4);
        http.createContext(PATH, this::serve);
        http.start();
    }

    public String url() { return "http://127.0.0.1:" + http.getAddress().getPort() + PATH; }
    public byte[] digest() { return digest.clone(); }

    private void serve(HttpExchange request) throws IOException {
        try (request) {
            if (!PATH.equals(request.getRequestURI().getRawPath())) {
                request.sendResponseHeaders(404, -1);
                return;
            }
            boolean head = request.getRequestMethod().equals("HEAD");
            if (!head && !request.getRequestMethod().equals("GET")) {
                request.getResponseHeaders().set("Allow", "GET, HEAD");
                request.sendResponseHeaders(405, -1);
                return;
            }
            request.getResponseHeaders().set("Content-Type", "application/zip");
            request.getResponseHeaders().set("Content-Length", Integer.toString(archive.length));
            request.sendResponseHeaders(200, head ? -1 : archive.length);
            if (!head) request.getResponseBody().write(archive);
        }
    }

    @Override public void close() { http.stop(0); }
}
