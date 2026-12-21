package de.example.reader.domain;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.hibernate.search.engine.backend.types.Highlightable;
import org.hibernate.search.engine.backend.types.Projectable;
import org.hibernate.search.engine.backend.types.Sortable;
import org.hibernate.search.mapper.pojo.automaticindexing.ReindexOnUpdate;
import org.hibernate.search.mapper.pojo.mapping.definition.annotation.FullTextField;
import org.hibernate.search.mapper.pojo.mapping.definition.annotation.GenericField;
import org.hibernate.search.mapper.pojo.mapping.definition.annotation.Indexed;
import org.hibernate.search.mapper.pojo.mapping.definition.annotation.IndexingDependency;
import org.hibernate.search.mapper.pojo.mapping.definition.annotation.ObjectPath;
import org.hibernate.search.mapper.pojo.mapping.definition.annotation.PropertyValue;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import static de.example.reader.search.GermanAnalysisConfigurer.GERMAN;
import static de.example.reader.search.GermanAnalysisConfigurer.GERMAN_HTML;

/** Ein Eintrag ({@code item} / {@code entry}) eines Feeds. */
@Entity
@Table(name = "article")
@Indexed(index = "article")
public class Article {

    public static final int SUMMARY_MAX_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "article_seq")
    @SequenceGenerator(name = "article_seq", sequenceName = "article_seq", allocationSize = 50)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "feed_id")
    @IndexingDependency(reindexOnUpdate = ReindexOnUpdate.SHALLOW)
    private Feed feed;

    @Column(name = "feed_title_snapshot", length = 500)
    @FullTextField(analyzer = GERMAN)
    private String feedTitleSnapshot;

    @Column(nullable = false, length = 2048)
    private String guid;

    @Column(name = "guid_hash", nullable = false, length = 64, columnDefinition = "char(64)")
    private String guidHash;

    @Column(length = 2048)
    private String link;

    @Column(length = 1000)
    @FullTextField(analyzer = GERMAN, highlightable = Highlightable.ANY, projectable = Projectable.YES)
    private String title;

    @Column(length = 500)
    @FullTextField(analyzer = GERMAN)
    private String author;

    @Column(length = 600)
    @FullTextField(analyzer = GERMAN, highlightable = Highlightable.ANY, projectable = Projectable.YES)
    private String summary;

    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(columnDefinition = "clob")
    @FullTextField(analyzer = GERMAN_HTML)
    private String content;

    @Column(name = "image_url", length = 2048)
    private String imageUrl;

    @Column(name = "published_at", nullable = false)
    @GenericField(sortable = Sortable.YES)
    private Instant publishedAt;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    @Column(nullable = false)
    @GenericField
    private boolean read;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(nullable = false)
    @GenericField
    private boolean starred;

    @Column(name = "starred_at")
    private Instant starredAt;

    /** Von einer Regel ausgeblendet (FA-E.2.3): zählt nicht als ungelesen. */
    @Column(nullable = false)
    private boolean hidden;

    @Column(name = "hidden_by_rule_id")
    private Long hiddenByRuleId;

    /** Dubletten-Cluster aus FA-K.4, sonst {@code null}. */
    @Column(name = "cluster_id")
    private Long clusterId;

    /** Score für „Wichtig für dich“ (FA-K.9); wird nur per SQL vom Ranking geschrieben. */
    @Column(name = "rank_score", insertable = false, updatable = false)
    private Double rankScore;

    /** Unveränderter Inhalt aus dem Feed, falls Einstellungen des Abos ihn verändert haben (FA-E.6.4). */
    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(name = "feed_content", columnDefinition = "clob")
    private String feedContent;

    /** Unveränderter Titel aus dem Feed, falls eine Umschreib-Regel ihn verändert hat. */
    @Column(name = "original_title", length = 1000)
    private String originalTitle;

    /** Zwischenspeicher für „Volltext laden“ (FA-K.1). */
    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(name = "full_text", columnDefinition = "clob")
    private String fullText;

    /** Geschätzte Lesezeit (FA-E.7.1). */
    @Column(name = "reading_time_minutes")
    private Integer readingTimeMinutes;

    /** Laufzeit eines Videos (FA-E.7.3): {@code null} = kein Video, 0 = Dauer unbekannt. */
    @Column(name = "video_duration_seconds")
    private Integer videoDurationSeconds;

    /** Herkunft: aus einem Abo oder über „Seite speichern“ (FA-E.4.3). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 4)
    private ArticleOrigin origin = ArticleOrigin.FEED;

    /** Gespeicherte Seite, die sich nicht laden ließ (FA-E.4.4). */
    @Column(name = "fetch_failed", nullable = false)
    private boolean fetchFailed;

    /** Zuerst aufgeklappt oder im Original geöffnet (FA-E.8.1). */
    @Column(name = "opened_at")
    private Instant openedAt;

    /** Kategorien aus dem Feed, durch Zeilenumbruch getrennt (Bedingung „Kategorie“, FA-E.2.2). */
    @Column(length = 1000)
    private String categories;

    protected Article() {
    }

    public Article(Feed feed, String guid, String guidHash, Instant publishedAt, Instant fetchedAt) {
        this.feed = feed;
        this.feedTitleSnapshot = feed == null ? null : feed.getDisplayTitle();
        this.guid = guid;
        this.guidHash = guidHash;
        this.publishedAt = publishedAt;
        this.fetchedAt = fetchedAt;
    }

    /** ID des Abos im Suchindex, um Treffer nach Abo oder Feed-Ordner filtern zu können. */
    @Transient
    @GenericField(name = "feedId")
    @IndexingDependency(derivedFrom = @ObjectPath(@PropertyValue(propertyName = "feed")),
            reindexOnUpdate = ReindexOnUpdate.SHALLOW)
    public Long getFeedId() {
        return feed == null ? null : feed.getId();
    }

    /** Angezeigter Feed-Name: aktueller Name des Abos oder der Schnappschuss nach dem Abbestellen. */
    @Transient
    public String getFeedTitle() {
        return feed != null ? feed.getDisplayTitle() : feedTitleSnapshot;
    }

    public void markRead(boolean read, Instant now) {
        if (this.read != read) {
            this.read = read;
            this.readAt = read ? now : null;
        }
    }

    public void star(boolean starred, Instant now) {
        if (this.starred != starred) {
            this.starred = starred;
            this.starredAt = starred ? now : null;
        }
    }

    public void hide(Long ruleId) {
        this.hidden = true;
        this.hiddenByRuleId = ruleId;
    }

    public Long getId() {
        return id;
    }

    public Feed getFeed() {
        return feed;
    }

    public void setFeed(Feed feed) {
        this.feed = feed;
    }

    public String getFeedTitleSnapshot() {
        return feedTitleSnapshot;
    }

    public void setFeedTitleSnapshot(String feedTitleSnapshot) {
        this.feedTitleSnapshot = feedTitleSnapshot;
    }

    public String getGuid() {
        return guid;
    }

    public String getGuidHash() {
        return guidHash;
    }

    public String getLink() {
        return link;
    }

    public void setLink(String link) {
        this.link = link;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(Instant publishedAt) {
        this.publishedAt = publishedAt;
    }

    public Instant getFetchedAt() {
        return fetchedAt;
    }

    public boolean isRead() {
        return read;
    }

    public Instant getReadAt() {
        return readAt;
    }

    public boolean isStarred() {
        return starred;
    }

    public Instant getStarredAt() {
        return starredAt;
    }

    public boolean isHidden() {
        return hidden;
    }

    public Long getClusterId() {
        return clusterId;
    }

    public void setClusterId(Long clusterId) {
        this.clusterId = clusterId;
    }

    public Double getRankScore() {
        return rankScore;
    }

    public Long getHiddenByRuleId() {
        return hiddenByRuleId;
    }

    public List<String> getCategoryList() {
        return categories == null || categories.isEmpty() ? List.of() : List.of(categories.split("\n"));
    }

    /** Speichert die Kategorien, gekürzt auf die Spaltenlänge (ganze Einträge). */
    public void setCategoryList(List<String> list) {
        StringBuilder joined = new StringBuilder();
        for (String category : list) {
            String clean = category == null ? "" : category.replace('\n', ' ').strip();
            if (clean.isEmpty() || joined.length() + clean.length() + 1 > 1000) {
                continue;
            }
            if (!joined.isEmpty()) {
                joined.append('\n');
            }
            joined.append(clean);
        }
        this.categories = joined.isEmpty() ? null : joined.toString();
    }

    /** Titel, wie er im Feed stand. */
    public String getSourceTitle() {
        return originalTitle != null ? originalTitle : title;
    }

    /** Inhalt, wie er im Feed stand. */
    public String getSourceContent() {
        return feedContent != null ? feedContent : content;
    }

    /**
     * Übernimmt das Ergebnis der Verarbeitung und merkt sich den Feed-Stand nur, wenn er abweicht.
     */
    public void applyProcessed(String sourceTitle, String sourceContent, String newTitle, String newContent,
                               String newSummary, Integer readingTime) {
        this.title = newTitle;
        this.content = newContent;
        this.summary = newSummary;
        this.originalTitle = Objects.equals(sourceTitle, newTitle) ? null : sourceTitle;
        this.feedContent = Objects.equals(sourceContent, newContent) ? null : sourceContent;
        this.readingTimeMinutes = readingTime;
    }

    public String getFeedContent() {
        return feedContent;
    }

    public String getOriginalTitle() {
        return originalTitle;
    }

    public String getFullText() {
        return fullText;
    }

    public void setFullText(String fullText) {
        this.fullText = fullText;
    }

    public Integer getReadingTimeMinutes() {
        return readingTimeMinutes;
    }

    public void setReadingTimeMinutes(Integer readingTimeMinutes) {
        this.readingTimeMinutes = readingTimeMinutes;
    }

    public Integer getVideoDurationSeconds() {
        return videoDurationSeconds;
    }

    public void setVideoDurationSeconds(Integer videoDurationSeconds) {
        this.videoDurationSeconds = videoDurationSeconds;
    }

    public ArticleOrigin getOrigin() {
        return origin;
    }

    public void setOrigin(ArticleOrigin origin) {
        this.origin = origin;
    }

    public boolean isPage() {
        return origin == ArticleOrigin.PAGE;
    }

    public boolean isFetchFailed() {
        return fetchFailed;
    }

    public void setFetchFailed(boolean fetchFailed) {
        this.fetchFailed = fetchFailed;
    }

    public Instant getOpenedAt() {
        return openedAt;
    }

    public void setOpenedAt(Instant openedAt) {
        this.openedAt = openedAt;
    }
}
