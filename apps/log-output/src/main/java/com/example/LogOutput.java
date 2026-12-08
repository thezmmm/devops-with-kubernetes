package com.example;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executors;

public class LogOutput {
    private static final long LOG_INTERVAL_MS = 5000L;

    public static void main(String[] args) throws Exception {
        String role = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "reader";
        if ("writer".equals(role)) {
            runWriter();
            return;
        }
        if ("greeter".equals(role)) {
            runGreeter();
            return;
        }
        runReader();
    }

    private static void runWriter() throws IOException, InterruptedException {
        String appId = UUID.randomUUID().toString();
        Path logFile = Paths.get(requireEnv("LOG_FILE_PATH"));
        Files.createDirectories(logFile.getParent());

        while (true) {
            Instant now = Instant.now();
            String line = now + ": " + appId + ".";
            Files.writeString(
                    logFile,
                    line,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE
            );
            System.out.println(buildConfigInfo());
            System.out.println(line);
            Thread.sleep(LOG_INTERVAL_MS);
        }
    }

    private static void runGreeter() throws IOException {
        int port = Integer.parseInt(requireEnv("PORT"));
        String greeting = requireEnv("GREETING");
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", exchange -> writeResponse(exchange, 200, "text/plain; charset=UTF-8", greeting));
        server.createContext("/greeting", exchange -> writeResponse(exchange, 200, "text/plain; charset=UTF-8", greeting));
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.printf("Greeter started on port %d with greeting %s%n", port, greeting);
    }

    private static void runReader() throws IOException {
        int port = Integer.parseInt(requireEnv("PORT"));
        Path logFile = Paths.get(requireEnv("LOG_FILE_PATH"));
        String pingPongUrl = requireEnv("PING_PONG_URL");
        String greeterUrl = requireEnv("GREETER_URL");

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        server.createContext("/", exchange -> {
            String body = buildStatus(logFile, pingPongUrl, greeterUrl);
            writeResponse(exchange, 200, "text/plain; charset=UTF-8", body);
        });

        server.createContext("/ready", exchange -> {
            if (canReachPingPong(pingPongUrl)) {
                writeResponse(exchange, 200, "text/plain; charset=UTF-8", "ready");
            } else {
                writeResponse(exchange, 503, "text/plain; charset=UTF-8", "ping-pong unavailable");
            }
        });

        server.createContext("/status", exchange -> {
            String body = buildStatus(logFile, pingPongUrl, greeterUrl);
            String json = "{\"message\":\"" + body.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}";
            writeResponse(exchange, 200, "application/json; charset=UTF-8", json);
        });

        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.printf("Reader started in port %d, reading %s and ping-pong at %s%n", port, logFile, pingPongUrl);
    }

    private static String buildStatus(Path logFile, String pingPongUrl, String greeterUrl) throws IOException {
        String timestampAndId = Files.exists(logFile)
                ? Files.readString(logFile, StandardCharsets.UTF_8).trim()
                : "No log data yet.";

        int pingPongs = fetchPingCount(pingPongUrl);
        String greeting = fetchGreeting(greeterUrl);
        return buildConfigInfo() + "\n" + timestampAndId + "\nPing / Pongs: " + pingPongs + "\nGreeting: " + greeting;
    }

    private static String buildConfigInfo() {
        String configFilePath = requireEnv("LOG_INFO_FILE_PATH");
        String fileContent = "not found";
        try {
            Path file = Paths.get(configFilePath);
            if (Files.exists(file)) {
                fileContent = Files.readString(file, StandardCharsets.UTF_8).trim();
            }
        } catch (IOException e) {
            fileContent = "error reading config file";
        }

        String message = requireEnv("MESSAGE");
        return "file content: " + fileContent + "\nenv variable: MESSAGE=" + message;
    }

    private static String requireEnv(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required environment variable: " + key);
        }
        return value;
    }

    private static String fetchGreeting(String greeterUrl) {
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(greeterUrl).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return "unavailable";
            }
            try (InputStream in = connection.getInputStream()) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
            }
        } catch (IOException e) {
            return "unavailable";
        }
    }

    private static int fetchPingCount(String pingPongUrl) {
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(pingPongUrl).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);

            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return 0;
            }

            try (InputStream in = connection.getInputStream()) {
                String response = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
                if (response.startsWith("pong ")) {
                    return Integer.parseInt(response.substring("pong ".length()));
                }
            }
        } catch (IOException | NumberFormatException e) {
            return 0;
        }

        return 0;
    }

    private static boolean canReachPingPong(String pingPongUrl) {
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(pingPongUrl).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return false;
            }
            try (InputStream in = connection.getInputStream()) {
                String response = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
                return response.startsWith("pong ");
            }
        } catch (IOException e) {
            return false;
        }
    }

    private static void writeResponse(HttpExchange exchange, int statusCode, String contentType, String body) {
        try {
            byte[] response = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", contentType);
            exchange.sendResponseHeaders(statusCode, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        } catch (IOException e) {
            throw new RuntimeException("Error serving request", e);
        }
    }
}
