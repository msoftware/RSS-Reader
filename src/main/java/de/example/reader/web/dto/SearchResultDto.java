package de.example.reader.web.dto;

import java.util.List;

/** {@code mode}: tatsächlich genutzte Suche ({@code fulltext} oder {@code hybrid}). */
public record SearchResultDto(List<SearchHitDto> items, long total, int page, int size, boolean hasMore, String mode) {
}
