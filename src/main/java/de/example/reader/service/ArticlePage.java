package de.example.reader.service;

import de.example.reader.ai.ClusterService;

import de.example.reader.repository.ArticleRow;

import java.util.List;
import java.util.Map;

/** Eine Seite der Artikelliste mit den Speicherordnern je Artikel. */
public record ArticlePage(List<ArticleRow> rows, Map<Long, List<Long>> saveFolderIds,
                          Map<Long, ClusterService.ClusterInfo> clusters, String nextCursor) {
}
