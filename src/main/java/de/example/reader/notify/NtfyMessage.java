package de.example.reader.notify;

/** Eine Nachricht an ntfy (FA-E.3.2). {@code click} und {@code tags} dürfen fehlen. */
public record NtfyMessage(String title, String body, int priority, String tags, String click) {
}
