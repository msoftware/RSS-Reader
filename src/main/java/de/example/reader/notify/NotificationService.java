package de.example.reader.notify;

import de.example.reader.domain.Article;
import de.example.reader.domain.NotificationLog;
import de.example.reader.domain.NotificationStatus;
import de.example.reader.domain.Rule;
import de.example.reader.fetch.TextUtils;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.repository.NotificationLogRepository;
import de.example.reader.repository.RuleRepository;
import de.example.reader.service.ApiException;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Versand von Benachrichtigungen über ntfy (Abschnitt 10.3): Drosselung je Regel mit Sammelnachricht
 * (FA-E.3.4), Ruhezeiten (FA-E.3.6) und Wiederholungen bei Fehlern. Alles läuft nacheinander in einem
 * eigenen Thread, damit die Zählung für die Drosselung stimmt.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final Duration WINDOW = Duration.ofHours(1);
    private static final int BODY_LENGTH = 200;

    /** Ergebnis von „Testnachricht senden“ (FA-E.3.5). */
    public record TestResult(boolean ok, int status, String response) {
    }

    private final NotificationSettingsService settingsService;
    private final NtfyClient client;
    private final NotificationLogRepository logs;
    private final ArticleRepository articles;
    private final RuleRepository rules;
    private final NotificationProperties properties;
    private final Clock clock;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "notifications");
        thread.setDaemon(true);
        return thread;
    });

    public NotificationService(NotificationSettingsService settingsService, NtfyClient client,
                               NotificationLogRepository logs, ArticleRepository articles, RuleRepository rules,
                               NotificationProperties properties, Clock clock) {
        this.settingsService = settingsService;
        this.client = client;
        this.logs = logs;
        this.articles = articles;
        this.rules = rules;
        this.properties = properties;
        this.clock = clock;
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }

    /** Sendet die Benachrichtigungen nach dem Commit der laufenden Transaktion im Hintergrund. */
    public void enqueueAfterCommit(List<NotificationRequest> requests) {
        if (requests.isEmpty()) {
            return;
        }
        List<NotificationRequest> copy = List.copyOf(requests);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    submit(copy);
                }
            });
        } else {
            submit(copy);
        }
    }

    /** Sammelnachrichten im Hintergrund senden (vom Scheduler aufgerufen). */
    public void flushAsync() {
        executor.submit(() -> {
            try {
                flush();
            } catch (RuntimeException e) {
                log.warn("ntfy: Sammelnachrichten fehlgeschlagen: {}", e.getMessage());
            }
        });
    }

    private void submit(List<NotificationRequest> requests) {
        executor.submit(() -> {
            for (NotificationRequest request : requests) {
                try {
                    deliver(request);
                } catch (RuntimeException e) {
                    log.warn("ntfy: Benachrichtigung für Artikel {} fehlgeschlagen: {}", request.articleId(),
                            e.getMessage());
                }
            }
        });
    }

    /** Sendet eine Benachrichtigung sofort oder hält sie wegen Ruhezeit oder Drosselung zurück. */
    public synchronized void deliver(NotificationRequest request) {
        NotificationSettings settings = settingsService.get();
        if (!settings.configured()) {
            return;
        }
        Article article = articles.findAllWithFeed(List.of(request.articleId())).stream().findFirst().orElse(null);
        Rule rule = request.ruleId() == null ? null : rules.findById(request.ruleId()).orElse(null);
        if (article == null) {
            return;
        }
        int priority = request.priority() != null ? request.priority() : settings.defaultPriority();
        Instant now = clock.instant();
        if (priority < 5 && settings.inQuietHours(localTime(now))) {
            logs.save(new NotificationLog(request.ruleId(), article.getId(), now, NotificationStatus.QUIET, priority));
            return;
        }
        if (request.ruleId() != null
                && logs.countSentSince(request.ruleId(), now.minus(WINDOW)) >= properties.hourlyLimit()) {
            logs.save(new NotificationLog(request.ruleId(), article.getId(), now, NotificationStatus.THROTTLED,
                    priority));
            return;
        }
        String feedTitle = article.getFeedTitle();
        String articleTitle = article.getTitle() == null ? "(ohne Titel)" : article.getTitle();
        String title = TextUtils.limit(feedTitle == null ? articleTitle : feedTitle + ": " + articleTitle, 250);
        String body = article.getSummary() != null && !article.getSummary().isBlank()
                ? truncate(article.getSummary(), BODY_LENGTH)
                : truncate(articleTitle, BODY_LENGTH);
        String tags = rule == null ? null : rule.getName().replace(',', ' ');
        NtfyMessage message = new NtfyMessage(title, body, priority, tags,
                settings.clickFor(article.getId(), article.getLink()));
        record(request.ruleId(), article.getId(), now, priority, sendWithRetries(settings, message));
    }

    /**
     * Sendet fällige Sammelnachrichten: nach dem Ende der Ruhezeit eine für alle zurückgehaltenen
     * Artikel, für gedrosselte Regeln eine, sobald die Regel wieder senden darf.
     */
    public synchronized void flush() {
        NotificationSettings settings = settingsService.get();
        if (!settings.configured()) {
            return;
        }
        Instant now = clock.instant();
        if (settings.inQuietHours(localTime(now))) {
            return;
        }
        List<NotificationLog> quiet = logs.findByStatusOrderByIdAsc(NotificationStatus.QUIET);
        if (!quiet.isEmpty()) {
            Map<Long, Integer> perRule = new LinkedHashMap<>();
            quiet.forEach(n -> perRule.merge(n.getRuleId() == null ? -1L : n.getRuleId(), 1, Integer::sum));
            StringBuilder body = new StringBuilder();
            perRule.forEach((ruleId, count) -> body.append(ruleName(ruleId)).append(": ").append(count).append('\n'));
            String title = quiet.size() == 1 ? "1 neuer Artikel während der Ruhezeit"
                    : quiet.size() + " neue Artikel während der Ruhezeit";
            String error = sendWithRetries(settings, new NtfyMessage(title, body.toString().strip(),
                    settings.defaultPriority(), null, settings.appUrl()));
            markAll(quiet, error);
        }

        Map<Long, List<NotificationLog>> throttled = new LinkedHashMap<>();
        for (NotificationLog entry : logs.findByStatusOrderByIdAsc(NotificationStatus.THROTTLED)) {
            throttled.computeIfAbsent(entry.getRuleId(), k -> new ArrayList<>()).add(entry);
        }
        throttled.forEach((ruleId, entries) -> {
            Rule rule = ruleId == null ? null : rules.findById(ruleId).orElse(null);
            if (rule == null) {
                markAll(entries, null);
                return;
            }
            if (logs.countSentSince(ruleId, now.minus(WINDOW)) >= properties.hourlyLimit()) {
                return; // noch gedrosselt
            }
            String title = (entries.size() == 1 ? "1 weiterer Artikel" : entries.size() + " weitere Artikel")
                    + " für „" + rule.getName() + "“";
            String click = settings.appUrl() == null ? null : settings.appUrl() + scopePath(rule);
            String error = sendWithRetries(settings, new NtfyMessage(title, title, settings.defaultPriority(),
                    rule.getName().replace(',', ' '), click));
            markAll(entries, error);
            record(ruleId, null, now, settings.defaultPriority(), error);
        });
    }

    /** „Testnachricht senden“ (FA-E.3.5): einmal senden und die Antwort des Servers zeigen. */
    public TestResult sendTest() {
        NotificationSettings settings = settingsService.get();
        if (!settings.configured()) {
            throw ApiException.badRequest("Bitte zuerst ein Topic eintragen und speichern.");
        }
        try {
            NtfyClient.Response response = client.send(settings, new NtfyMessage("Testnachricht vom RSS Reader",
                    "Die Benachrichtigungen sind richtig eingerichtet.", settings.defaultPriority(), "rss",
                    settings.appUrl()));
            return new TestResult(response.ok(), response.status(), response.body());
        } catch (IOException e) {
            return new TestResult(false, 0, "Server nicht erreichbar: " + e.getMessage());
        }
    }

    /** Liefert {@code null} bei Erfolg, sonst die letzte Fehlermeldung. */
    private String sendWithRetries(NotificationSettings settings, NtfyMessage message) {
        int attempts = properties.maxRetries() + 1;
        String error = null;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            boolean retryable = true;
            try {
                NtfyClient.Response response = client.send(settings, message);
                if (response.ok()) {
                    return null;
                }
                error = "HTTP " + response.status() + ": " + response.body().strip();
                retryable = response.status() >= 500 || response.status() == 429;
            } catch (IOException e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            log.warn("ntfy: Senden fehlgeschlagen (Versuch {}/{}): {}", attempt, attempts, error);
            if (!retryable || attempt == attempts) {
                break;
            }
            sleep(properties.retryDelay().multipliedBy(1L << (attempt - 1)));
        }
        return TextUtils.limit(error, 500);
    }

    private void record(Long ruleId, Long articleId, Instant now, int priority, String error) {
        NotificationLog entry = new NotificationLog(ruleId, articleId, now,
                error == null ? NotificationStatus.SENT : NotificationStatus.FAILED, priority);
        entry.setError(error);
        logs.save(entry);
    }

    private void markAll(List<NotificationLog> entries, String error) {
        for (NotificationLog entry : entries) {
            entry.setStatus(error == null ? NotificationStatus.SUMMARIZED : NotificationStatus.FAILED);
            entry.setError(error);
        }
        logs.saveAll(entries);
    }

    private String ruleName(Long ruleId) {
        return rules.findById(ruleId).map(Rule::getName).orElse("Sonstige");
    }

    private static String scopePath(Rule rule) {
        return switch (rule.getScopeType()) {
            case ALL -> "/";
            case FOLDER -> "/folder/" + rule.getScopeId();
            case FEED -> "/feed/" + rule.getScopeId();
        };
    }

    private LocalTime localTime(Instant now) {
        return now.atZone(properties.zone()).toLocalTime();
    }

    private static String truncate(String text, int max) {
        String clean = text.strip();
        return clean.length() <= max ? clean : TextUtils.limit(clean, max - 1).strip() + "…";
    }

    private static void sleep(Duration delay) {
        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
