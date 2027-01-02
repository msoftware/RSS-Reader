# Abos verwalten

[← Übersicht](index.md)

## Zweck

Bestehende Abos umbenennen, verschieben, abrufen, einstellen und abbestellen sowie Feed-Ordner organisieren und Abos per OPML importieren/exportieren.

> **Hinweis:** Dieses Kapitel stützt sich auf den Quellcode (`NavFeedItem.vue`, `NavTree.vue`, `FeedSettingsDialog.vue`); Menü und Dialoge sind daher in ihrer exakten Struktur dokumentiert.

## Das Kontextmenü eines Abos

**Rechtsklick** (bzw. Long-Press) auf einen Abo-Eintrag in der Seitenleiste öffnet das Kontextmenü mit:

- **Umbenennen** – den Anzeigetitel des Abos ändern.
- **Verschieben** – das Abo in einen anderen (Feed-)Ordner verschieben.
- **Abrufen** – den Feed sofort neu abrufen.
- **Feed-Einstellungen …** – die Einstellungen des Abos öffnen (siehe unten).
- **Bei neuen Artikeln benachrichtigen** – Benachrichtigung für dieses Abo umschalten (Häkchen). Intern legt die App dafür eine Regel ohne Bedingung mit der Aktion „Benachrichtigung senden“ für dieses Abo an (Name „Neue Artikel: …“; Quelle: `RuleService.java`). Bestätigung: „Benachrichtigung für das Abo eingeschaltet/ausgeschaltet“.
- **Abbestellen** – entfernt das Abo. Die Rückfrage „Abo abbestellen?“ warnt: „⟨Name⟩ wird abbestellt. Artikel mit Stern oder in einem Speicherordner bleiben erhalten.“ (Buttons: „Abbrechen“, „Abbestellen“).

![Kontextmenü eines Abos mit den Einträgen Umbenennen, Verschieben, Abrufen, Feed-Einstellungen, Bei neuen Artikeln benachrichtigen und Abbestellen](images/21-kontextmenue-abo.jpeg)

### Statussymbole an einem Abo

- **Pause-Symbol** (`pause_circle`): Der Abruf ist pausiert („Abruf pausiert").
- **Warnsymbol** (`warning`): Der Abo-Abruf hatte Fehler; im Tooltip wird der letzte Fehler (`lastError`) gezeigt.
- **Badge:** Anzahl der ungelesenen Artikel.

## Feed-Einstellungen

Über **„Feed-Einstellungen …"** im Kontextmenü öffnet sich ein Dialog mit vier Reitern (der letzte nur bei Web-Feeds):

**Reiter „Allgemein"**
- **Titel** (Hinweis: „leer = Titel aus dem Feed") und **Feed-Ordner**
- **Abrufintervall**: „Standard (Einstellung der App)", „15 Min.", „30 Min.", „1 Std.", „3 Std.", „6 Std.", „24 Std.", „1 Tag", „2 Tage", „3 Tage", „1 Woche"
- **Eigener User-Agent** (Hinweis: „leer = User-Agent der App")
- Schalter **„Abruf pausieren"**: „Pausierte Abos werden nur abgerufen, wenn du „Abrufen" im Kontextmenü wählst."
- Darunter: die **Adresse** (schreibgeschützt)

**Reiter „Inhalt"**
- Schalter **„Volltext laden"**: „Lädt bei neuen Artikeln die Originalseite und übernimmt deren Haupttext. Hilft bei Feeds, die nur einen Anriss liefern."
- **Selektor für Haupttext** (nur aktiv, wenn „Volltext laden" an ist)
- **Elemente entfernen** (CSS-Selektoren, einer pro Zeile, z. B. `.ad, .newsletter-box`)

**Reiter „Umschreib-Regeln"**
- Regeln werden der Reihe nach ausgeführt; Typ wählbar: **„Element entfernen"**, **„Text ersetzen"** (Ziel Titel/Inhalt, regulärer Ausdruck, Ersetzung mit `$1` für Gruppen), **„Bild oben einfügen"** (fügt das Bild aus enclosure/media:thumbnail oben ein). Bis zu 20 Regeln, umsortierbar.

**Reiter „Webseite"** (nur bei Web-Feeds): dieselbe Selektor-Maske wie beim Hinzufügen (siehe [Abo hinzufügen](abo-hinzufuegen.md)).

Unten: **„Vorschau"** (Vorher/Nachher am neuesten Artikel), **„Auf vorhandene anwenden"**, **„Abbrechen"** und **„Speichern"**.

![Feed-Einstellungen-Dialog mit den Reitern Allgemein, Inhalt und Umschreib-Regeln](images/22-feed-einstellungen-dialog.jpeg)

## Feed-Ordner

In der Seitenleiste (Abschnitt „Abos") lassen sich **Feed-Ordner** anlegen, umbenennen, löschen und abrufen (Menüeinträge: „Umbenennen“, „Abrufen“, „Löschen“; Quelle: `NavTree.vue`). Abos per **Drag-and-drop** in einen Ordner verschieben. Ordner lassen auf-/zuklappen. Ist die Seitenleiste ohne Abos, erscheint **„Noch keine Abos."**

![Kontextmenü eines Feed-Ordners mit den Einträgen Umbenennen, Abrufen und Löschen](images/26-kontextmenue-feedordner.jpeg)

> **Nicht verwechseln:** *Feed-Ordner* sortieren **Abos**; *Speicherordner* (Abschnitt „Speicherordner") sammeln **gespeicherte Artikel** (siehe [Artikel speichern](artikel-speichern.md)).

## OPML-Import / -Export

- **Import:** Über das **Menü (⋮)** → „OPML-Import" oder in den **Einstellungen** → Karte „Abos" → „OPML-Import". Datei auswählen und importieren; ein Bericht zeigt, wie viele Abos importiert, als fehlerhaft oder übersprungen wurden.
- **Export:** Über das Menü → „OPML-Export" oder Einstellungen → „OPML-Export" werden alle Abos als OPML-Datei exportiert.

![OPML-Import-Dialog mit Datei-Auswahl und Hinweis zur Höchstgröße von 5 MB](images/23-opml-import-dialog.jpeg)

Siehe auch [Fehlermeldungen](fehlermeldungen.md) für OPML-Fehler.

## Mögliche Fehlermeldungen

- **Abo mit Fehlerstatus:** Warnsymbol am Abo; Details im Tooltip und auf der [Statistik-Seite](statistiken.md).
- **OPML-Import:** Der Bericht zeigt: „X neue Abos importiert, Y übersprungen, Z fehlerhaft." plus neu angelegte Feed-Ordner. Übersprungene Einträge haben den Grund „Bereits abonniert"; fehlerhafte Einträge zeigen den Grund (z. B. „Adresse ist zu lang." oder die Abrufmeldung).

## Siehe auch

- [Abo hinzufügen](abo-hinzufuegen.md)
- [Statistiken](statistiken.md)
- [Einstellungen](einstellungen.md)