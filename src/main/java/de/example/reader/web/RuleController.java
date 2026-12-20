package de.example.reader.web;

import de.example.reader.rules.RuleDefinition;
import de.example.reader.rules.RuleService;
import de.example.reader.rules.RuleTestResult;
import de.example.reader.web.dto.Requests;
import de.example.reader.web.dto.Responses;
import de.example.reader.web.dto.RuleDto;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Regeln verwalten (Abschnitt 10.2). */
@RestController
@RequestMapping("/api/rules")
public class RuleController {

    private final RuleService rules;

    public RuleController(RuleService rules) {
        this.rules = rules;
    }

    @GetMapping
    public List<RuleDto> list() {
        return rules.list().stream().map(RuleDto::of).toList();
    }

    @GetMapping("/{id}")
    public RuleDto get(@PathVariable Long id) {
        return RuleDto.of(rules.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RuleDto create(@RequestBody RuleDefinition definition) {
        return RuleDto.of(rules.create(definition));
    }

    /** Nicht angegebene Felder bleiben, angegebene Listen ersetzen die bisherigen. */
    @PatchMapping("/{id}")
    public RuleDto update(@PathVariable Long id, @RequestBody RuleDefinition patch) {
        return RuleDto.of(rules.update(id, patch));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        rules.delete(id);
    }

    @PutMapping("/order")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reorder(@Valid @RequestBody Requests.Ids request) {
        rules.reorder(request.ids());
    }

    /** Entwurf aus dem Editor gegen die letzten 500 Artikel prüfen, ohne ihn zu speichern. */
    @PostMapping("/test")
    public RuleTestResult testDraft(@RequestBody RuleDefinition draft) {
        return rules.test(draft);
    }

    @PostMapping("/{id}/test")
    public RuleTestResult test(@PathVariable Long id) {
        return rules.test(id);
    }

    /** Auf vorhandene Artikel anwenden; mit {@code dryRun=true} nur zählen. */
    @PostMapping("/{id}/apply")
    public Responses.Updated apply(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean dryRun) {
        return new Responses.Updated(rules.apply(id, dryRun));
    }
}
