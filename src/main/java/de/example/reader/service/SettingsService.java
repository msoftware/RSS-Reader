package de.example.reader.service;

import de.example.reader.domain.Setting;
import de.example.reader.repository.SettingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Liest und schreibt die Einstellungen mit Standardwerten und Prüfung der Werte. */
@Service
public class SettingsService {

    static final String VIEW_MODE = "viewMode";
    static final String AUTO_MARK_READ = "autoMarkRead";
    static final String UNREAD_ONLY = "unreadOnly";
    static final String SORT_ORDER = "sortOrder";
    static final String REFRESH_INTERVAL = "refreshIntervalMinutes";
    static final String RETENTION_DAYS = "retentionDays";
    static final String DARK_MODE = "darkMode";
    /** Laufzeit statt Lesezeit bei Videos (FA-E.7.3). */
    static final String SHOW_VIDEO_DURATION = "showVideoDuration";

    private final SettingRepository repository;

    public SettingsService(SettingRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public AppSettings get() {
        Map<String, String> values = new HashMap<>();
        repository.findAll().forEach(s -> values.put(s.getKey(), s.getValue()));
        AppSettings d = AppSettings.DEFAULTS;
        return new AppSettings(
                oneOf(values.get(VIEW_MODE), Set.of("expanded", "compact"), d.viewMode()),
                bool(values.get(AUTO_MARK_READ), d.autoMarkRead()),
                bool(values.get(UNREAD_ONLY), d.unreadOnly()),
                oneOf(values.get(SORT_ORDER), Set.of("newest", "oldest", "relevance"), d.sortOrder()),
                integer(values.get(REFRESH_INTERVAL), d.refreshIntervalMinutes()),
                integer(values.get(RETENTION_DAYS), d.retentionDays()),
                bool(values.get(DARK_MODE), d.darkMode()),
                bool(values.get(SHOW_VIDEO_DURATION), d.showVideoDuration()));
    }

    /** Übernimmt alle bekannten Schlüssel aus {@code changes}; unbekannte führen zu 400. */
    @Transactional
    public AppSettings update(Map<String, Object> changes) {
        for (Map.Entry<String, Object> entry : changes.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            String stored = switch (key) {
                case VIEW_MODE -> requireOneOf(key, value, Set.of("expanded", "compact"));
                case SORT_ORDER -> requireOneOf(key, value, Set.of("newest", "oldest", "relevance"));
                case AUTO_MARK_READ, UNREAD_ONLY, DARK_MODE, SHOW_VIDEO_DURATION -> requireBoolean(key, value);
                case REFRESH_INTERVAL -> requireInt(key, value, 5, 1440);
                case RETENTION_DAYS -> requireInt(key, value, 1, 3650);
                default -> throw ApiException.badRequest("Unbekannte Einstellung: " + key);
            };
            repository.findById(key).ifPresentOrElse(
                    s -> s.setValue(stored),
                    () -> repository.save(new Setting(key, stored)));
        }
        repository.flush();
        return get();
    }

    private static String requireOneOf(String key, Object value, Set<String> allowed) {
        if (value instanceof String s && allowed.contains(s)) {
            return s;
        }
        throw ApiException.badRequest("Ungültiger Wert für " + key + ". Erlaubt: " + String.join(", ", allowed));
    }

    private static String requireBoolean(String key, Object value) {
        if (value instanceof Boolean b) {
            return b.toString();
        }
        throw ApiException.badRequest("Ungültiger Wert für " + key + ". Erwartet: true oder false");
    }

    private static String requireInt(String key, Object value, int min, int max) {
        // Bereich am double prüfen: intValue() macht aus 2^32 + 5 eine 5
        if (value instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue())
                && n.doubleValue() >= min && n.doubleValue() <= max) {
            return Integer.toString(n.intValue());
        }
        throw ApiException.badRequest("Ungültiger Wert für " + key + ". Erlaubt: ganze Zahl von " + min + " bis " + max);
    }

    private static String oneOf(String value, Set<String> allowed, String fallback) {
        return value != null && allowed.contains(value) ? value : fallback;
    }

    private static boolean bool(String value, boolean fallback) {
        return value == null ? fallback : Boolean.parseBoolean(value);
    }

    private static int integer(String value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
