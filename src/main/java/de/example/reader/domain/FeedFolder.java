package de.example.reader.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

/** Gruppiert Abos in der Seitenleiste (entspricht Kategorien in OPML). */
@Entity
@Table(name = "feed_folder")
public class FeedFolder {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "feed_folder_seq")
    @SequenceGenerator(name = "feed_folder_seq", sequenceName = "feed_folder_seq", allocationSize = 50)
    private Long id;

    @Column(nullable = false, length = 100, unique = true)
    private String name;

    @Column(nullable = false)
    private int position;

    protected FeedFolder() {
    }

    public FeedFolder(String name, int position) {
        this.name = name;
        this.position = position;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }
}
