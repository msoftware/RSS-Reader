package de.example.reader.rules;

import de.example.reader.domain.Article;
import de.example.reader.domain.ConditionField;
import de.example.reader.domain.Feed;
import org.jsoup.Jsoup;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Die Werte eines Artikels, gegen die Regeln geprüft werden. Der Klartext des Inhalts entsteht erst bei Bedarf. */
public final class RuleSubject {

    private final Long feedId;
    private final Long folderId;
    private final String title;
    private final String contentHtml;
    private final String summary;
    private final String author;
    private final String link;
    private final List<String> categories;
    private final Instant publishedAt;
    private final Integer readingTimeMinutes;
    private String contentText;
    /** Antworten des Modells auf KI-Bedingungen, je Beschreibung (FA-E.2.8). */
    private final Map<String, Boolean> aiVerdicts = new HashMap<>();

    public RuleSubject(Long feedId, Long folderId, String title, String contentHtml, String summary, String author,
                       String link, List<String> categories, Instant publishedAt) {
        this(feedId, folderId, title, contentHtml, summary, author, link, categories, publishedAt, null);
    }

    public RuleSubject(Long feedId, Long folderId, String title, String contentHtml, String summary, String author,
                       String link, List<String> categories, Instant publishedAt, Integer readingTimeMinutes) {
        this.feedId = feedId;
        this.folderId = folderId;
        this.title = title;
        this.contentHtml = contentHtml;
        this.summary = summary;
        this.author = author;
        this.link = link;
        this.categories = categories == null ? List.of() : categories;
        this.publishedAt = publishedAt;
        this.readingTimeMinutes = readingTimeMinutes;
    }

    public static RuleSubject of(Article article) {
        Feed feed = article.getFeed();
        return new RuleSubject(feed == null ? null : feed.getId(), feed == null ? null : feed.getFolderId(),
                article.getTitle(), article.getContent(), article.getSummary(), article.getAuthor(), article.getLink(),
                article.getCategoryList(), article.getPublishedAt(), article.getReadingTimeMinutes());
    }

    public Long feedId() {
        return feedId;
    }

    public Long folderId() {
        return folderId;
    }

    public List<String> categories() {
        return categories;
    }

    public Instant publishedAt() {
        return publishedAt;
    }

    public Integer readingTimeMinutes() {
        return readingTimeMinutes;
    }

    /** Text eines Feldes; für {@link ConditionField#CONTENT} der Klartext ohne HTML. */
    public String text(ConditionField field) {
        return switch (field) {
            case TITLE -> title;
            case CONTENT -> contentText();
            case SUMMARY -> summary;
            case AUTHOR -> author;
            case LINK -> link;
            case CATEGORY, PUBLISHED, READING_TIME, AI -> throw new IllegalArgumentException("Kein Textfeld: " + field);
        };
    }

    /** Antwort auf eine KI-Bedingung; {@code null}, wenn das Modell nicht gefragt wurde. */
    public Boolean aiVerdict(String condition) {
        return aiVerdicts.get(condition);
    }

    public void setAiVerdict(String condition, boolean matches) {
        aiVerdicts.put(condition, matches);
    }

    public Map<String, Boolean> aiVerdicts() {
        return aiVerdicts;
    }

    public RuleSubject withAiVerdicts(Map<String, Boolean> verdicts) {
        if (verdicts != null) {
            aiVerdicts.putAll(verdicts);
        }
        return this;
    }

    public String title() {
        return title;
    }

    /** Text für die Prüfung durch das Modell: Zusammenfassung, sonst Anfang des Inhalts. */
    public String aiSnippet(int maxChars) {
        String text = summary == null || summary.isBlank() ? contentText() : Jsoup.parseBodyFragment(summary).text();
        if (text == null) {
            return "";
        }
        text = text.strip();
        return text.length() > maxChars ? text.substring(0, maxChars) : text;
    }

    private String contentText() {
        if (contentText == null && contentHtml != null) {
            contentText = Jsoup.parseBodyFragment(contentHtml).text();
        }
        return contentText;
    }
}
