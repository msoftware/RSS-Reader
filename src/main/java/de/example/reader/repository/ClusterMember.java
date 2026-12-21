package de.example.reader.repository;

import java.time.Instant;

/** Artikel eines Dubletten-Clusters (FA-K.4). */
public record ClusterMember(Long id, Long clusterId, Long feedId, String feedTitle, String title, String link,
                            boolean read, Instant publishedAt) {
}
