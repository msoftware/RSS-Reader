package de.example.reader.video;

import de.example.reader.ai.AiException;
import de.example.reader.ai.AiGateway;
import de.example.reader.ai.AiSettings;
import de.example.reader.ai.AiText;
import de.example.reader.ai.OpenAiCompatibleClient.ChatOptions;
import de.example.reader.ai.OpenAiCompatibleClient.ChatResult;
import de.example.reader.ai.OpenAiCompatibleClient.Message;
import de.example.reader.ai.Prompts;
import de.example.reader.domain.Article;
import de.example.reader.domain.VideoTranscript;
import de.example.reader.domain.VideoTranscriptStatus;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.repository.VideoTranscriptRepository;
import de.example.reader.service.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Stream;

/**
 * Zusammenfassungen neuer YouTube-Videos: Transkript mit yt-dlp holen, mit dem Chat-Modell zusammenfassen und
 * speichern. Läuft im Hintergrund für neue Videos und auf Knopfdruck für ein einzelnes Video.
 */
@Service
public class VideoSummaryService {

    private static final Logger log = LoggerFactory.getLogger(VideoSummaryService.class);

    static final int MAX_TRANSCRIPT_CHARS = 30_000;
    static final int MAX_STORED_CHARS = 200_000;
    static final int MAX_TOKENS = 500;
    static final int MAX_SUMMARY_ATTEMPTS = 3;
    /** Automatische Untertitel entstehen oft erst Stunden nach dem Hochladen. */
    static final Duration MISSING_RETRY = Duration.ofHours(3);
    static final int MAX_MISSING_ATTEMPTS = 4;
    static final Duration FAILED_RETRY = Duration.ofHours(1);
    static final int MAX_FAILED_ATTEMPTS = 3;

    /** Was zu einem Artikel bekannt ist; {@code null}, wenn der Artikel kein YouTube-Video ist. */
    public record VideoState(String videoId, VideoTranscriptStatus status, String summary, String model,
                             Instant summarizedAt, String language, String error) {
    }

    private record ArticleInfo(String link, String title, String source) {
    }

    private final VideoTranscriptRepository transcripts;
    private final ArticleRepository articles;
    private final TranscriptSource source;
    private final YouTubeLinks links;
    private final AiGateway gateway;
    private final Prompts prompts;
    private final VideoProperties properties;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean();
    /**
     * Je Video arbeitet immer nur einer, Hintergrundjob oder Knopfdruck: Beide brauchen bis zu Minuten und würden
     * sonst den Stand des anderen überschreiben oder dieselbe Zusammenfassung zweimal bezahlen.
     */
    private final ReentrantLock[] locks = Stream.generate(ReentrantLock::new).limit(32).toArray(ReentrantLock[]::new);

    public VideoSummaryService(VideoTranscriptRepository transcripts, ArticleRepository articles,
                               TranscriptSource source, YouTubeLinks links, AiGateway gateway, Prompts prompts,
                               VideoProperties properties, TransactionTemplate tx, Clock clock) {
        this.transcripts = transcripts;
        this.articles = articles;
        this.source = source;
        this.links = links;
        this.gateway = gateway;
        this.prompts = prompts;
        this.properties = properties;
        this.tx = tx;
        this.clock = clock;
    }

    /** {@code null}, wenn Video-Zusammenfassungen laufen können, sonst der Grund. */
    public String unavailableReason(AiSettings s) {
        String chat = gateway.availability(s).chatReason();
        if (chat != null) {
            return chat;
        }
        if (!s.features().videoSummaries()) {
            return "Video-Zusammenfassungen: in den KI-Einstellungen ausgeschaltet.";
        }
        return source.unavailableReason();
    }

    /**
     * Ein Durchlauf im Hintergrund: Transkripte neuer Videos und fällige Wiederholungen holen, dann fehlende
     * Zusammenfassungen erzeugen. Liefert die Zahl der neuen Zusammenfassungen.
     */
    public int process() {
        if (!running.compareAndSet(false, true)) {
            return 0;
        }
        try {
            AiSettings s = gateway.settings();
            if (!s.enabled() || !s.features().videoSummaries()) {
                return 0;
            }
            Instant now = clock.instant();
            int batch = properties.batchSize();
            if (source.unavailableReason() == null) {
                for (Object[] row : transcripts.findNewVideos(now.minus(properties.maxAge()), Limit.of(batch))) {
                    fetchNew((Long) row[0], links.videoId((String) row[1]), now);
                }
                for (VideoTranscript due : transcripts.findDueRetries(now, Limit.of(batch))) {
                    retry(due.getArticleId(), now);
                }
            }
            int done = 0;
            if (gateway.availability(s).chatReason() == null) {
                for (VideoTranscript open : transcripts.findUnsummarized(MAX_SUMMARY_ATTEMPTS, Limit.of(batch))) {
                    ReentrantLock lock = lock(open.getArticleId());
                    try {
                        // Neu laden: Die Liste kann inzwischen veraltet sein
                        VideoTranscript t = transcripts.findById(open.getArticleId()).orElse(null);
                        if (t == null || t.getStatus() != VideoTranscriptStatus.OK || t.getSummary() != null) {
                            continue;
                        }
                        try {
                            summarize(t);
                            done++;
                        } catch (AiException e) {
                            t.summaryFailed(e.getMessage());
                            save(t);
                            log.info("Zusammenfassung von Video {} fehlgeschlagen: {}", t.getVideoId(), e.getMessage());
                            if (e.getReason() != AiException.Reason.INVALID_RESPONSE) {
                                break;
                            }
                        }
                    } finally {
                        lock.unlock();
                    }
                }
            }
            return done;
        } finally {
            running.set(false);
        }
    }

    /** Erster Versuch für ein neues Video, sofern es nicht schon jemand von Hand bearbeitet hat. */
    private void fetchNew(Long articleId, Optional<String> videoId, Instant now) {
        ReentrantLock lock = lock(articleId);
        try {
            if (transcripts.existsById(articleId)) {
                return;
            }
            VideoTranscript t = new VideoTranscript(articleId, videoId.orElse(""));
            if (videoId.isEmpty()) {
                t.recordAttempt(VideoTranscriptStatus.FAILED, null, null, "Kein Link auf ein Video.", now, null);
                save(t);
            } else {
                fetchTranscript(t, now);
            }
        } finally {
            lock.unlock();
        }
    }

    /** Fällige Wiederholung, sofern das Transkript inzwischen nicht von Hand geholt wurde. */
    private void retry(Long articleId, Instant now) {
        ReentrantLock lock = lock(articleId);
        try {
            transcripts.findById(articleId)
                    .filter(t -> t.getStatus() != VideoTranscriptStatus.OK)
                    .filter(t -> t.getNextAttemptAt() != null && !t.getNextAttemptAt().isAfter(now))
                    .ifPresent(t -> fetchTranscript(t, now));
        } finally {
            lock.unlock();
        }
    }

    private ReentrantLock lock(Long articleId) {
        ReentrantLock lock = locks[Math.floorMod(articleId.hashCode(), locks.length)];
        lock.lock();
        return lock;
    }

    /** Stand zu einem Artikel; leer, wenn der Artikel kein YouTube-Video ist. */
    public Optional<VideoState> state(Article article) {
        Optional<String> videoId = links.videoId(article.getLink());
        if (videoId.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(transcripts.findById(article.getId()).map(VideoSummaryService::toState)
                .orElse(new VideoState(videoId.get(), null, null, null, null, null, null)));
    }

    /** Zusammenfassungen je Artikel, für Listen. */
    public Map<Long, String> summaries(Collection<Long> articleIds) {
        Map<Long, String> result = new HashMap<>();
        if (articleIds.isEmpty()) {
            return result;
        }
        for (Object[] row : transcripts.findSummaries(articleIds)) {
            result.put((Long) row[0], (String) row[1]);
        }
        return result;
    }

    /** Transkript eines Artikels. */
    public Optional<VideoTranscript> transcript(Long articleId) {
        return transcripts.findById(articleId).filter(t -> t.getStatus() == VideoTranscriptStatus.OK);
    }

    /**
     * Zusammenfassung auf Knopfdruck: holt das Transkript, wenn es noch fehlt, und fasst es zusammen. Eine vorhandene
     * Zusammenfassung wird nur mit {@code again} ersetzt.
     */
    public VideoState summarizeNow(Long articleId, boolean again) {
        AiSettings s = gateway.settings();
        if (!s.features().videoSummaries()) {
            throw new AiException(AiException.Reason.UNAVAILABLE,
                    "Video-Zusammenfassungen sind in den KI-Einstellungen ausgeschaltet.");
        }
        ArticleInfo info = info(articleId);
        String videoId = links.videoId(info.link())
                .orElseThrow(() -> ApiException.unprocessable("Dieser Artikel ist kein YouTube-Video."));
        ReentrantLock lock = lock(articleId);
        try {
            return summarizeNow(articleId, videoId, again);
        } finally {
            lock.unlock();
        }
    }

    private VideoState summarizeNow(Long articleId, String videoId, boolean again) {
        VideoTranscript t = transcripts.findById(articleId).orElseGet(() -> new VideoTranscript(articleId, videoId));
        if (t.getSummary() != null && !again) {
            return toState(t);
        }
        if (t.getStatus() != VideoTranscriptStatus.OK) {
            String reason = source.unavailableReason();
            if (reason != null) {
                throw ApiException.unprocessable(reason);
            }
            fetchTranscript(t, clock.instant());
            if (t.getStatus() != VideoTranscriptStatus.OK) {
                throw ApiException.unprocessable(t.getError());
            }
        }
        t.resetSummaryAttempts();
        try {
            summarize(t);
        } catch (AiException e) {
            t.summaryFailed(e.getMessage());
            save(t);
            throw e;
        }
        return toState(t);
    }

    private void fetchTranscript(VideoTranscript t, Instant now) {
        int attempt = t.getAttempts() + 1;
        try {
            Optional<TranscriptSource.Transcript> transcript = source.fetch(t.getVideoId());
            if (transcript.isPresent()) {
                t.recordAttempt(VideoTranscriptStatus.OK, transcript.get().language(),
                        AiText.truncate(transcript.get().text(), MAX_STORED_CHARS), null, now, null);
            } else {
                t.recordAttempt(VideoTranscriptStatus.MISSING, null, null, "Das Video hat (noch) keine Untertitel.", now,
                        attempt < MAX_MISSING_ATTEMPTS ? now.plus(MISSING_RETRY) : null);
            }
        } catch (TranscriptSource.TranscriptException e) {
            log.info("Transkript für Video {} nicht geholt: {}", t.getVideoId(), e.getMessage());
            t.recordAttempt(VideoTranscriptStatus.FAILED, null, null, e.getMessage(), now,
                    attempt < MAX_FAILED_ATTEMPTS ? now.plus(FAILED_RETRY) : null);
        }
        save(t);
    }

    private void summarize(VideoTranscript t) {
        AiSettings s = gateway.settings();
        ArticleInfo info = info(t.getArticleId());
        List<Message> messages = List.of(
                Message.system(prompts.render("system", Map.of("language", s.language()))),
                Message.user(prompts.render("video-summary", Map.of(
                        "title", Prompts.articleText(info.title()),
                        "source", Prompts.articleText(info.source()),
                        "text", Prompts.articleText(AiText.truncate(t.getTranscript(), MAX_TRANSCRIPT_CHARS))))));
        ChatResult result = gateway.chat(messages, new ChatOptions(MAX_TOKENS, 0.2, false), false);
        String text = result.content() == null ? "" : result.content().strip();
        if (text.isEmpty()) {
            throw new AiException(AiException.Reason.INVALID_RESPONSE, "Das Modell hat keine Zusammenfassung geliefert.");
        }
        t.setSummary(text, s.chatModel(), clock.instant());
        save(t);
    }

    private ArticleInfo info(Long articleId) {
        return tx.execute(status -> {
            Article a = articles.findById(articleId).orElseThrow(() -> ApiException.notFound("Artikel nicht gefunden."));
            return new ArticleInfo(a.getLink(), a.getTitle() == null ? "" : a.getTitle(),
                    a.getFeedTitle() == null ? "" : a.getFeedTitle());
        });
    }

    private void save(VideoTranscript t) {
        try {
            transcripts.save(t);
        } catch (DataIntegrityViolationException e) {
            // Der Artikel wurde inzwischen gelöscht
            log.debug("Transkript für gelöschten Artikel {} verworfen", t.getArticleId());
        }
    }

    private static VideoState toState(VideoTranscript t) {
        return new VideoState(t.getVideoId(), t.getStatus(), t.getSummary(), t.getSummaryModel(), t.getSummarizedAt(),
                t.getLanguage(), t.getSummary() == null
                ? (t.getStatus() == VideoTranscriptStatus.OK ? t.getSummaryError() : t.getError()) : null);
    }
}
