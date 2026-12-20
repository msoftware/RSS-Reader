package de.example.reader.web;

import de.example.reader.service.FeedFolderService;
import de.example.reader.web.dto.FeedFolderDto;
import de.example.reader.web.dto.Requests;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/feed-folders")
public class FeedFolderController {

    private final FeedFolderService folders;

    public FeedFolderController(FeedFolderService folders) {
        this.folders = folders;
    }

    @GetMapping
    public List<FeedFolderDto> list() {
        return folders.list().stream().map(FeedFolderDto::of).toList();
    }

    @GetMapping("/{id}")
    public FeedFolderDto get(@PathVariable Long id) {
        return FeedFolderDto.of(folders.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FeedFolderDto create(@Valid @RequestBody Requests.Name request) {
        return FeedFolderDto.of(folders.create(request.name()));
    }

    @PatchMapping("/{id}")
    public FeedFolderDto rename(@PathVariable Long id, @Valid @RequestBody Requests.Name request) {
        return FeedFolderDto.of(folders.rename(id, request.name()));
    }

    /** Löscht den Ordner, seine Abos wandern nach „Ohne Ordner“. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        folders.delete(id);
    }

    @PutMapping("/order")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reorder(@Valid @RequestBody Requests.Ids request) {
        folders.reorder(request.ids());
    }
}
