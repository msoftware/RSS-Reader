package de.example.reader.web.dto;

import java.util.List;

public record ArticlePageDto(List<ArticleListItemDto> items, String nextCursor) {
}
