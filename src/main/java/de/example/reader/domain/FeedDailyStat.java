package de.example.reader.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.LocalDate;

/**
 * Neue und geöffnete Artikel je Abo und Tag (FA-E.8.3). Die Zähler bleiben erhalten, wenn die
 * Aufbewahrungsregel die Artikel selbst löscht.
 */
@Entity
@Table(name = "feed_daily_stat")
@IdClass(FeedDailyStat.Key.class)
public class FeedDailyStat {

    @Id
    @Column(name = "feed_id")
    private Long feedId;

    @Id
    @Column(name = "stat_day")
    private LocalDate day;

    @Column(name = "new_articles", nullable = false)
    private int newArticles;

    @Column(name = "opened_articles", nullable = false)
    private int openedArticles;

    protected FeedDailyStat() {
    }

    public Long getFeedId() {
        return feedId;
    }

    public LocalDate getDay() {
        return day;
    }

    public int getNewArticles() {
        return newArticles;
    }

    public int getOpenedArticles() {
        return openedArticles;
    }

    /** Zusammengesetzter Schlüssel aus Abo und Tag. */
    public record Key(Long feedId, LocalDate day) implements Serializable {
        public Key() {
            this(null, null);
        }
    }
}
