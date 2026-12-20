package de.example.reader.notify;

import de.example.reader.domain.Setting;
import de.example.reader.repository.SettingRepository;
import de.example.reader.service.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Liest und speichert die ntfy-Einstellungen in der Tabelle {@code setting} (FA-E.3.1). */
@Service
public class NotificationSettingsService {

    private static final Logger log = LoggerFactory.getLogger(NotificationSettingsService.class);
    private static final Pattern TOPIC = Pattern.compile("[-_A-Za-z0-9]{1,64}");
    private static final String PREFIX = "ntfy.";
    static final String SERVER_URL = PREFIX + "serverUrl";
    static final String TOPIC_KEY = PREFIX + "topic";
    static final String TOKEN = PREFIX + "token";
    static final String USERNAME = PREFIX + "username";
    static final String PASSWORD = PREFIX + "password";
    static final String PRIORITY = PREFIX + "defaultPriority";
    static final String APP_URL = PREFIX + "appUrl";
    static final String CLICK_TARGET = PREFIX + "clickTarget";
    static final String QUIET_ENABLED = PREFIX + "quietHoursEnabled";
    static final String QUIET_START = PREFIX + "quietStart";
    static final String QUIET_END = PREFIX + "quietEnd";

    private final SettingRepository repository;
    private final SecretCipher cipher;

    public NotificationSettingsService(SettingRepository repository, SecretCipher cipher) {
        this.repository = repository;
        this.cipher = cipher;
    }

    @Transactional(readOnly = true)
    public NotificationSettings get() {
        Map<String, String> v = new HashMap<>();
        repository.findAll().forEach(s -> {
            if (s.getKey().startsWith(PREFIX)) {
                v.put(s.getKey(), s.getValue());
            }
        });
        return new NotificationSettings(
                v.getOrDefault(SERVER_URL, NotificationSettings.DEFAULT_SERVER),
                v.get(TOPIC_KEY),
                decrypt(v.get(TOKEN)),
                v.get(USERNAME),
                decrypt(v.get(PASSWORD)),
                parseInt(v.get(PRIORITY), 3),
                v.get(APP_URL),
                "app".equals(v.get(CLICK_TARGET)) ? "app" : "original",
                Boolean.parseBoolean(v.get(QUIET_ENABLED)),
                parseTime(v.get(QUIET_START), LocalTime.of(22, 0)),
                parseTime(v.get(QUIET_END), LocalTime.of(7, 0)));
    }

    @Transactional
    public NotificationSettings update(NotificationSettingsUpdate u) {
        String serverUrl = blank(u.serverUrl()) ? NotificationSettings.DEFAULT_SERVER : httpUrl(u.serverUrl(), "Server-URL");
        String topic = blank(u.topic()) ? null : u.topic().strip();
        if (topic != null && !TOPIC.matcher(topic).matches()) {
            throw ApiException.badRequest("Das Topic darf nur Buchstaben, Ziffern, - und _ enthalten (höchstens 64 Zeichen).");
        }
        String username = blank(u.username()) ? null : u.username().strip();
        if (username != null && username.length() > 100) {
            throw ApiException.badRequest("Der Benutzername darf höchstens 100 Zeichen lang sein.");
        }
        int priority = u.defaultPriority() == null ? 3 : u.defaultPriority();
        if (priority < 1 || priority > 5) {
            throw ApiException.badRequest("Die Priorität muss zwischen 1 und 5 liegen.");
        }
        String appUrl = blank(u.appUrl()) ? null : httpUrl(u.appUrl(), "App-Adresse");
        String clickTarget = u.clickTarget() == null ? "original" : u.clickTarget();
        if (!clickTarget.equals("original") && !clickTarget.equals("app")) {
            throw ApiException.badRequest("clickTarget muss original oder app sein.");
        }
        LocalTime start = time(u.quietStart(), LocalTime.of(22, 0));
        LocalTime end = time(u.quietEnd(), LocalTime.of(7, 0));

        put(SERVER_URL, serverUrl);
        put(TOPIC_KEY, topic);
        put(USERNAME, username);
        put(PRIORITY, Integer.toString(priority));
        put(APP_URL, appUrl);
        put(CLICK_TARGET, clickTarget);
        put(QUIET_ENABLED, Boolean.toString(u.quietHoursEnabled() != null && u.quietHoursEnabled()));
        put(QUIET_START, start.toString());
        put(QUIET_END, end.toString());
        putSecret(TOKEN, u.token());
        putSecret(PASSWORD, u.password());
        repository.flush();
        return get();
    }

    private void putSecret(String key, String value) {
        if (value == null) {
            return; // unverändert
        }
        if (value.length() > 500) {
            throw ApiException.badRequest("Zugangsdaten dürfen höchstens 500 Zeichen lang sein.");
        }
        put(key, value.isEmpty() ? null : cipher.encrypt(value));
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
            log.warn("Gespeicherte ntfy-Zugangsdaten sind nicht lesbar (anderer Schlüssel?) und werden ignoriert");
            return null;
        }
    }

    private static String httpUrl(String value, String label) {
        String url = value.strip();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if ((scheme.equals("http") || scheme.equals("https")) && uri.getHost() != null && url.length() <= 500) {
                return url;
            }
        } catch (URISyntaxException e) {
            // unten
        }
        throw ApiException.badRequest("Ungültige " + label + ". Erwartet: http(s)://…");
    }

    private static LocalTime time(String value, LocalTime fallback) {
        if (blank(value)) {
            return fallback;
        }
        try {
            return LocalTime.parse(value.strip());
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest("Ungültige Uhrzeit: " + value + ". Erwartet: HH:mm");
        }
    }

    private static LocalTime parseTime(String value, LocalTime fallback) {
        try {
            return value == null ? fallback : LocalTime.parse(value);
        } catch (DateTimeParseException e) {
            return fallback;
        }
    }

    private static int parseInt(String value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
