# Gliederung: Benutzerhandbuch RSS Reader

Stand: Analyse des Frontend-Codes (`frontend/src`) am 31.12.2026.
Grundlage: `router/routes.ts`, `layouts/MainLayout.vue`, Seiten in `pages/`, Dialoge in `components/`,
`composables/useKeyboardShortcuts.ts`, `utils/rules.ts`.

## 1. Seiten (aus den Routen)

| Route | Seite | Inhalt |
| --- | --- | --- |
| `/` | Alle Artikel | Artikelliste aller Abos |
| `/starred` | Mit Stern | Sammlungsansicht der gestrichenen Artikel |
| `/pages` | Gespeicherte Seiten | per „Seite speichern“ abgelegte Seiten |
| `/feed/:id` | Einzelnes Abo | Articles eines Abos |
| `/folder/:id` | Feed-Ordner | Articles mehrerer Abos |
| `/saved/:id` | Speicherordner | gespeicherte Artikel eines Ordners |
| `/search?q=…` | Suche | Volltextsuche, optional „Nach Bedeutung“ |
| `/settings` | Einstellungen | Lesen, Abruf/Aufbewahrung, Regeln, ntfy, KI, Bookmarklet, OPML |
| `/rules` | Regeln | Regelverwaltung |
| `/stats` | Statistiken | Diagramm + Tabelle je Abo, Abbestellen |
| `/save?url=…&title=…` | Seite speichern | Ziel des Bookmarklets |
| `/article/:id` | Einzelartikel | Artikel für sich (z. B. aus Benachrichtigung) |
| alles andere | 404 | „Seite nicht gefunden“ (`ErrorNotFound`) |

## 2. Oberflächenbereiche

### 2.1 Kopfzeile (MainLayout)
- Titel „RSS Reader“ (Link zu `/`)
- Suchfeld „Artikel durchsuchen“ (Enter = suchen, Esc = verlassen, × = leeren)
- „Frage stellen“ (KI, nur wenn Funktion eingeschaltet)
- „Seite speichern“ (Lesezeichen-Symbol)
- „Aktualisieren“ (Pfeil-Symbol, auch Taste `r`)
- Ansichtsumschalter: Erweitert (1) / Kompakt (2)
- Filterumschalter: Ungelesen / Alle
- „Alle als gelesen markieren“ (Shift + A)
- Menü (⋮): Ansicht, Nur ungelesene/Alle, Frage stellen, Statistiken, Einstellungen,
  OPML-Import, OPML-Export, Tastaturkürzel

### 2.2 Seitenleiste (NavTree)
- „Alle Artikel“ (Badge: Gesamtzahl ungelesen)
- „Mit Stern“ (Zähler)
- „Gespeicherte Seiten“ (Badge ungelesene Seiten)
- Abschnitt „Speicherordner“: anlegen, umbenennen, löschen (Kontextmenü)
- Abschnitt „Abos“: Feed-Ordner anlegen/umbenennen/löschen/abrufen (Kontextmenü),
  Drag-and-drop zum Verschieben, Auf-/Zuklappen; „Noch keine Abos.“ wenn leer
- Button „Abo hinzufügen“

### 2.3 Artikelliste (IndexPage + ArticleList)
- Titel der Ansicht + Zähler („(N ungelesen)“ bzw. „(N Treffer)“)
- Suche: Schalter „Nach Bedeutung“, Sortierung Relevanz/Datum, Suchfilter
  (Suchen in: Alle Abos/Ordner/Abo; Nur ungelesene; Mit Stern)
- Abo-/Ordneransicht: Sortierung (Neueste zuerst, Älteste zuerst, Wichtig für dich – KI),
  Knopf „Digest“ (KI), Schalter „Ausgeblendete zeigen/verbergen“
- Erweiterte Ansicht (ArticleCard) vs. kompakte Ansicht (ArticleRow)
- Automatisch als gelesen markieren beim Scrollen (einschaltbar in Einstellungen)
- Aktionsleiste am Artikel: Stern, „Speichern in …“, gelesen/ungelesen, Original öffnen,
  Aufklappen/„Weiterlesen“

### 2.4 Geöffneter Artikel (ArticleContent)
- Titel, Abo, Autor, Datum, Lesezeit
- Aktionen: Stern, Speichern in …, Aus Ordner entfernen, gelesen/ungelesen,
  Original öffnen/zeigen, Erneut laden, Regel erstellen, Seite löschen (bei Seiten)
- KI: Zusammenfassen, Video zusammenfassen, Übersetzen, KI-Text prüfen,
  ähnlichen Artikel (SimilarArticles), Dubletten-Kennzeichen („+N Quellen“)
- Video: Abspielen (YouTube-Player), Transkript ein/ausblenden
- Vorlesen (Browser-Stimme)

## 3. Dialoge

| Dialog | Funktion |
| --- | --- |
| Abo hinzufügen | Feed/Website-Adresse, Feed-Ordner, bei YouTube „Shorts weglassen“, Auswahl bei mehreren Feeds; Quelle „Webseite ohne Feed“ mit CSS-Selektoren (Eintrag, Titel, Link, Datum, Datumsformat, Zusammenfassung, Bild) und „Vorschau“ |
| Feed-Einstellungen | Titel, Feed-Ordner, Abrufintervall, Abruf pausieren, eigener User-Agent, Volltext laden, Selektor für Haupttext, Elemente entfernen, Umschreib-Regeln (regulärer Ausdruck → ersetzen durch), Vorschau, Auf vorhandene anwenden |
| Regel bearbeiten | Name, Geltungsbereich (Alle Abos/Ordner/Abo), Bedingungen (Feld + Operator + Wert, Verknüpfung und/oder), Aktionen (gelesen markieren, Stern, speichern in Ordner, ausblenden, benachrichtigen), „danach keine weiteren Regeln“, KI-Bedingung |
| Speichern in … | Speicherordner anwählen, KI-Vorschläge, neuen Ordner anlegen |
| Seite speichern | Adresse, Titel (optional), Speicherordner, Speichern; bei erkanntem Feed „Abonnieren“ |
| OPML-Import | Datei auswählen, Importieren, Bericht (importiert/fehlerhaft/übersprungen) |
| Tastaturkürzel | Übersicht aller Kürzel (auch Taste `?`) |
| Digest | Überblick über ungelesene Artikel nach Themen (KI), Zeitraum, „Abgedeckte Artikel als gelesen markieren“ |
| Frage stellen | Frage an Stern-/gespeicherte Artikel (KI), nummerierte Quellen |

## 4. Einstellungsseiten (SettingsPage)

- **Lesen:** automatisch als gelesen markieren beim Scrollen; dunkles Farbschema;
  Video-Laufzeit statt Lesezeit; Ansicht (Erweitert/Kompakt); Sortierung
- **Abruf und Aufbewahrung:** Abrufintervall in Minuten (5–1440);
  gelesene Artikel löschen nach (Tagen, 1–3650); Speichern
- **Regeln:** Verweis auf Regelverwaltung
- **Benachrichtigungen (ntfy):** Topic (+ „Zufälliges Topic“), Server-URL, Zugangstoken,
  Passwort/Benutzername, Ruhezeit (von–bis), Standard-Priorität,
  App-Adresse für Klick-Links, „Testnachricht senden“
- **KI-Funktionen:** Basis-URL, API-Schlüssel, Chat-Modell, Embedding-Modell, Dimensionen,
  Ausgabesprache, günstiges Modell, Tageslimit, Timeouts, HTTP-Referer,
  „Speichern und Verbindung testen“, „Modelle vom Endpunkt laden“, Dubletten-Schwelle,
  „Jetzt trainieren“, einzelne Funktionen einschalten
- **Bookmarklet „Seite speichern“:** Link in die Lesezeichenleiste ziehen oder Code kopieren
- **Abos:** OPML-Import, OPML-Export

## 5. Regeln (RulesPage)

- Liste aller Regeln mit Bereich, Bedingung, Aktionen; Reihenfolge per Drag-and-drop
- Pro Regel: ein/ausschalten, Bearbeiten, Menü („Auf vorhandene anwenden …“, „Löschen“)
- „Neue Regel“ anlegen
- Hinweise: Regeln laufen beim Abruf; Benachrichtigungen gedrosselt; „Auf vorhandene anwenden“
  ohne Benachrichtigungen

## 6. Statistiken (StatsPage)

- Diagramm „Neue Artikel pro Tag“ (letzte 30 Tage, Auswahl nach Ordner)
- Tabelle je Abo: Titel (+ Ordner, Pause-Symbol), letzter Artikel, Ungelesen,
  Geöffnet, Gespeichert, Status (inaktiv seit 90 Tagen / fehlerhaft)
- Filter „Nur inaktive“, „Nur fehlerhafte“
- Mehrfachauswahl + „N abbestellen“ (mit Bestätigung)

## 7. Tastaturkürzel (aus `SHORTCUT_HELP`)

`j`/`k` nächster/vorheriger (öffnen + gelesen) · `n`/`p` ohne Öffnen · `o`/`Enter` öffnen/schließen ·
`s` Stern · `b` Speichern in … · `m` gelesen/ungelesen · `v` Original · `z` Zusammenfassen (KI) ·
`r` aktualisieren · `Shift+A` alle gelesen · `1`/`2` Ansicht · `/` Suche · `g a` Alle Artikel ·
`g s` Mit Stern · `Shift+J`/`Shift+K` nächstes/vorheriges Abo · `?` Übersicht · `Esc` Dialog schließen / Suchfeld verlassen

## 8. KI-Funktionen (optional; ausgeblendet, solange nicht eingeschaltet)

Zusammenfassung · Embeddings (Dubletten, Suche nach Bedeutung, ähnliche Artikel,
Ordner-Vorschläge) · Digest · „Wichtig für dich“ (Training) · Frage stellen ·
KI-Bedingung in Regeln · Übersetzen · KI-Text prüfen · Vorlesen · YouTube-Transkript-Zusammenfassung

## 9. Geplante Kapitel des Handbuchs (handbuch/)

1. `index.md` – Übersicht und Verlinkung aller Kapitel
2. `erste-schritte.md` – App starten, Oberfläche überblicken, erstes Abo anlegen
3. `artikelliste.md` – Ansichten, Filter, Sortierung, Suche (inkl. „Nach Bedeutung“),
   Ausgeblendete Artikel, Als-gelesen-beim-Scrollen
4. `artikel-lesen.md` – Artikel öffnen, Aktionen (Stern, Speichern, gelesen), Vorlesen,
   Einzelartikel-Seite
5. `abo-hinzufuegen.md` – Feed/Website, mehrere Feeds, YouTube, Webseite ohne Feed (Selektoren)
6. `abo-verwalten.md` – Feed-Einstellungen, Ordner, Umbenennen, Löschen, OPML
7. `artikel-speichern.md` – Speicherordner, „Speichern in …“, Seite speichern, Bookmarklet
8. `regeln.md` – Regeln anlegen/testen/anwenden, Aktionen, KI-Bedingung
9. `benachrichtigungen.md` – ntfy einrichten, Ruhezeit, Testnachricht
10. `ki-funktionen.md` – Einrichtung und einzelne Funktionen
11. `statistiken.md` – Auswertung und Aufräumen
12. `einstellungen.md` – alle Einstellungen
13. `tastaturkuerzel.md` – Kürzel-Übersicht
14. `fehlermeldungen.md` – bekannte Fehlermeldungen und Bedeutung (aus dem Code belegt)

## Offene Punkte (alle Aufgelöst)

- Erledigt: Für das Kontextmenü (Abo und Speicherordner), den Feed-Einstellungen-Dialog, den OPML-Import sowie die Fehlerzustände „Bitte eine Adresse angeben.“ und „Seite nicht gefunden“ liegen jetzt Screenshots der laufenden App vor (`images/20`–`images/25`); zusätzlich das Feed-Ordner-Kontextmenü (`images/26`) und die Feeds-Auswahl bei mehreren gefundenen Feeds per HTTP 409 (`images/27`, mit lokaler Testseite).

- Erledigt: Die genauen Backend-Meldungen (abgelaufene Feeds, ungültige URLs, OPML-Fehler) sind in `fehlermeldungen.md` zusammengestellt – belegt aus dem Code (`UrlUtils`, `FeedParser`, `HttpFetcher`, `FeedService` sowie die OPML-Import-Logik).
- Erledigt: KI-Aktionen werden **ausgeblendet**, solange KI-Hauptschalter oder der jeweilige Funktionsumschalter aus sind (Ausnahme Vorlesen: braucht weder Hauptschalter noch Anbieter); sind sie eingeschaltet, aber nicht verfügbar, werden sie **ausgegraut** (Grund als Tooltip). Belegt in `artikel-lesen.md` und `stores/ai.ts`.
- Erledigt: Der Digest-Dialog bietet eine **Zeitraum**-Auswahl mit „Seit gestern“ (Standard), „Letzte 3 Tage“ und „Letzte 7 Tage“; die ungelesenen Artikel werden nach Themen gebündelt (`DigestDialog.vue`).