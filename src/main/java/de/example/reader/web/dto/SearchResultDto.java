package de.example.reader.web.dto;

import java.util.List;

public record SearchResultDto(List<SearchHitDto> items, long total, int page, int size, boolean hasMore) {
}
