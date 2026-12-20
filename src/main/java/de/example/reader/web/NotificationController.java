package de.example.reader.web;

import de.example.reader.notify.NotificationService;
import de.example.reader.notify.NotificationSettingsService;
import de.example.reader.notify.NotificationSettingsUpdate;
import de.example.reader.web.dto.NotificationSettingsDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** ntfy-Einstellungen und Testnachricht (Abschnitt 10.3). */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationSettingsService settings;
    private final NotificationService notifications;

    public NotificationController(NotificationSettingsService settings, NotificationService notifications) {
        this.settings = settings;
        this.notifications = notifications;
    }

    @GetMapping("/settings")
    public NotificationSettingsDto get() {
        return NotificationSettingsDto.of(settings.get());
    }

    /** {@code token} und {@code password}: weglassen = unverändert, leer = entfernen. */
    @PutMapping("/settings")
    public NotificationSettingsDto update(@RequestBody NotificationSettingsUpdate update) {
        return NotificationSettingsDto.of(settings.update(update));
    }

    @PostMapping("/test")
    public NotificationService.TestResult test() {
        return notifications.sendTest();
    }
}
