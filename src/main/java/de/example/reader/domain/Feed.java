package de.example.reader.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

import java.time.Instant;

/** Ein abonnierter RSS- oder Atom-Feed. */
@Entity
@Table(name = "feed")
public class Feed {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "feed_seq")
    @SequenceGenerator(name = "feed_seq", sequenceName = "feed_seq", allocationSize = 50)
    private Long id;

    @Column(name = "feed_url", nullable = false, length = 2048, unique = true)
    private String feedUrl;

    @Column(name = "site_url", length = 2048)
    private String siteUrl;

    @Column(length = 500)
    private String title;

    @Column(name = "custom_title", length = 500)
    private String customTitle;

    @Column(length = 2000)
    private String description;

    @Column(name = "favicon_url", length = 2048)
    private String faviconUrl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "folder_id")
    private FeedFolder folder;

    @Column(nullable = false)
    private int position;

    @Column(length = 500)
    private String etag;

    @Column(name = "last_modified", length = 100)
    private String lastModified;

    @Column(name = "last_fetched_at")
    private Instant lastFetchedAt;

    @Column(name = "last_success_at")
    private Instant lastSuccessAt;

    @Column(name = "last_error", length = 2000)
    private String lastError;

    @Column(name = "error_count", nullable = false)
    private int errorCount;

    /** Seit wann der Abruf fehlschlägt, {@code null} wenn der letzte Abruf geklappt hat (FA-E.8.1). */
    @Column(name = "error_since")
    private Instant errorSince;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 5)
    private SourceType sourceType = SourceType.FEED;

    /** Selektoren eines Web-Feeds als JSON (FA-E.5.1). */
    @Column(name = "scraper_config", length = 4000)
    private String scraperConfig;

    /** „Volltext laden“ (FA-K.1, FA-E.6.2). */
    @Column(name = "full_text", nullable = false)
    private boolean fullText;

    @Column(name = "content_selector", length = 500)
    private String contentSelector;

    /** Selektoren für zu entfernende Elemente, durch Zeilenumbruch getrennt. */
    @Column(name = "remove_selectors", length = 2000)
    private String removeSelectors;

    /** Umschreib-Regeln als JSON (FA-E.6.3). */
    @Column(name = "rewrite_rules", length = 8000)
    private String rewriteRules;

    /** Eigenes Abrufintervall, {@code null} = Einstellung der App (FA-E.6.5). */
    @Column(name = "fetch_interval_minutes")
    private Integer fetchIntervalMinutes;

    @Column(name = "user_agent", length = 500)
    private String userAgent;

    @Column(nullable = false)
    private boolean paused;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Feed() {
    }

    public Feed(String feedUrl, Instant createdAt) {
        this.feedUrl = feedUrl;
        this.createdAt = createdAt;
    }

    /** Angezeigt wird {@code customTitle}, sonst {@code title}, sonst die URL. */
    public String getDisplayTitle() {
        if (customTitle != null && !customTitle.isBlank()) {
            return customTitle;
        }
        if (title != null && !title.isBlank()) {
            return title;
        }
        return feedUrl;
    }

    public Long getFolderId() {
        return folder == null ? null : folder.getId();
    }

    public Long getId() {
        return id;
    }

    public String getFeedUrl() {
        return feedUrl;
    }

    public void setFeedUrl(String feedUrl) {
        this.feedUrl = feedUrl;
    }

    public String getSiteUrl() {
        return siteUrl;
    }

    public void setSiteUrl(String siteUrl) {
        this.siteUrl = siteUrl;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getCustomTitle() {
        return customTitle;
    }

    public void setCustomTitle(String customTitle) {
        this.customTitle = customTitle;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getFaviconUrl() {
        return faviconUrl;
    }

    public void setFaviconUrl(String faviconUrl) {
        this.faviconUrl = faviconUrl;
    }

    public FeedFolder getFolder() {
        return folder;
    }

    public void setFolder(FeedFolder folder) {
        this.folder = folder;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }

    public String getEtag() {
        return etag;
    }

    public void setEtag(String etag) {
        this.etag = etag;
    }

    public String getLastModified() {
        return lastModified;
    }

    public void setLastModified(String lastModified) {
        this.lastModified = lastModified;
    }

    public Instant getLastFetchedAt() {
        return lastFetchedAt;
    }

    public void setLastFetchedAt(Instant lastFetchedAt) {
        this.lastFetchedAt = lastFetchedAt;
    }

    public Instant getLastSuccessAt() {
        return lastSuccessAt;
    }

    public void setLastSuccessAt(Instant lastSuccessAt) {
        this.lastSuccessAt = lastSuccessAt;
    }

    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError;
    }

    public int getErrorCount() {
        return errorCount;
    }

    public void setErrorCount(int errorCount) {
        this.errorCount = errorCount;
    }

    public Instant getErrorSince() {
        return errorSince;
    }

    public void setErrorSince(Instant errorSince) {
        this.errorSince = errorSince;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public SourceType getSourceType() {
        return sourceType;
    }

    public void setSourceType(SourceType sourceType) {
        this.sourceType = sourceType;
    }

    public String getScraperConfig() {
        return scraperConfig;
    }

    public void setScraperConfig(String scraperConfig) {
        this.scraperConfig = scraperConfig;
    }

    public boolean isFullText() {
        return fullText;
    }

    public void setFullText(boolean fullText) {
        this.fullText = fullText;
    }

    public String getContentSelector() {
        return contentSelector;
    }

    public void setContentSelector(String contentSelector) {
        this.contentSelector = contentSelector;
    }

    public String getRemoveSelectors() {
        return removeSelectors;
    }

    public void setRemoveSelectors(String removeSelectors) {
        this.removeSelectors = removeSelectors;
    }

    public String getRewriteRules() {
        return rewriteRules;
    }

    public void setRewriteRules(String rewriteRules) {
        this.rewriteRules = rewriteRules;
    }

    public Integer getFetchIntervalMinutes() {
        return fetchIntervalMinutes;
    }

    public void setFetchIntervalMinutes(Integer fetchIntervalMinutes) {
        this.fetchIntervalMinutes = fetchIntervalMinutes;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public boolean isPaused() {
        return paused;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }
}
