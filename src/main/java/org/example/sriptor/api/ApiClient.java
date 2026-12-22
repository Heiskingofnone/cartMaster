package org.example.sriptor.api;

import javafx.application.Platform;
import org.example.sriptor.services.AuthSession;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ApiClient {
    private static final ApiClient INSTANCE = new ApiClient();
    private final HttpClient http;
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread thread = new Thread(r, "cartmaster-api");
        thread.setDaemon(true);
        return thread;
    });
    private final CopyOnWriteArrayList<Runnable> expiredCallbacks = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<Consumer<String>> networkCallbacks = new CopyOnWriteArrayList<>();

    private ApiClient() {
        http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(12))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .executor(executor)
                .build();
    }

    public static ApiClient getInstance() { return INSTANCE; }

    public void setOnSessionExpired(Runnable callback) { expiredCallbacks.add(callback); }
    public void setOnNetworkError(Consumer<String> callback) { networkCallbacks.add(callback); }

    public CompletableFuture<HttpResponse<String>> get(String path) {
        return send(HttpRequest.newBuilder(uri(path)).GET(), true);
    }

    public CompletableFuture<Boolean> isServiceHealthy() {
        HttpRequest request = HttpRequest.newBuilder(uri("/api/v1/health"))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> response.statusCode() >= 200 && response.statusCode() < 300
                        && "UP".equalsIgnoreCase(jsonString(response.body(), "status"))
                        && "sikazilla-core".equals(jsonString(response.body(), "service")))
                .exceptionally(error -> false);
    }

    public CompletableFuture<HttpResponse<String>> post(String path, String json) {
        return send(HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)), true);
    }

    public CompletableFuture<HttpResponse<String>> login(String email, String password) {
        String json = "{\"email\":" + quote(email) + ",\"password\":" + quote(password) + "}";
        return send(HttpRequest.newBuilder(authEndpoint("login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)), false);
    }

    public CompletableFuture<HttpResponse<String>> signup(String firstName, String lastName, String email,
                                                           String phoneNumber, String password,
                                                           String organizationName, String country, String industry) {
        String json = "{"
                + "\"firstName\":" + quote(firstName) + ","
                + "\"lastName\":" + quote(lastName) + ","
                + "\"email\":" + quote(email) + ","
                + "\"phoneNumber\":" + quote(phoneNumber) + ","
                + "\"password\":" + quote(password) + ","
                + "\"organizationName\":" + quote(organizationName) + ","
                + "\"country\":" + quote(country) + ","
                + "\"industry\":" + quote(industry)
                + "}";
        return send(HttpRequest.newBuilder(authEndpoint("signup"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)), false);
    }

    public CompletableFuture<HttpResponse<String>> reauthenticate(String email, String password) {
        return login(email, password);
    }

    public CompletableFuture<HttpResponse<String>> refresh() {
        String refreshToken = AuthSession.getInstance().getRefreshToken();
        String json = refreshToken == null
                ? "{}"
                : "{\"refreshToken\":" + quote(refreshToken) + "}";
        CompletableFuture<HttpResponse<String>> result = send(HttpRequest.newBuilder(authEndpoint("refresh"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)), true);
        result.whenComplete((response, error) -> {
            if (error == null && response.statusCode() >= 200 && response.statusCode() < 300) {
                storeLoginResult(response.body());
            }
        });
        return result;
    }

    public CompletableFuture<HttpResponse<String>> logout() {
        AuthSession session = AuthSession.getInstance();
        String refreshToken = session.getRefreshToken();
        String authorizationHeader = session.getAuthorizationHeader();
        String json = refreshToken == null
                ? "{}"
                : "{\"refreshToken\":" + quote(refreshToken) + "}";
        session.clearSession();
        HttpRequest.Builder builder = HttpRequest.newBuilder(authEndpoint("logout"))
                .header("Content-Type", "application/json");
        if (authorizationHeader != null) builder.header("Authorization", authorizationHeader);
        return send(builder.POST(HttpRequest.BodyPublishers.ofString(json)), false);
    }

    private static URI authEndpoint(String operation) {
        String configuredBase = System.getProperty("cartmaster.api.auth-url",
                System.getenv().getOrDefault("CARTMASTER_API_AUTH_URL", ""));
        if (!configuredBase.isBlank()) {
            return URI.create(configuredBase.replaceAll("/$", "") + "/" + operation);
        }
        String basePath = System.getProperty("cartmaster.api.auth-path",
                System.getenv().getOrDefault("CARTMASTER_API_AUTH_PATH", "/api/v1/auth"));
        return uri(basePath.replaceAll("/$", "") + "/" + operation);
    }

    private CompletableFuture<HttpResponse<String>> send(HttpRequest.Builder builder, boolean authenticated) {
        AuthSession session = AuthSession.getInstance();
        if (authenticated) {
            String header = session.getAuthorizationHeader();
            if (header != null) builder.header("Authorization", header);
        }
        HttpRequest request = builder.timeout(Duration.ofSeconds(20)).build();
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .whenComplete((response, error) -> {
                    if (error != null) {
                        notifyNetworkError("Poor or unavailable internet connection. Local work can continue.");
                        return;
                    }
                    if (response.statusCode() == 401 && authenticated) {
                        Platform.runLater(() -> expiredCallbacks.forEach(Runnable::run));
                    } else if (response.statusCode() >= 200 && response.statusCode() < 300) {
                        notifyNetworkRecovered();
                    }
                });
    }

    private void notifyNetworkError(String message) {
        Platform.runLater(() -> networkCallbacks.forEach(callback -> callback.accept(message)));
    }

    private void notifyNetworkRecovered() {
        Platform.runLater(() -> networkCallbacks.forEach(callback -> callback.accept(null)));
    }

    public static void storeLoginResult(String body) {
        String accessToken = jsonString(body, "accessToken", "access_token", "token");
        if (accessToken == null) return;
        String refreshToken = jsonString(body, "refreshToken", "refresh_token");
        Instant expiresAt = parseExpiresAt(body);
        String id = jsonString(body, "id", "userId");
        String fullName = jsonString(body, "fullName", "name");
        String email = jsonString(body, "email");
        if (id == null && fullName == null && email == null) {
            Matcher user = Pattern.compile("\\\"user\\\"\\s*:\\s*\\{([^}]*)}").matcher(body);
            if (user.find()) {
                String userBody = user.group(1);
                id = jsonString(userBody, "id", "userId");
                fullName = jsonString(userBody, "fullName", "name");
                email = jsonString(userBody, "email");
            }
        }
        AuthSession.getInstance().saveSession(accessToken, refreshToken, expiresAt,
                new AuthSession.UserInfo(id, fullName, email));
    }

    private static Instant parseExpiresAt(String body) {
        String expiresAt = jsonString(body, "expiresAt", "expires_at");
        if (expiresAt != null) {
            try { return Instant.parse(expiresAt); } catch (RuntimeException ignored) {}
        }
        String expiresIn = jsonString(body, "expiresIn", "expires_in");
        if (expiresIn != null) {
            try { return Instant.now().plusSeconds(Long.parseLong(expiresIn)); } catch (RuntimeException ignored) {}
        }
        return Instant.now().plus(Duration.ofHours(24));
    }

    private static String jsonString(String body, String... names) {
        for (String name : names) {
            Matcher matcher = Pattern.compile("\\\"" + Pattern.quote(name) + "\\\"\\s*:\\s*\\\"((?:\\\\.|[^\\\"])*?)\\\"")
                    .matcher(body);
            if (matcher.find()) {
                return matcher.group(1).replace("\\\"", "\"").replace("\\\\", "\\");
            }
        }
        return null;
    }

    private static String quote(String value) {
        StringBuilder escaped = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            switch (character) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (character < 0x20) escaped.append(String.format("\\u%04x", (int) character));
                    else escaped.append(character);
                }
            }
        }
        return escaped.append('"').toString();
    }

    private static URI uri(String path) {
        String base = System.getProperty("cartmaster.api.base-url",
                System.getenv().getOrDefault("CARTMASTER_API_BASE_URL", "http://localhost:8080"));
        if (path.startsWith("http://") || path.startsWith("https://")) return URI.create(path);
        return URI.create(base.replaceAll("/$", "") + "/" + path.replaceAll("^/", ""));
    }
}
