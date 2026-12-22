package de.example.reader.ai;

import de.example.reader.domain.Setting;
import de.example.reader.notify.SecretCipher;
import de.example.reader.repository.SettingRepository;
import de.example.reader.service.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Liest und speichert die KI-Einstellungen in der Tabelle {@code setting} unter {@code ai.} (Abschnitt 9). */
@Service
public class AiSettingsService {

    /** Wird nach jedem Speichern veröffentlicht. */
    public record SettingsChanged() {
    }

    private static final Logger log = LoggerFactory.getLogger(AiSettingsService.class);
    static final String PREFIX = "ai.";
    static final String ENABLED = PREFIX + "enabled";
    static final String CHAT_URL = PREFIX + "chatBaseUrl";
    static final String CHAT_KEY = PREFIX + "chatApiKey";
    static final String CHAT_MODEL = PREFIX + "chatModel";
    static final String CHEAP_MODEL = PREFIX + "cheapModel";
    static final String EMB_URL = PREFIX + "embeddingBaseUrl";
    static final String EMB_KEY = PREFIX + "embeddingApiKey";
    static final String EMB_MODEL = PREFIX + "embeddingModel";
    public static final String EMB_DIMENSIONS = PREFIX + "embeddingDimensions";
    static final String REFERER = PREFIX + "referer";
    static final String APP_TITLE = PREFIX + "appTitle";
    static final String CHAT_TIMEOUT = PREFIX + "chatTimeoutSeconds";
    static final String EMB_TIMEOUT = PREFIX + "embeddingTimeoutSeconds";
    static final String DAILY_LIMIT = PREFIX + "dailyChatLimit";
    static final String LANGUAGE = PREFIX + "language";
    static final String DUP_THRESHOLD = PREFIX + "duplicateThreshold";
    static final String FEATURE = PREFIX + "feature.";
    static final String AUTH_ERROR = PREFIX + "authError";

    public static final int MAX_DIMENSIONS = 4096;

    private final SettingRepository repository;
    private final SecretCipher cipher;
    private final ApplicationEventPublisher events;

    public AiSettingsService(SettingRepository repository, SecretCipher cipher, ApplicationEventPublisher events) {
        this.repository = repository;
        this.cipher = cipher;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public AiSettings get() {
        Map<String, String> v = new HashMap<>();
        repository.findAll().forEach(s -> {
            if (s.getKey().startsWith(PREFIX)) {
                v.put(s.getKey(), s.getValue());
            }
        });
        return new AiSettings(
                Boolean.parseBoolean(v.get(ENABLED)),
                v.getOrDefault(CHAT_URL, AiSettings.DEFAULT_BASE_URL),
                decrypt(v.get(CHAT_KEY)),
                v.get(CHAT_MODEL),
                v.get(CHEAP_MODEL),
                v.get(EMB_URL),
                decrypt(v.get(EMB_KEY)),
                v.get(EMB_MODEL),
                parseInt(v.get(EMB_DIMENSIONS), AiSettings.DEFAULT_DIMENSIONS),
                v.get(REFERER),
                v.get(APP_TITLE),
                parseInt(v.get(CHAT_TIMEOUT), 60),
                parseInt(v.get(EMB_TIMEOUT), 30),
                parseInt(v.get(DAILY_LIMIT), 200),
                v.getOrDefault(LANGUAGE, "Deutsch"),
                parseDouble(v.get(DUP_THRESHOLD), AiSettings.DEFAULT_DUPLICATE_THRESHOLD),
                new AiFeatures(
                        feature(v, "embeddings"), feature(v, "summary"), feature(v, "duplicates"),
                        feature(v, "semanticSearch"), feature(v, "similar"), feature(v, "folderSuggestions"),
                        feature(v, "digest"), feature(v, "ranking"), feature(v, "ask"), feature(v, "filterRules"),
                        feature(v, "translation"), feature(v, "readAloud"),
                        feature(v, "videoSummaries"), feature(v, "authorship")),
                v.get(AUTH_ERROR));
    }

    @Transactional
    public AiSettings update(AiSettingsUpdate u) {
        String chatUrl = blank(u.chatBaseUrl()) ? AiSettings.DEFAULT_BASE_URL : baseUrl(u.chatBaseUrl(), "Basis-URL Chat");
        String embUrl = blank(u.embeddingBaseUrl()) ? null : baseUrl(u.embeddingBaseUrl(), "Basis-URL Embeddings");
        int dimensions = range(u.embeddingDimensions(), AiSettings.DEFAULT_DIMENSIONS, 1, MAX_DIMENSIONS,
                "Embedding-Dimensionen");
        int chatTimeout = range(u.chatTimeoutSeconds(), 60, 5, 600, "Timeout Chat");
        int embTimeout = range(u.embeddingTimeoutSeconds(), 30, 5, 600, "Timeout Embeddings");
        int limit = range(u.dailyChatLimit(), 200, 1, 100_000, "Tageslimit");
        double threshold = u.duplicateThreshold() == null ? AiSettings.DEFAULT_DUPLICATE_THRESHOLD : u.duplicateThreshold();
        if (threshold < 0.5 || threshold > 0.999) {
            throw ApiException.badRequest("Die Schwelle für Dubletten muss zwischen 0,5 und 0,999 liegen.");
        }
        String language = blank(u.language()) ? "Deutsch" : text(u.language(), 50, "Die Ausgabesprache");
        AiFeatures features = u.features() == null ? AiFeatures.NONE : u.features();

        put(ENABLED, Boolean.toString(u.enabled() != null && u.enabled()));
        put(CHAT_URL, chatUrl);
        put(CHAT_MODEL, model(u.chatModel()));
        put(CHEAP_MODEL, model(u.cheapModel()));
        put(EMB_URL, embUrl);
        put(EMB_MODEL, model(u.embeddingModel()));
        put(EMB_DIMENSIONS, Integer.toString(dimensions));
        put(REFERER, blank(u.referer()) ? null : header(u.referer(), 500, "Der Header HTTP-Referer"));
        put(APP_TITLE, blank(u.appTitle()) ? null : header(u.appTitle(), 100, "Der Header X-OpenRouter-Title"));
        put(CHAT_TIMEOUT, Integer.toString(chatTimeout));
        put(EMB_TIMEOUT, Integer.toString(embTimeout));
        put(DAILY_LIMIT, Integer.toString(limit));
        put(LANGUAGE, language);
        put(DUP_THRESHOLD, Double.toString(threshold));
        put(FEATURE + "embeddings", Boolean.toString(features.embeddings()));
        put(FEATURE + "summary", Boolean.toString(features.summary()));
        put(FEATURE + "duplicates", Boolean.toString(features.duplicates()));
        put(FEATURE + "semanticSearch", Boolean.toString(features.semanticSearch()));
        put(FEATURE + "similar", Boolean.toString(features.similar()));
        put(FEATURE + "folderSuggestions", Boolean.toString(features.folderSuggestions()));
        put(FEATURE + "digest", Boolean.toString(features.digest()));
        put(FEATURE + "ranking", Boolean.toString(features.ranking()));
        put(FEATURE + "ask", Boolean.toString(features.ask()));
        put(FEATURE + "filterRules", Boolean.toString(features.filterRules()));
        put(FEATURE + "translation", Boolean.toString(features.translation()));
        put(FEATURE + "readAloud", Boolean.toString(features.readAloud()));
        put(FEATURE + "videoSummaries", Boolean.toString(features.videoSummaries()));
        put(FEATURE + "authorship", Boolean.toString(features.authorship()));
        putSecret(CHAT_KEY, u.chatApiKey());
        putSecret(EMB_KEY, u.embeddingApiKey());
        // Nach 401/403 bleibt die KI aus, bis der Nutzer die Einstellungen ändert (Abschnitt 9, Sicherheit)
        put(AUTH_ERROR, null);
        repository.flush();
        // Neue Vektoren berechnet der Hintergrund-Job: er sucht Artikel ohne Vektor zum aktuellen Modell
        events.publishEvent(new SettingsChanged());
        return get();
    }

    /** Merkt sich einen Anmeldefehler (401/403); die KI-Funktionen sind dann aus. */
    @Transactional
    public void markAuthError(String message) {
        put(AUTH_ERROR, message.length() > 500 ? message.substring(0, 500) : message);
    }

    @Transactional
    public void clearAuthError() {
        put(AUTH_ERROR, null);
    }

    private void putSecret(String key, String value) {
        if (value == null) {
            return;
        }
        if (value.length() > 500) {
            throw ApiException.badRequest("Ein API-Schlüssel darf höchstens 500 Zeichen lang sein.");
        }
        put(key, value.isBlank() ? null : cipher.encrypt(value.strip()));
    }

    private void put(String key, String value) {
        if (value == null) {
            repository.findById(key).ifPresent(repository::delete);
            return;
        }
        repository.findById(key).ifPresentOrElse(s -> s.setValue(value), () -> repository.save(new Setting(key, value)));
    }

    private String decrypt(String stored) {
        if (stored == null) {
            return null;
        }
        try {
            return cipher.decrypt(stored);
        } catch (IllegalStateException e) {
            log.warn("Gespeicherter API-Schlüssel ist nicht lesbar (anderer Schlüssel?) und wird ignoriert");
            return null;
        }
    }

    /**
     * Basis-URL ohne abschließenden Schrägstrich. {@code https} ist Pflicht, außer für lokale Server
     * wie Ollama oder LM Studio.
     */
    static String baseUrl(String value, String label) {
        String url = value.strip();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost() == null ? null : uri.getHost().toLowerCase(Locale.ROOT);
            if (host != null && url.length() <= 500 && uri.getQuery() == null && uri.getUserInfo() == null) {
                if (scheme.equals("https") || scheme.equals("http") && isLocal(host)) {
                    return url;
                }
                if (scheme.equals("http")) {
                    throw ApiException.badRequest(label + " muss https verwenden (http nur für localhost).");
                }
            }
        } catch (URISyntaxException e) {
            // unten
        }
        throw ApiException.badRequest("Ungültige " + label + ". Erwartet: https://…");
    }

    static boolean isLocal(String host) {
        return host.equals("localhost") || host.endsWith(".localhost") || host.equals("127.0.0.1")
                || host.equals("[::1]") || host.equals("::1");
    }

    private static String model(String value) {
        return blank(value) ? null : text(value, 200, "Ein Modellname");
    }

    private static String text(String value, int max, String label) {
        String clean = value.strip();
        if (clean.length() > max) {
            throw ApiException.badRequest(label + " darf höchstens " + max + " Zeichen lang sein.");
        }
        if (clean.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
            throw ApiException.badRequest(label + " enthält Steuerzeichen.");
        }
        return clean;
    }

    private static String header(String value, int max, String label) {
        String clean = text(value, max, label);
        if (clean.chars().anyMatch(c -> c > 0x7e)) {
            throw ApiException.badRequest(label + " darf nur ASCII-Zeichen enthalten.");
        }
        return clean;
    }

    private static int range(Integer value, int fallback, int min, int max, String label) {
        int v = value == null ? fallback : value;
        if (v < min || v > max) {
            throw ApiException.badRequest(label + ": erlaubt sind " + min + " bis " + max + ".");
        }
        return v;
    }

    private static boolean feature(Map<String, String> v, String name) {
        return Boolean.parseBoolean(v.get(FEATURE + name));
    }

    private static int parseInt(String value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static double parseDouble(String value, double fallback) {
        try {
            return value == null ? fallback : Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
