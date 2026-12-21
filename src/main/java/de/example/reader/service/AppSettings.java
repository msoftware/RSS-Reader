package de.example.reader.service;

/**
 * Einstellungen der Anwendung (Tabelle {@code setting}).
 *
 * @param viewMode               {@code expanded} oder {@code compact} (FA-8.1)
 * @param autoMarkRead           beim Scrollen als gelesen markieren (FA-4.6)
 * @param unreadOnly             Filter „Nur ungelesene“ (FA-3.4)
 * @param sortOrder              {@code newest}, {@code oldest} oder {@code relevance} („Wichtig für dich“, FA-3.4, FA-K.9)
 * @param refreshIntervalMinutes Abrufintervall (FA-2.1)
 * @param retentionDays          Aufbewahrung gelesener Artikel (Abschnitt 3)
 * @param darkMode               dunkles Design
 */
public record AppSettings(
        String viewMode,
        boolean autoMarkRead,
        boolean unreadOnly,
        String sortOrder,
        int refreshIntervalMinutes,
        int retentionDays,
        boolean darkMode,
        boolean showVideoDuration) {

    public static final AppSettings DEFAULTS =
            new AppSettings("expanded", true, true, "newest", 30, 90, false, false);
}
