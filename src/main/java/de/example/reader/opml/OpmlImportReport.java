package de.example.reader.opml;

import java.util.List;

/**
 * Bericht nach dem OPML-Import (FA-9.3).
 *
 * @param created        Anzahl neu angelegter Abos
 * @param createdFolders neu angelegte Feed-Ordner
 * @param skipped        übersprungene Abos (bereits vorhanden oder doppelt in der Datei)
 * @param failed         fehlerhafte Einträge mit Grund
 */
public record OpmlImportReport(int created, List<String> createdFolders, List<Item> skipped, List<Item> failed) {

    public record Item(String title, String url, String reason) {
    }
}
