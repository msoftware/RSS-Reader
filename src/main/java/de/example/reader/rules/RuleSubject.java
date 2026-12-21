package de.example.reader.rules;

import de.example.reader.domain.Article;
import de.example.reader.domain.ConditionField;
import de.example.reader.domain.Feed;
import org.jsoup.Jsoup;

import java.time.Instant;
import java.util.List;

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
            case CATEGORY, PUBLISHED, READING_TIME -> throw new IllegalArgumentException("Kein Textfeld: " + field);
        };
    }

    private String contentText() {
        if (contentText == null && contentHtml != null) {
            contentText = Jsoup.parseBodyFragment(contentHtml).text();
        }
        return contentText;
    }
}
