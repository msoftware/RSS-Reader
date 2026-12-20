package de.example.reader.notify;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Sendet Nachrichten per {@code POST <Server-URL>/<Topic>} (FA-E.3.2). Header mit Zeichen außerhalb von
 * ASCII werden nach RFC 2047 kodiert, wie es ntfy für Titel mit Umlauten vorsieht.
 */
@Component
public class NtfyClient {

    /** Antwort des Servers. */
    public record Response(int status, String body) {

        public boolean ok() {
            return status >= 200 && status < 300;
        }
    }

    private final HttpClient http;
    private final NotificationProperties properties;

    public NtfyClient(NotificationProperties properties) {
        this.properties = properties;
        this.http = HttpClient.newBuilder()
                .connectTimeout(properties.timeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public Response send(NotificationSettings settings, NtfyMessage message) throws IOException {
        URI uri = URI.create(settings.serverUrl() + "/" + URLEncoder.encode(settings.topic(), StandardCharsets.UTF_8));
        HttpRequest.Builder request = HttpRequest.newBuilder(uri)
                .timeout(properties.timeout())
                .header("Content-Type", "text/plain; charset=utf-8")
                .header("Title", header(message.title()))
                .header("Priority", Integer.toString(message.priority()))
                .POST(HttpRequest.BodyPublishers.ofString(message.body() == null ? "" : message.body(),
                        StandardCharsets.UTF_8));
        if (message.tags() != null && !message.tags().isBlank()) {
            request.header("Tags", header(message.tags()));
        }
        if (message.click() != null) {
            request.header("Click", header(message.click()));
        }
        String auth = authorization(settings);
        if (auth != null) {
            request.header("Authorization", auth);
        }
        try {
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            String body = response.body() == null ? "" : response.body();
            return new Response(response.statusCode(), body.length() > 1000 ? body.substring(0, 1000) : body);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Unterbrochen", e);
        }
    }

    static String authorization(NotificationSettings settings) {
        if (settings.token() != null) {
            return "Bearer " + settings.token();
        }
        if (settings.username() != null && settings.password() != null) {
            String raw = settings.username() + ":" + settings.password();
            return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        }
        return null;
    }

    /** Reines ASCII bleibt, sonst RFC 2047 ({@code =?UTF-8?B?…?=}). Zeilenumbrüche werden zu Leerzeichen. */
    static String header(String value) {
        String clean = value.replaceAll("[\\r\\n\\t]+", " ").strip();
        boolean ascii = clean.chars().allMatch(c -> c >= 0x20 && c < 0x7f);
        if (ascii) {
            return clean;
        }
        return "=?UTF-8?B?" + Base64.getEncoder().encodeToString(clean.getBytes(StandardCharsets.UTF_8)) + "?=";
    }
}
