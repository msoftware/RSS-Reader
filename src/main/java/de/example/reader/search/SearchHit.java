package de.example.reader.search;

import de.example.reader.repository.ArticleRow;

/** Ein Treffer mit hervorgehobenen Fundstellen (HTML-kodiert, Fundstellen in {@code <mark>}). */
public record SearchHit(ArticleRow article, String titleHighlight, String summaryHighlight) {
}
