package de.example.reader.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

import java.time.Instant;

/** Vom Nutzer angelegter Ordner, in dem Artikel dauerhaft gespeichert werden. */
@Entity
@Table(name = "save_folder")
public class SaveFolder {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "save_folder_seq")
    @SequenceGenerator(name = "save_folder_seq", sequenceName = "save_folder_seq", allocationSize = 50)
    private Long id;

    @Column(nullable = false, length = 100, unique = true)
    private String name;

    @Column(nullable = false)
    private int position;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SaveFolder() {
    }

    public SaveFolder(String name, int position, Instant createdAt) {
        this.name = name;
        this.position = position;
        this.createdAt = createdAt;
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

    public Instant getCreatedAt() {
        return createdAt;
    }
}
