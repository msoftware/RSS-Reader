package de.example.reader.search;

import java.util.List;
import java.util.Map;

public record SearchResultPage(List<SearchHit> hits, long total, int page, int size,
                               Map<Long, List<Long>> saveFolderIds, String mode) {

    public SearchResultPage(List<SearchHit> hits, long total, int page, int size, Map<Long, List<Long>> saveFolderIds) {
        this(hits, total, page, size, saveFolderIds, SearchQuery.FULLTEXT);
    }
}
