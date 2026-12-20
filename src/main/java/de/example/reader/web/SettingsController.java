package de.example.reader.web;

import de.example.reader.service.AppSettings;
import de.example.reader.service.SettingsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final SettingsService settings;

    public SettingsController(SettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    public AppSettings get() {
        return settings.get();
    }

    /** Übernimmt die angegebenen Schlüssel; fehlende bleiben unverändert. */
    @PutMapping
    public AppSettings update(@RequestBody Map<String, Object> changes) {
        return settings.update(changes);
    }
}
