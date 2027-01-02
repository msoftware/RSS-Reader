# Artikelliste

[← Übersicht](index.md)

## Zweck

Führung durch die Artikelliste: verschiedene Ansichten, Filter, Sortierung und die Suche (einschließlich „Nach Bedeutung" mit KI).

## Ansichten

Über die Seitenleiste wechselst du zwischen:

- **Alle Artikel** – alle Artikel aller Abos (Badge: Anzahl ungelesener Artikel).
- **Ein einzelnes Abo** – nur die Artikel eines Abos.
- **Ein Feed-Ordner** – die Artikel mehrerer Abos.
- **Mit Stern** – alle mit Stern versehenen Artikel.
- **Gespeicherte Seiten** – per „Seite speichern" abgelegte Seiten.
- **Ein Speicherordner** – die darin gespeicherten Artikel.

Der Kopf der Liste zeigt den Namen der Ansicht und einen Zähler: bei „Alle Artikel“, Abo und Ordner „(N ungelesen)“, bei der Suche „(N Treffer)“, bei „Gespeicherte Seiten“ nur bei ungelesenen Seiten; „Mit Stern“ und Speicherordner zeigen keinen Zähler.

![Alle Artikel (erweiterte Ansicht)](images/01-startseite.jpeg)

## Erweiterte vs. kompakte Ansicht

Die Artikelliste hat zwei Darstellungen, umschaltbar über die Kopfzeile oder die Tasten **1** (erweitert) und **2** (kompakt):

- **Erweitert:** große Karten mit Vorschau und mehr Metadaten.
- **Kompakt:** zeilenartige, dichte Darstellung.

![Kompakte Ansicht](images/07-artikelliste-kompakt.jpeg)

## Filter und Sortierung

- **Ungelesen / Alle:** In der Kopfzeile umschalten, ob nur ungelesene oder alle Artikel gezeigt werden. Auf schmalen Bildschirmen gibt es dafür zusätzlich den Menüpunkt **„Nur ungelesene“ / „Alle anzeigen“** im Menü (⋮).
- **Alle als gelesen markieren:** Kopfzeilen-Symbol (Tastenkürzel **Shift + A**).
- **Sortierung** (in „Alle Artikel“, Abo- und Ordneransicht; Sammlungen wie „Mit Stern“ haben eine feste Reihenfolge): „Neueste zuerst“, „Älteste zuerst“ oder „Wichtig für dich“ (KI-basiert, erfordert Training; der Eintrag erscheint nur, wenn die Funktion eingeschaltet ist, und ist ausgegraut, wenn sie nicht verfügbar ist; siehe [KI-Funktionen](ki-funktionen.md)).
- **Ausgeblendete Artikel:** Schalter „Ausgeblendete zeigen/verbergen" – von Regeln ausgeblendete Artikel sind standardmäßig verborgen (Kennzeichen `visibility_off` „Von einer Regel ausgeblendet").
- **Digest** (KI): Knopf in „Alle Artikel“, Abo- und Ordneransicht. Der **Digest-Dialog** bündelt die ungelesenen Artikel **nach Themen**; über die **Zeitraum**-Auswahl wählst du "Seit gestern" (Standard), "Letzte 3 Tage" oder "Letzte 7 Tage". Ist im gewählten Zeitraum nichts ungelesen, zeigt der Dialog einen entsprechenden Hinweis. Von dort aus lassen sich die erfassten Artikel auch als gelesen markieren (siehe [KI-Funktionen](ki-funktionen.md)).

## Suchen

1. Klicke auf das **Suchfeld** „Artikel durchsuchen" (Tastenkürzel **/**).
2. Gib einen Suchbegriff ein und bestätige mit **Enter** (oder verlasse die Suche mit **Esc**; das **×** leert das Feld).
3. Die Ergebnisliste zeigt die Trefferzahl („(N Treffer)").

Optionen im Suchbereich:

- **„Nach Bedeutung“** – semantische Suche (erscheint nur, wenn die KI-Funktion eingeschaltet ist; siehe [KI-Funktionen](ki-funktionen.md)).
- **Sortierung:** Relevanz oder Datum.
- **Suchfilter:** „Suchen in: Allen Abos / Ordner: ⟨Name⟩ / Abo: ⟨Titel⟩“, „Nur ungelesene“, „Mit Stern“.

![Suchergebnis](images/08-suche.jpeg)

## Automatisch als gelesen markieren

In den **Einstellungen** (Karte „Lesen") kann **„Artikel beim Scrollen automatisch als gelesen markieren"** aktiviert werden. Dann werden Artikel beim Durchscrollen der Liste automatisch als gelesen gekennzeichnet.

## Mögliche Fehlermeldungen

- **Keine Treffer:** Die Suche zeigt eine leere Ergebnisliste, wenn nichts gefunden wird.
- **KI-Suche ohne KI:** Der Schalter „Nach Bedeutung“ wird nur angezeigt, wenn die KI-Hauptfunktion **und** der Umschalter „Suche nach Bedeutung“ eingeschaltet sind (Quelle: `stores/ai.ts`). Ist die Funktion eingeschaltet, aber nicht verfügbar (z. B. kein Endpunkt, Embeddings laufen noch), ist der Schalter **deaktiviert**; ein Hover zeigt den Grund.

## Siehe auch

- [Artikel lesen](artikel-lesen.md)
- [Artikel speichern](artikel-speichern.md)
- [Einstellungen](einstellungen.md)