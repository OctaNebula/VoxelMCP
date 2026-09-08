package dev.octanebula.voxelmcp.mcp;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.octanebula.voxelmcp.VoxelMcp;
import dev.octanebula.voxelmcp.VoxelMcpConfig;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * MCP "Streamable HTTP" transport on the JDK's built-in HTTP server. Zero dependencies.
 *
 * <p>Deliberately minimal: every JSON-RPC request gets a plain {@code application/json}
 * response (the spec allows this instead of SSE), notifications get {@code 202}, and there is
 * no server-initiated stream, so {@code GET} answers {@code 405}. Sessions: {@code initialize}
 * is answered with an {@code Mcp-Session-Id}; requests carrying it run as that session, requests
 * without one run as the shared anonymous session, so curl and scripts keep working.
 */
public final class McpHttpServer implements AutoCloseable {
    private static final Gson GSON = new Gson();
    private static final Set<String> LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]", "::1");

    private final HttpServer http;
    private final ExecutorService executor;
    private final McpServer mcp;
    private final String token;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final Session anonymous = new Session("anonymous");

    public McpHttpServer(VoxelMcpConfig config, McpServer mcp) throws IOException {
        this.mcp = mcp;
        this.token = config.token == null ? "" : config.token.trim();
        AtomicInteger n = new AtomicInteger();
        this.executor = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "voxelmcp-http-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
        this.http = HttpServer.create(new InetSocketAddress(config.bind, config.port), 16);
        this.http.setExecutor(executor);
        this.http.createContext("/mcp", this::handleMcp);
        this.http.createContext("/health", this::handleHealth);
    }

    public void start() {
        http.start();
    }

    @Override
    public void close() {
        http.stop(0);
        executor.shutdownNow();
        try {
            executor.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void handleHealth(HttpExchange ex) throws IOException {
        try (ex) {
            JsonObject o = new JsonObject();
            o.addProperty("ok", true);
            o.addProperty("name", "voxelmcp");
            o.addProperty("version", VoxelMcp.version());
            o.addProperty("protocolVersion", McpServer.PROTOCOL_VERSION);
            send(ex, 200, o);
        }
    }

    private void handleMcp(HttpExchange ex) throws IOException {
        try (ex) {
            if (!originAllowed(ex)) {
                sendText(ex, 403, "forbidden: non-loopback Origin");
                return;
            }
            if (!authorized(ex)) {
                ex.getResponseHeaders().add("WWW-Authenticate", "Bearer");
                sendText(ex, 401, "unauthorized: set Authorization: Bearer <token> (see config/voxelmcp.json)");
                return;
            }
            switch (ex.getRequestMethod()) {
                case "POST" -> handlePost(ex);
                case "GET" -> {
                    // No server-initiated SSE stream; the spec lets us decline.
                    ex.getResponseHeaders().add("Allow", "POST");
                    sendText(ex, 405, "method not allowed: this server does not offer an SSE stream; POST JSON-RPC here");
                }
                case "DELETE" -> {
                    String sid = ex.getRequestHeaders().getFirst("Mcp-Session-Id");
                    if (sid != null) sessions.remove(sid);
                    ex.sendResponseHeaders(204, -1);
                }
                default -> sendText(ex, 405, "method not allowed");
            }
        } catch (RuntimeException e) {
            VoxelMcp.LOGGER.error("unhandled error in MCP HTTP handler", e);
        }
    }

    private void handlePost(HttpExchange ex) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        JsonElement message;
        try {
            message = JsonParser.parseString(body);
        } catch (JsonSyntaxException e) {
            send(ex, 200, JsonRpc.error(null, JsonRpc.PARSE_ERROR, "invalid JSON: " + e.getMessage()));
            return;
        }
        String sid = ex.getRequestHeaders().getFirst("Mcp-Session-Id");
        Session session = sid == null ? null : sessions.get(sid);
        boolean isInitialize = message.isJsonObject() && message.getAsJsonObject().has("method")
                && "initialize".equals(message.getAsJsonObject().get("method").getAsString());
        if (isInitialize) {
            session = new Session(UUID.randomUUID().toString());
            sessions.put(session.id, session);
            if (sessions.size() > 256) sessions.keySet().removeIf(k -> sessions.size() > 200); // crude cap; sessions are cheap
        }
        if (session == null) session = anonymous;
        JsonElement response = mcp.handle(message, session);
        if (isInitialize) ex.getResponseHeaders().set("Mcp-Session-Id", session.id);
        if (response == null) {
            ex.sendResponseHeaders(202, -1);
        } else {
            send(ex, 200, response);
        }
    }

    private boolean authorized(HttpExchange ex) {
        if (token.isEmpty()) return true;
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        return auth != null && auth.equals("Bearer " + token);
    }

    /** Guards against DNS-rebinding from a browser tab. Non-browser clients send no Origin. */
    private static boolean originAllowed(HttpExchange ex) {
        String origin = ex.getRequestHeaders().getFirst("Origin");
        if (origin == null || origin.isBlank()) return true;
        try {
            String host = URI.create(origin).getHost();
            return host != null && LOOPBACK_HOSTS.contains(host.toLowerCase());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static void send(HttpExchange ex, int status, JsonElement json) throws IOException {
        byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static void sendText(HttpExchange ex, int status, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
}
