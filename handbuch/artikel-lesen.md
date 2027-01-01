# Artikel lesen

[← Übersicht](index.md)

## Zweck

Artikel in der Liste öffnen, lesen und mit den verfügbaren Aktionen versehen (sternen, speichern, als gelesen/ungelesen markieren).

## Einen Artikel öffnen

1. Klicke in der Artikelliste auf **„Weiterlesen"**, um den Artikel direkt in der App aufzuklappen.
2. Der **Artikel-Titel** ist dagegen ein **externer Link** – ein Klick darauf öffnet die Originalseite in einem neuen Browser-Tab und markiert den Artikel als geöffnet.

> **Wichtig:** Zum Aufklappen innerhalb der App immer **„Weiterlesen"** verwenden, nicht den Titel.

![Artikel geöffnet](images/04-artikel-geoeffnet.jpeg)

## Aktionen am Artikel

Sobald ein Artikel aufgeklappt ist, stehen folgende Aktionen zur Verfügung:

- **Stern** – Artikel mit Stern versehen (erscheint in „Mit Stern"). Der Button wechselt zu „Stern entfernen".
- **Speichern in …** – Artikel in einen Speicherordner ablegen (siehe [Artikel speichern](artikel-speichern.md)).
- **Als ungelesen markieren** – Artikel wieder als ungelesen kennzeichnen.
- **Original öffnen** – die Quellseite in einem neuen Tab öffnen.

![Artikel-Aktionen](images/06-artikel-aktionen.jpeg)

## Weiterführende Lese-Funktionen

**Vorlesen** nutzt die Stimme des Browsers und ist **immer verfügbar** – unabhängig von einer KI.

Ist ein **KI-Endpunkt** konfiguriert (siehe [KI-Funktionen](ki-funktionen.md)), stehen zusätzlich bereit:

- **Zusammenfassen** – den Artikel KI-mäßig zusammenfassen.
- **Übersetzen** – den Artikel in einer anderen Sprache anzeigen.
- **Ähnliche Artikel** – verwandte Artikel vorschlagen.

### Sichtbarkeit ohne KI-Endpunkt

Die App entscheidet pro Funktion, ob sie KI-Angebote zeigt (Quelle: `stores/ai.ts`):

- **Kein KI-Endpunkt konfiguriert:** Die KI-Knöpfe werden **vollständig ausgeblendet**. Der Rest der App – inklusive Vorlesen – funktioniert normal weiter.
- **KI-Endpunkt konfiguriert, aber nicht verfügbar** (z. B. Authentifizierungsfehler): Die Knöpfe sind **ausgegraut**; ein Hover zeigt den Grund als Tooltip.

## Mögliche Fehlermeldungen

- **Original nicht erreichbar:** „Original öffnen“ (und ein Klick auf den Titel) öffnet die externe Website in einem **neuen Browser-Tab** (`target="_blank"`). Die App lädt das Original **nicht** selbst; ist die Seite nicht erreichbar, zeigt der **Browser** seine eigene Fehlerseite (keine Meldung in der App).
- **KI-Funktionen ohne Endpunkt:** Nicht verfügbar, sofern kein KI-Endpunkt eingerichtet ist.

## Siehe auch

- [Artikelliste](artikelliste.md)
- [Artikel speichern](artikel-speichern.md)
- [Tastaturkürzel](tastaturkuerzel.md)