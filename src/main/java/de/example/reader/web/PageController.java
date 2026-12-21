package de.example.reader.web;

import de.example.reader.service.ArticleDetail;
import de.example.reader.service.PageService;
import de.example.reader.web.dto.ArticleDto;
import de.example.reader.web.dto.Requests;
import de.example.reader.fetch.FeedCandidate;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Beliebige Webseiten speichern (Abschnitt 10.4). */
@RestController
@RequestMapping("/api/pages")
public class PageController {

    /** Antwort auf „Seite speichern“. */
    public record SavedPageDto(ArticleDto page, boolean existing, String error, List<FeedCandidate> feeds) {
    }

    private final PageService pages;

    public PageController(PageService pages) {
        this.pages = pages;
    }

    /** 201 für eine neue Seite, 200 wenn sie schon gespeichert war. */
    @PostMapping
    public ResponseEntity<SavedPageDto> save(@Valid @RequestBody Requests.SavePage request) {
        PageService.SaveResult result = pages.save(request.url(), request.title(), request.saveFolderIds());
        ArticleDetail detail = result.page();
        SavedPageDto body = new SavedPageDto(ArticleDto.of(detail.article(), detail.saveFolderIds()),
                result.existing(), result.error(), result.feeds());
        return ResponseEntity.status(result.existing() ? HttpStatus.OK : HttpStatus.CREATED).body(body);
    }

    @PostMapping("/{id}/refetch")
    public ArticleDto refetch(@PathVariable Long id) {
        ArticleDetail detail = pages.refetch(id);
        return ArticleDto.of(detail.article(), detail.saveFolderIds());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        pages.delete(id);
    }
}
