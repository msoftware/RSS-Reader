# Artikel lesen

[← Übersicht](index.md)

## Zweck

Artikel in der Liste öffnen, lesen und mit den verfügbaren Aktionen versehen (sternen, speichern, als gelesen/ungelesen markieren).

## Einen Artikel öffnen

1. Klicke in der Artikelliste auf **„Weiterlesen"**, um den Artikel direkt in der App aufzuklappen.
2. Der **Artikel-Titel** ist dagegen ein **externer Link** – ein Klick darauf öffnet die Originalseite in einem neuen Browser-Tab und markiert den Artikel dabei als geöffnet **und als gelesen** (Quelle: `stores/articles.ts`).

> **Wichtig:** Zum Aufklappen innerhalb der App immer **„Weiterlesen"** verwenden, nicht den Titel.

![Artikel geöffnet](images/04-artikel-geoeffnet.jpeg)

## Aktionen am Artikel

Sobald ein Artikel aufgeklappt ist, stehen folgende Aktionen zur Verfügung (Werkzeugleiste „Artikelaktionen“):

- **Stern** – Artikel mit Stern versehen (erscheint in „Mit Stern“). Der Button wechselt zu „Stern entfernen“.
- **Speichern in …** – Artikel in einen Speicherordner ablegen (siehe [Artikel speichern](artikel-speichern.md)). In der Speicherordner-Ansatz kommt **„Aus Ordner entfernen“** hinzu.
- **Als gelesen markieren / Als ungelesen markieren** – den Lesezustand umschalten.
- **Regel erstellen** – aus diesem Artikel eine Regel erzeugen (siehe [Regeln](regeln.md)); bei gespeicherten Seiten stattdessen **„Erneut laden“** und **„Seite löschen“**.
- **Original öffnen** – die Quellseite in einem neuen Tab öffnen.

![Artikel-Aktionen](images/06-artikel-aktionen.jpeg)

## Weiterführende Lese-Funktionen

**Vorlesen** nutzt die Stimme des Browsers (Sprachsynthese) – ohne KI-Anbieter. Der Knopf erscheint aber nur, wenn in den KI-Einstellungen der Umschalter **„Vorlesen (im Browser)“** eingeschaltet ist (Standard: aus) und der Browser Sprachsynthese unterstützt. Wird eine Übersetzung angezeigt, liest die App die Übersetzung vor.

Sind KI-Funktionen eingeschaltet (siehe [KI-Funktionen](ki-funktionen.md)), stehen zusätzlich bereit:

- **Zusammenfassen** – den Artikel mit KI zusammenfassen (Kernpunkte; Tastenkürzel **z**). Gespeicherte Zusammenfassungen erscheinen beim Öffnen sofort.
- **Übersetzen** – den Artikel in die Ausgabesprache (Standard: Deutsch) übersetzen; der Knopf erscheint nur, wenn der Artikel in einer anderen Sprache erkannt wurde. Danach lässt sich mit **„Original zeigen“** zurückwechseln.
- **Ähnliche Artikel** – verwandte Artikel vorschlagen (Abschnitt „Ähnliche Artikel“ unter dem Artikel).
- **KI-Text prüfen** – einschätzen, wie wahrscheinlich eine KI den Text geschrieben hat (bei Videos ausgeblendet).
- **YouTube-Videos:** **„Abspielen“** (eingebetteter Player; lädt den Player von YouTube erst auf Klick), **„Video zusammenfassen“** (aus dem Transkript) und **„Transkript“** ein-/ausblenden.

### Sichtbarkeit der KI-Knöpfe

Die App entscheidet pro Funktion, ob sie KI-Knöpfe zeigt (Quelle: `stores/ai.ts`):

- **Ausgeblendet:** wenn der KI-Hauptschalter aus ist **oder** der zugehörige Funktionsumschalter aus ist (Standard: alle aus). Der Rest der App funktioniert in diesem Fall normal weiter.
- **Ausgegraut:** wenn die Funktion eingeschaltet ist, das Backend aber einen Grund meldet (z. B. kein Endpunkt, Authentifizierungsfehler, Embeddings noch nicht berechnet); ein Hover zeigt den Grund als Tooltip.
- **Ausnahme Vorlesen:** braucht weder Hauptschalter noch Anbieter – nur den eigenen Umschalter und die Browserunterstützung.

## Mögliche Fehlermeldungen

- **Original nicht erreichbar:** „Original öffnen“ (und ein Klick auf den Titel) öffnet die externe Website in einem **neuen Browser-Tab** (`target="_blank"`). Die App lädt das Original **nicht** selbst; ist die Seite nicht erreichbar, zeigt der **Browser** seine eigene Fehlerseite (keine Meldung in der App).
- **KI-Funktionen ohne Endpunkt:** Ist kein KI-Endpunkt eingerichtet, sind die KI-Knöpfe ausgegraut (wenn der Umschalter eingeschaltet ist) oder ausgeblendet (wenn er aus ist). **Vorlesen** funktioniert weiterhin.

## Siehe auch

- [Artikelliste](artikelliste.md)
- [Artikel speichern](artikel-speichern.md)
- [Tastaturkürzel](tastaturkuerzel.md)