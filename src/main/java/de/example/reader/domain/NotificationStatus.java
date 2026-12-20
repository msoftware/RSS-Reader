package de.example.reader.domain;

/** Status eines Eintrags im Benachrichtigungs-Log (Abschnitt 10.3). */
public enum NotificationStatus {
    /** Gesendet (auch Sammelnachrichten). */
    SENT,
    /** Senden nach allen Wiederholungen fehlgeschlagen. */
    FAILED,
    /** Wegen Drosselung zurückgehalten, kommt in eine Sammelnachricht. */
    THROTTLED,
    /** In der Ruhezeit zurückgehalten, kommt in die Sammelnachricht am Ende der Ruhezeit. */
    QUIET,
    /** In einer Sammelnachricht enthalten. */
    SUMMARIZED
}
