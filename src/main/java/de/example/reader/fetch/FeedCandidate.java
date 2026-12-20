package de.example.reader.fetch;

/** Ein per Autodiscovery gefundener Feed (FA-1.1). */
public record FeedCandidate(String url, String title, String type) {
}
