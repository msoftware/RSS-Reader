package de.example.reader.web;

import de.example.reader.service.ApiException;
import de.example.reader.video.VideoSummaryService;
import de.example.reader.web.dto.VideoDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Transkript und Zusammenfassung eines YouTube-Videos. */
@RestController
@RequestMapping("/api/articles/{id}/video")
public class VideoController {

    /** Transkript in der Sprache der Untertitelspur. */
    public record TranscriptDto(String language, String text) {
    }

    private final VideoSummaryService videos;

    public VideoController(VideoSummaryService videos) {
        this.videos = videos;
    }

    /** Zusammenfassung jetzt erzeugen; holt bei Bedarf das Transkript. {@code again} ersetzt eine vorhandene. */
    @PostMapping("/summary")
    public VideoDto summarize(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean again) {
        return VideoDto.of(videos.summarizeNow(id, again));
    }

    @GetMapping("/transcript")
    public TranscriptDto transcript(@PathVariable Long id) {
        return videos.transcript(id).map(t -> new TranscriptDto(t.getLanguage(), t.getTranscript()))
                .orElseThrow(() -> ApiException.notFound("Für dieses Video gibt es kein Transkript."));
    }
}
