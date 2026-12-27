package de.perrzes.quadrocloud.controller.api;

import com.google.gson.Gson;
import com.google.inject.Inject;
import com.sun.net.httpserver.HttpExchange;
import de.perrzes.quadrocloud.controller.database.DocumentDatabase;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

final class DatabaseEndpoint {
    static final String PATH = "/v1/db/";

    private final DocumentDatabase database;
    private final Gson gson;

    @Inject
    DatabaseEndpoint(DocumentDatabase database, Gson gson) {
        this.database = database;
        this.gson = gson;
    }

    void handle(HttpExchange exchange) throws IOException {
        String[] parts = exchange.getRequestURI().getPath().substring(PATH.length()).split("/", -1);
        String method = exchange.getRequestMethod();
        try {
            if (parts.length == 1 && method.equals("GET")) {
                send(exchange, 200, gson.toJson(database.keys(parts[0])));
            } else if (parts.length != 2) {
                send(exchange, 404, "");
            } else {
                document(exchange, method, parts[0], parts[1]);
            }
        } catch (IllegalArgumentException | ArithmeticException e) {
            send(exchange, 400, "");
        }
    }

    private void document(HttpExchange exchange, String method, String collection, String key)
            throws IOException {
        switch (method) {
            case "GET" -> {
                Optional<String> value = database.get(collection, key);
                send(exchange, value.isPresent() ? 200 : 404, value.orElse(""));
            }
            case "PUT" -> {
                byte[] body;
                try (InputStream in = exchange.getRequestBody()) {
                    body = in.readNBytes(DocumentDatabase.MAX_VALUE_BYTES + 1);
                }
                if (body.length > DocumentDatabase.MAX_VALUE_BYTES) {
                    send(exchange, 413, "");
                    return;
                }
                database.put(collection, key, new String(body, StandardCharsets.UTF_8));
                send(exchange, 204, "");
            }
            case "DELETE" -> {
                database.delete(collection, key);
                send(exchange, 204, "");
            }
            case "POST" -> {
                String query = exchange.getRequestURI().getQuery();
                if (query == null || !query.startsWith("add=")) {
                    send(exchange, 400, "");
                    return;
                }
                long amount = Long.parseLong(query.substring(4));
                send(exchange, 200, Long.toString(database.add(collection, key, amount)));
            }
            default -> send(exchange, 405, "");
        }
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] content = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, content.length == 0 ? -1 : content.length);
        if (content.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(content);
            }
        }
    }
}
