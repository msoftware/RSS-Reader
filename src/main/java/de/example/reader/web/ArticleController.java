package de.example.reader.web;

import de.example.reader.domain.Article;
import de.example.reader.service.ApiException;
import de.example.reader.service.ArticleDetail;
import de.example.reader.service.ArticlePage;
import de.example.reader.service.ArticleQuery;
import de.example.reader.service.ArticleService;
import de.example.reader.web.dto.ArticleDto;
import de.example.reader.web.dto.ArticleListItemDto;
import de.example.reader.web.dto.ArticlePageDto;
import de.example.reader.web.dto.Requests;
import de.example.reader.web.dto.Responses;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

@RestController
@RequestMapping("/api/articles")
public class ArticleController {

    private final ArticleService articles;
    private final JsonMapper jsonMapper;

    public ArticleController(ArticleService articles, JsonMapper jsonMapper) {
        this.articles = articles;
        this.jsonMapper = jsonMapper;
    }

    @GetMapping
    public ArticlePageDto list(@RequestParam(required = false) Long feedId,
                               @RequestParam(required = false) Long feedFolderId,
                               @RequestParam(required = false) Long saveFolderId,
                               @RequestParam(defaultValue = "false") boolean starred,
                               @RequestParam(defaultValue = "false") boolean unreadOnly,
                               @RequestParam(defaultValue = "false") boolean includeHidden,
                               @RequestParam(defaultValue = "newest") String sort,
                               @RequestParam(required = false) String cursor,
                               @RequestParam(required = false) Integer size) {
        ArticlePage page = articles.list(new ArticleQuery(feedId, feedFolderId, saveFolderId, starred, unreadOnly,
                includeHidden, sort, cursor, size));
        List<ArticleListItemDto> items = page.rows().stream()
                .map(r -> ArticleListItemDto.of(r, page.saveFolderIds().getOrDefault(r.id(), List.of())))
                .toList();
        return new ArticlePageDto(items, page.nextCursor());
    }

    @GetMapping("/{id}")
    public ArticleDto get(@PathVariable Long id) {
        ArticleDetail detail = articles.get(id);
        return ArticleDto.of(detail.article(), detail.saveFolderIds());
    }

    /** Lesestatus setzen (FA-4.4). Body {@code {ids, read}}; {@code read} ist standardmäßig {@code true}. */
    @PostMapping(value = "/mark-read", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Responses.Updated markRead(@Valid @RequestBody Requests.MarkRead request) {
        return new Responses.Updated(articles.markRead(request.ids(), request.read() == null || request.read()));
    }

    /** Variante für {@code navigator.sendBeacon} beim Verlassen der Seite (Body als Text). */
    @PostMapping(value = "/mark-read", consumes = MediaType.TEXT_PLAIN_VALUE)
    public Responses.Updated markReadBeacon(@RequestBody String body) {
        Requests.MarkRead request;
        try {
            request = jsonMapper.readValue(body, Requests.MarkRead.class);
        } catch (JacksonException e) {
            throw ApiException.badRequest("Ungültiger Request-Body.");
        }
        if (request.ids() == null) {
            throw ApiException.badRequest("ids fehlt.");
        }
        return markRead(request);
    }

    /** „Alle als gelesen markieren“ für eine Ansicht (FA-4.7). */
    @PostMapping("/mark-all-read")
    public Responses.Updated markAllRead(@Valid @RequestBody Requests.MarkAllRead request) {
        return new Responses.Updated(articles.markAllRead(request.feedId(), request.feedFolderId(), request.before()));
    }

    @PutMapping("/{id}/star")
    public Responses.StarState star(@PathVariable Long id) {
        Article article = articles.star(id, true);
        return new Responses.StarState(id, article.isStarred(), article.getStarredAt());
    }

    @DeleteMapping("/{id}/star")
    public Responses.StarState unstar(@PathVariable Long id) {
        Article article = articles.star(id, false);
        return new Responses.StarState(id, article.isStarred(), article.getStarredAt());
    }

    /** Setzt die komplette Ordnerliste eines Artikels (FA-6.2). */
    @PutMapping("/{id}/save-folders")
    public Responses.SaveFolderIds setSaveFolders(@PathVariable Long id, @Valid @RequestBody Requests.FolderIds request) {
        return new Responses.SaveFolderIds(id, articles.setSaveFolders(id, request.folderIds()));
    }
}
