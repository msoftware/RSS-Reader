# Artikelliste

[← Übersicht](index.md)

## Zweck

Die Artikelliste durchswitchen: verschiedene Ansichten, Filter, Sortierung und die Suche (einschließlich „Nach Bedeutung" mit KI).

## Ansichten

Über die Seitenleiste wechselst du zwischen:

- **Alle Artikel** – alle Artikel aller Abos (Badge: Anzahl ungelesener Artikel).
- **Ein einzelnes Abo** – nur die Artikel eines Abos.
- **Ein Feed-Ordner** – die Artikel mehrerer Abos.
- **Mit Stern** – alle mit Stern versehenen Artikel.
- **Gespeicherte Seiten** – per „Seite speichern" abgelegte Seiten.
- **Ein Speicherordner** – die darin gespeicherten Artikel.

Der Kopf der Liste zeigt den Namen der Ansicht und einen Zähler („(N ungelesen)" bzw. bei der Suche „(N Treffer)").

![Alle Artikel (erweiterte Ansicht)](images/01-startseite.jpeg)

## Erweiterte vs. kompakte Ansicht

Die Artikelliste hat zwei Darstellungen, umschaltbar über die Kopfzeile oder die Tasten **1** (erweitert) und **2** (kompakt):

- **Erweitert:** große Karten mit Vorschau und mehr Metadaten.
- **Kompakt:** zeilenartige, dichte Darstellung.

![Kompakte Ansicht](images/07-artikelliste-kompakt.jpeg)

## Filter und Sortierung

- **Ungelesen / Alle:** In der Kopfzeile umschalten, ob nur ungelesene oder alle Artikel gezeigt werden. Menüpunkt **„Nur ungelesene" / „Alle anzeigen"**.
- **Alle als gelesen markieren:** Kopfzeilen-Symbol (Tastenkürzel **Shift + A**).
- **Sortierung** (in Abo-/Ordneransicht): „Neueste zuerst", „Älteste zuerst" oder „Wichtig für dich" (KI-basiert, erfordert Training; siehe [KI-Funktionen](ki-funktionen.md)).
- **Ausgeblendete Artikel:** Schalter „Ausgeblendete zeigen/verbergen" – von Regeln ausgeblendete Artikel sind standardmäßig verborgen (Kennzeichen `visibility_off` „Von einer Regel ausgeblendet").
- **Digest** (KI): Knopf in Abo-/Ordneransicht, ungelesene Artikel thematisch zusammenzufassen (siehe [KI-Funktionen](ki-funktionen.md)).

## Suchen

1. Klicke auf das **Suchfeld** „Artikel durchsuchen" (Tastenkürzel **/**).
2. Gib einen Suchbegriff ein und bestätige mit **Enter** (oder verlasse die Suche mit **Esc**; das **×** leert das Feld).
3. Die Ergebnisliste zeigt die Trefferzahl („(N Treffer)").

Optionen im Suchbereich:

- **„Nach Bedeutung"** – semantische Suche (erfordert konfigurierten KI-Endpunkt; siehe [KI-Funktionen](ki-funktionen.md)).
- **Sortierung:** Relevanz oder Datum.
- **Suchfilter:** „Suchen in: Alle Abos / Ordner / Abo", „Nur ungelesene", „Mit Stern".

![Suchergebnis](images/08-suche.jpeg)

## Automatisch als gelesen markieren

In den **Einstellungen** (Karte „Lesen") kann **„Artikel beim Scrollen automatisch als gelesen markieren"** aktiviert werden. Dann werden Artikel beim Durchscrollen der Liste automatisch als gelesen gekennzeichnet.

## Mögliche Fehlermeldungen

- **Keine Treffer:** Die Suche zeigt eine leere Ergebnisliste, wenn nichts gefunden wird.
- **KI-Suche ohne Endpunkt:** „Nach Bedeutung" steht nur zur Verfügung, wenn ein KI-Endpunkt eingerichtet ist. *TODO: Verhalten ohne Endpunkt im Browser prüfen.*

## Siehe auch

- [Artikel lesen](artikel-lesen.md)
- [Artikel speichern](artikel-speichern.md)
- [Einstellungen](einstellungen.md)