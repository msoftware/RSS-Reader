# Artikel speichern

[← Übersicht](index.md)

## Zweck

Artikel in Speicherordner ablegen und ganze Seiten per „Seite speichern" (auch per Bookmarklet) sichern.

## Speicherordner

Speicherordner legst, benennst und löschst du in der Seitenleiste im Abschnitt **„Speicherordner"** (per Kontextmenü). Gespeicherte Artikel eines Ordners sind über den Ordner-Eintrag in der Seitenleiste erreichbar.

![Kontextmenü eines Speicherordners mit den Einträgen Umbenennen und Löschen](images/20-kontextmenue-speicherordner.jpeg)

## Einen Artikel speichern („Speichern in …")

1. Öffne einen Artikel über **„Weiterlesen"** (siehe [Artikel lesen](artikel-lesen.md)).
2. Klicke auf **„Speichern in …"**.
3. Im Dialog **„Speichern in …"**:
   - Wähle einen vorhandenen **Speicherordner**, oder
   - gib einen Namen unter **„Neuer Ordner"** ein, um einen neuen Ordner anzulegen.
4. Bestätige mit **„Speichern"** (oder **„Abbrechen"** zum Verwerfen).

> **Hinweis:** Artikel mit Stern oder in einem Speicherordner werden **nie** automatisch gelöscht (siehe [Einstellungen](einstellungen.md), „Gelesene Artikel löschen nach").

![Dialog „Speichern in …"](images/05-speichern-in-dialog.jpeg)

Ist ein **KI-Endpunkt** konfiguriert und die Funktion „Ordner vorschlagen" verfügbar, schlägt die App zusätzlich **Ordner** vor (Embedding-basiert) – gekennzeichnet mit einem **„Vorschlag"**-Badge (max. 2, nicht vorbelegt). **Ohne KI-Endpunkt:** keine Vorschläge (Quelle: `stores/ai.ts`, Funktion `folderSuggestions`; `SaveToDialog.vue`).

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

- **Speichern ohne Ordner:** Der Button **„Speichern"** ist **immer aktiv** (keine Pflichtauswahl). Bestätigst du **ohne Ordnerauswahl**, hat der Artikel **keinen Speicherordner** (er wird nicht abgelegt). Willst du ablegen, wähle einen Ordner oder lege einen neuen an („Anlegen", erst aktiv nach Eingabe eines Namens).
- **Seite nicht ladbar:** Lässt sich die Seite nicht laden, erscheint ein orangefarbenes Banner: *„Die Seite ließ sich nicht laden (Fehler). Sie ist trotzdem mit Adresse und Titel gespeichert."* Ein Klick auf „Erneut laden“ versucht es später noch einmal. Die Seite wird also trotz Ladefehler mit Adresse und Titel gesichert (Quelle: `SavePageForm.vue`).

## Siehe auch

- [Artikel lesen](artikel-lesen.md)
- [Artikelliste](artikelliste.md)
- [Einstellungen](einstellungen.md)