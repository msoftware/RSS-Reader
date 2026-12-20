package de.example.reader.service;

import de.example.reader.domain.Article;

import java.util.List;

/** Ein Artikel mit vollem Inhalt und seinen Speicherordnern. */
public record ArticleDetail(Article article, List<Long> saveFolderIds) {
}
