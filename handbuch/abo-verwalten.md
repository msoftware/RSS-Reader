# Abos verwalten

[← Übersicht](index.md)

## Zweck

Bestehende Abos umbenennen, verschieben, abrufen, einstellen und abbestellen sowie Feed-Ordner organisieren und Abos per OPML importieren/exportieren.

> **Hinweis:** Dieses Kapitel stützt sich auf den Code (`NavFeedItem.vue`, `NavTree.vue`, `FeedSettingsDialog`). *TODO: Screenshot des Abo-Kontextmenüs im Browser ergänzen.*

## Das Kontextmenü eines Abos

**Rechtsklick** (bzw. Long-Press) auf einen Abo-Eintrag in der Seitenleiste öffnet das Kontextmenü mit:

- **Umbenennen** – den Anzeigetitel des Abos ändern.
- **Verschieben** – das Abo in einen anderen (Feed-)Ordner verschieben.
- **Abrufen** – den Feed sofort neu abrufen.
- **Feed-Einstellungen …** – die Einstellungen des Abos öffnen (siehe unten).
- **Bei neuen Artikeln benachrichtigen** – Benachrichtigung für dieses Abo umschalten (Häkchen).
- **Abbestellen** – das Abo (und seine Artikel) entfernen.

### Statussymbole an einem Abo

- **Pause-Symbol** (`pause_circle`): Der Abruf ist pausiert („Abruf pausiert").
- **Warnsymbol** (`warning`): Der Abo-Abruf hatte Fehler; im Tooltip wird der letzte Fehler (`lastError`) gezeigt.
- **Badge:** Anzahl der ungelesenen Artikel.

## Feed-Einstellungen

Über **„Feed-Einstellungen …"** im Kontextmenü lassen sich pro Abo anpassen:

- **Titel** und **Feed-Ordner**
- **Abrufintervall** (abweichend vom globalen Intervall)
- **Abruf pausieren**
- **Eigener User-Agent**
- **Volltext laden** (anstatt nur der Feed-Kurzfassung)
- **Selektor für Haupttext** (CSS-Selektor, um den Artikelvolltext zu bestimmen)
- **Elemente entfernen** (CSS-Selektoren, um Störelemente aus dem Text zu entfernen)
- **Umschreib-Regeln** (regulärer Ausdruck → ersetzen durch)
- **Vorschau** und **„Auf vorhandene anwenden"**

*TODO: Dialog im Browser verifizieren und Screenshot ergänzen.*

## Feed-Ordner

In der Seitenleiste (Abschnitt „Abos") lassen sich **Feed-Ordner** anlegen, umbenennen, löschen und abrufen (per Kontextmenü). Abos per **Drag-and-drop** in einen Ordner verschieben. Ordner lassen auf-/zuklappen. Ist die Seitenleiste ohne Abos, erscheint **„Noch keine Abos."**

> **Nicht verwechseln:** *Feed-Ordner* sortieren **Abos**; *Speicherordner* (Abschnitt „Speicherordner") sammeln **gespeicherte Artikel** (siehe [Artikel speichern](artikel-speichern.md)).

## OPML-Import / -Export

- **Import:** Über das **Menü (⋮)** → „OPML-Import" oder in den **Einstellungen** → Karte „Abos" → „OPML-Import". Datei auswählen und importieren; ein Bericht zeigt, wie viele Abos importiert, als fehlerhaft oder übersprungen wurden.
- **Export:** Über das Menü → „OPML-Export" oder Einstellungen → „OPML-Export" werden alle Abos als OPML-Datei exportiert.

Siehe auch [Fehlermeldungen](fehlermeldungen.md) für OPML-Fehler.

## Mögliche Fehlermeldungen

- **Abo mit Fehlerstatus:** Warnsymbol am Abo; Details im Tooltip und auf der [Statistik-Seite](statistiken.md).
- **OPML-Import:** Fehlerhafte oder übersprungene Einträge werden im Import-Bericht ausgewiesen. *TODO: Berichtsgenauigkeit im Browser prüfen.*

## Siehe auch

- [Abo hinzufügen](abo-hinzufuegen.md)
- [Statistiken](statistiken.md)
- [Einstellungen](einstellungen.md)