package de.example.reader.web.dto;

import de.example.reader.ai.ClusterService;

import java.time.Instant;
import java.util.List;

/** Dubletten aus anderen Abos (FA-K.4); {@code sources} sind die anderen Artikel des Clusters. */
public record ArticleClusterDto(Long id, Long leadId, List<Source> sources) {

    public record Source(Long id, Long feedId, String feedTitle, String title, String link, boolean read,
                         Instant publishedAt) {
    }

    public static ArticleClusterDto of(ClusterService.ClusterInfo info) {
        if (info == null) {
            return null;
        }
        return new ArticleClusterDto(info.id(), info.leadId(), info.others().stream()
                .map(m -> new Source(m.id(), m.feedId(), m.feedTitle(), m.title(), m.link(), m.read(), m.publishedAt()))
                .toList());
    }
}
