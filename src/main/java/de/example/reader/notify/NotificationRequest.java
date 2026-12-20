package de.example.reader.notify;

/** Eine von einer Regel ausgelöste Benachrichtigung für einen Artikel. */
public record NotificationRequest(Long articleId, Long ruleId, Integer priority) {
}
