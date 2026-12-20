package de.example.reader.web;

import de.example.reader.service.ArticleService;
import de.example.reader.service.SaveFolderService;
import de.example.reader.web.dto.Requests;
import de.example.reader.web.dto.SaveFolderDto;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/save-folders")
public class SaveFolderController {

    private final SaveFolderService folders;
    private final ArticleService articles;

    public SaveFolderController(SaveFolderService folders, ArticleService articles) {
        this.folders = folders;
        this.articles = articles;
    }

    @GetMapping
    public List<SaveFolderDto> list() {
        Map<Long, Long> counts = folders.articleCounts();
        return folders.list().stream().map(f -> SaveFolderDto.of(f, counts.getOrDefault(f.getId(), 0L))).toList();
    }

    @GetMapping("/{id}")
    public SaveFolderDto get(@PathVariable Long id) {
        return SaveFolderDto.of(folders.get(id), folders.articleCounts().getOrDefault(id, 0L));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SaveFolderDto create(@Valid @RequestBody Requests.Name request) {
        return SaveFolderDto.of(folders.create(request.name()), 0);
    }

    @PatchMapping("/{id}")
    public SaveFolderDto rename(@PathVariable Long id, @Valid @RequestBody Requests.Name request) {
        return SaveFolderDto.of(folders.rename(id, request.name()), folders.articleCounts().getOrDefault(id, 0L));
    }

    /** Entfernt den Ordner und seine Zuordnungen, die Artikel bleiben bestehen. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        folders.delete(id);
    }

    @DeleteMapping("/{folderId}/articles/{articleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeArticle(@PathVariable Long folderId, @PathVariable Long articleId) {
        articles.removeFromSaveFolder(folderId, articleId);
    }
}
