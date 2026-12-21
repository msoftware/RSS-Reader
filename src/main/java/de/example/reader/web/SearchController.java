package de.example.reader.web;

import de.example.reader.search.SearchQuery;
import de.example.reader.search.SearchResultPage;
import de.example.reader.search.SearchService;
import de.example.reader.web.dto.SearchHitDto;
import de.example.reader.web.dto.SearchResultDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/search")
public class SearchController {

    private final SearchService search;

    public SearchController(SearchService search) {
        this.search = search;
    }

    @GetMapping
    public SearchResultDto search(@RequestParam(required = false) String q,
                                  @RequestParam(required = false) Long feedId,
                                  @RequestParam(required = false) Long feedFolderId,
                                  @RequestParam(defaultValue = "false") boolean unreadOnly,
                                  @RequestParam(defaultValue = "false") boolean starred,
                                  @RequestParam(defaultValue = "relevance") String sort,
                                  @RequestParam(defaultValue = "0") Integer page,
                                  @RequestParam(required = false) Integer size,
                                  @RequestParam(defaultValue = SearchQuery.FULLTEXT) String mode) {
        SearchResultPage result = search.search(new SearchQuery(q, feedId, feedFolderId, unreadOnly, starred, sort,
                page, size, mode));
        List<SearchHitDto> items = result.hits().stream()
                .map(h -> SearchHitDto.of(h.article(),
                        result.saveFolderIds().getOrDefault(h.article().id(), List.of()),
                        h.titleHighlight(), h.summaryHighlight()))
                .toList();
        boolean hasMore = (long) (result.page() + 1) * result.size() < result.total();
        return new SearchResultDto(items, result.total(), result.page(), result.size(), hasMore, result.mode());
    }
}
