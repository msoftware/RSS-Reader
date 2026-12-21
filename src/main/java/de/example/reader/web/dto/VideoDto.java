package de.example.reader.web.dto;

import de.example.reader.video.VideoSummaryService.VideoState;

import java.time.Instant;

/**
 * Stand eines YouTube-Videos: {@code status} ist {@code null} (noch nicht bearbeitet), {@code OK}, {@code MISSING}
 * (keine Untertitel) oder {@code FAILED}; {@code summary} ist die Zusammenfassung des Transkripts.
 */
public record VideoDto(String videoId, String status, String summary, String model, Instant summarizedAt,
                       String language, String error) {

    public static VideoDto of(VideoState s) {
        return s == null ? null : new VideoDto(s.videoId(), s.status() == null ? null : s.status().name(), s.summary(),
                s.model(), s.summarizedAt(), s.language(), s.error());
    }
}
