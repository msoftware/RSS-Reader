# Artikel speichern

[← Übersicht](index.md)

## Zweck

Artikel in Speicherordner ablegen und ganze Seiten per „Seite speichern" (auch per Bookmarklet) sichern.

## Speicherordner

Speicherordner legst, benennst und löschst du in der Seitenleiste im Abschnitt **„Speicherordner"** (per Kontextmenü). Gespeicherte Artikel eines Ordners sind über den Ordner-Eintrag in der Seitenleiste erreichbar.

## Einen Artikel speichern („Speichern in …")

1. Öffne einen Artikel über **„Weiterlesen"** (siehe [Artikel lesen](artikel-lesen.md)).
2. Klicke auf **„Speichern in …"**.
3. Im Dialog **„Speichern in …"**:
   - Wähle einen vorhandenen **Speicherordner**, oder
   - gib einen Namen unter **„Neuer Ordner"** ein, um einen neuen Ordner anzulegen.
4. Bestätige mit **„Speichern"** (oder **„Abbrechen"** zum Verwerfen).

> **Hinweis:** Artikel mit Stern oder in einem Speicherordner werden **nie** automatisch gelöscht (siehe [Einstellungen](einstellungen.md), „Gelesene Artikel löschen nach").

![Dialog „Speichern in …"](images/05-speichern-in-dialog.jpeg)

Ist ein KI-Endpunkt konfiguriert, schlägt die App außerdem **Ordner** vor (Embedding-basiert). *TODO: KI-Vorschläge im Browser verifizieren.*

## Eine Seite speichern („Seite speichern")

1. Klicke in der Kopfzeile auf das **Lesezeichen-Symbol** („Seite speichern").
2. Im Dialog **„Seite speichern"** werden **Adresse** und (optional) **Titel** übernommen; wähle einen **Speicherordner**.
3. Bestätige zum Speichern. Bietet die Seite einen Feed an, kannst du ihn direkt dort **abonnieren**.

![Dialog „Seite speichern"](images/13-seite-speichern.jpeg)

Gespeicherte Seiten sind unter **„Gespeicherte Seiten"** in der Seitenleiste (Route `/pages`) abrufbar.

## Bookmarklet „Seite speichern"

Damit du die gerade angesehene Seite mit einem Klick speichern kannst:

1. Öffne die **Einstellungen** (Menü ⋮ → „Einstellungen").
2. Scrolle zur Karte **„Bookmarklet „Seite speichern""**.
3. Ziehe den Link **„Im RSS Reader speichern"** in die **Lesezeichenleiste** deines Browsers – oder klicke auf **„Code kopieren"**, um das Bookmarklet manuell zu sichern.
4. Ein Klick auf das Lesezeichen öffnet die aktuelle Seite im Speicherdialog der App.

## Mögliche Fehlermeldungen

- **Speichern ohne Ordner:** *TODO: Verhalten/Validierung im Browser prüfen.*
- **Seite nicht speicherbar:** *TODO: Fehlerfall im Browser prüfen.*

## Siehe auch

- [Artikel lesen](artikel-lesen.md)
- [Artikelliste](artikelliste.md)
- [Einstellungen](einstellungen.md)