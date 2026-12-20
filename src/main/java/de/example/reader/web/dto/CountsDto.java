package de.example.reader.web.dto;

import java.util.Map;

public record CountsDto(long total, long starred, Map<Long, Long> feeds, Map<Long, Long> folders) {
}
