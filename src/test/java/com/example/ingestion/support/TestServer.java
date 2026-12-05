package com.example.ingestion.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Local HTTP server for tests. Responses are scripted in order: the first request gets the first
 * enqueued response, and so on. Every request is recorded. No external API is ever contacted.
 */
public final class TestServer implements AutoCloseable {

    public record RecordedRequest(String pathAndQuery, String authorization, String accept) {
    }

    private record Scripted(int status, String body, long delayMillis) {
    }

    private final HttpServer server;
    private final Queue<Scripted> responses = new ConcurrentLinkedQueue<>();
    private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();

    private TestServer(HttpServer server) {
        this.server = server;
    }

    public static TestServer start() throws IOException {
        HttpServer httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        TestServer testServer = new TestServer(httpServer);
        httpServer.createContext("/", testServer::handle);
        httpServer.start();
        return testServer;
    }

    public void enqueue(int status, String body) {
        enqueue(status, body, 0);
    }

    public void enqueue(int status, String body, long delayMillis) {
        responses.add(new Scripted(status, body, delayMillis));
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public List<RecordedRequest> requests() {
        return requests;
    }

    private void handle(HttpExchange exchange) {
        try {
            requests.add(new RecordedRequest(
                    exchange.getRequestURI().toString(),
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("Accept")));

            // 418 for unscripted requests: it is a permanent error, so a test fails loudly instead of retrying
            Scripted scripted = responses.poll();
            if (scripted == null) {
                scripted = new Scripted(418, "{\"error\":\"no scripted response\"}", 0);
            }
            if (scripted.delayMillis() > 0) {
                Thread.sleep(scripted.delayMillis());
            }
            byte[] bytes = scripted.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(scripted.status(), bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            }
        } catch (IOException ignored) {
            // client went away (e.g. timed out); nothing to do
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            exchange.close();
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
