# Entscheidungen

Das Anforderungsdokument lässt einige Punkte offen. Hier steht, wie sie entschieden wurden und warum.

## Projekt und Build

**Quasar-Projekt von Hand angelegt.** `npm init quasar` fragt interaktiv. Das Projekt unter `frontend/`
folgt der Vorlage `create-quasar` für `@quasar/app-vite` v3 mit TypeScript (Composition API, Pinia,
ESLint, Prettier). Pfad-Alias `@` zeigt auf `frontend/src`.

**Frontend im JAR.** Der Build kopiert `frontend/dist/spa` nach `src/main/resources/static` (in
`.gitignore`), `mvn clean` entfernt die Kopie. `-Dskip.frontend=true` überspringt den Frontend-Build für
schnelle Backend-Läufe.

**Node-Version im Maven-Build.** Das `frontend-maven-plugin` installiert Node 24.24.0 lokal, weil
einige Abhängigkeiten (jsdom) mindestens 24.15 verlangen.

**Spring Boot 4.2 mit Jackson 3.** Die Test-Annotationen liegen in Boot 4 in eigenen Modulen
(`spring-boot-webmvc-test`, `spring-boot-data-jpa-test`). Die H2-Konsole kommt aus
`spring-boot-h2console` und ist nur im Profil `dev` aktiv.

**Abdeckung.** JaCoCo prüft im `verify` die Zeilenabdeckung des Pakets `de.example.reader.service`
(mindestens 80 %, derzeit rund 98 %).

## Datenmodell

**IDs aus Sequenzen mit Schrittweite 50** (Hibernate `pooled`), damit Batch-Inserts beim Abruf nicht für
jede Zeile die Sequenz abfragen.

**Spaltennamen `setting_key`/`setting_value`.** `KEY` und `VALUE` sind in H2 reservierte Wörter.

**`feed_title_snapshot` am Artikel.** Wird ein Abo gelöscht, bleiben Artikel mit Stern oder in einem
Speicherordner erhalten (`feed_id` wird `null`). Damit sie weiter einen Quellnamen zeigen, speichert
jeder Artikel den Namen des Abos. Bei Umbenennung des Abos (Titel im Feed) wird der Snapshot
nachgezogen.

**`guid_hash`.** Eindeutigkeit über `(feed_id, sha256(guid))`, weil GUIDs bis 2048 Zeichen lang sein
können und ein Index darauf groß würde. Fehlt die GUID, gilt der Link, sonst `sha256(titel|datum)`.

## Abruf

**HTTP/1.1, Weiterleitungen selbst verfolgt.** So lässt sich zählen (höchstens 5) und erkennen, ob die
ganze Kette aus 301/308 besteht. Nur dann wird die Feed-URL dauerhaft ersetzt.

**Datum in der Zukunft.** Liegt `published` mehr als eine Stunde in der Zukunft, wird es auf den
Abrufzeitpunkt gesetzt, damit solche Artikel nicht dauerhaft oben stehen.

**Fehlerhafte Abos.** Das Abrufintervall verdoppelt sich je Fehler in Folge, höchstens auf 24 Stunden.
Ein erfolgreicher Abruf setzt es zurück.

**Manueller Abruf während eines laufenden Abrufs** liefert Status `SKIPPED` statt zu warten.

**Favicon.** `https://<host>/favicon.ico` der Website. Lädt es nicht, zeigt die Oberfläche ein
RSS-Symbol. Es wird nicht serverseitig zwischengespeichert.

**Keine Sperre interner Adressen.** Die App läuft für einen Nutzer auf dessen Rechner. Feeds im
eigenen Netz (z. B. ein NAS) sollen abonnierbar sein. Abgelehnt werden nur andere Schemata als
`http`/`https`.

## Lesen und Listen

**Cursor-Paginierung.** Der Cursor kodiert den Sortierschlüssel der Ansicht und die ID (Base64url):
`published_at` für normale Ansichten, `starred_at` für „Mit Stern“ und `saved_at` für Speicherordner.
So bleibt die Reihenfolge stabil, auch wenn neue Artikel hinzukommen.

**„Nur ungelesene“ gilt nicht für „Mit Stern“ und Speicherordner.** Dort sammelt man Artikel bewusst,
die meisten sind schon gelesen. Der Filter würde die Ansichten fast immer leer erscheinen lassen.

**Verwaiste Artikel** (Abo gelöscht, Artikel mit Stern oder gespeichert) erscheinen nur in „Mit Stern“,
in Speicherordnern und in der Suche, nicht in „Alle Artikel“.

**„Alle als gelesen markieren“** markiert alle ungelesenen Artikel der Ansicht, die bis zum Ladezeitpunkt
der Liste abgerufen wurden (`fetched_at <= before`). Maßgeblich ist der Abrufzeitpunkt, nicht das
Veröffentlichungsdatum, damit ein später abgerufener Artikel mit altem Datum nicht ungesehen
verschwindet.

**sendBeacon.** `navigator.sendBeacon` sendet ohne Preflight nur CORS-sichere Inhaltstypen. Das
Frontend schickt deshalb beim Verlassen der Seite JSON als `text/plain`, der Endpunkt
`POST /api/articles/mark-read` nimmt beide Varianten an.

**Markieren beim Scrollen.** Jeder Artikel trägt an seiner Oberkante ein 1-px-Element, das ein
`IntersectionObserver` mit dem Listencontainer als `root` beobachtet. Verlässt es den sichtbaren
Bereich nach oben, gilt der Artikel als gelesen. Die IDs sammelt eine Warteschlange und sendet sie
höchstens einmal pro Sekunde, Fehlschläge bis zu dreimal mit wachsender Wartezeit.

**Zähler.** Das Frontend passt die Ungelesen-Zähler sofort lokal an und lädt `/api/counts` alle zwei
Minuten sowie nach „Alle als gelesen markieren“ neu.

**Seitenleiste.** Feed-Ordner merken sich ihren auf- oder zugeklappten Zustand im `localStorage`.
Abos und Ordner lassen sich per Drag-and-drop umsortieren und zwischen Ordnern verschieben
(`PUT /api/feeds/order`, `PUT /api/feed-folders/order`).

## Aufbewahrung

**Löschregel.** Gelöscht wird ein Artikel, wenn er gelesen ist, keinen Stern hat, in keinem
Speicherordner liegt und sowohl `published_at` als auch `fetched_at` älter als die Aufbewahrungsdauer
sind. Die zweite Bedingung verhindert, dass ein frisch abgerufener Artikel mit altem Datum sofort
wieder verschwindet.

**Gelöschte Artikel kommen nicht zurück.** Viele Feeds enthalten auch alte Einträge (etwa ein selten
schreibendes Blog mit seinen letzten zehn Beiträgen über zwei Jahre). Ohne Gegenmaßnahme würde die
Aufbewahrung sie löschen und der nächste Abruf sie als neue, ungelesene Artikel wieder anlegen. Zwei
Regeln verhindern das:

- Die neuesten 200 Artikel je Abo bleiben immer erhalten (`reader.retention.keep-per-feed`). Das
  deckt auch Einträge ohne Datum ab, deren `published_at` der Abrufzeitpunkt ist.
- Ein Abruf legt Einträge, die älter als die Aufbewahrungsdauer sind, nicht neu an. Ausnahme ist der
  erste erfolgreiche Abruf eines Abos (z. B. nach dem OPML-Import), damit ein neues Abo seine
  vorhandenen Artikel zeigt.

## Suche

**Analyzer.** Standard-Tokenizer, Kleinschreibung, `germanNormalization` (ä → a, ß → ss) und
`germanLightStem`. Für den HTML-Inhalt zusätzlich der Char-Filter `htmlStrip`. Komposita werden nicht
zerlegt: „Datenschutz“ findet nicht „Datenschutzgrundverordnung“, wohl aber „Datenschutz*“.

**Abfragesyntax.** `simpleQueryString` mit UND als Standard, Phrasen in Anführungszeichen und `*` als
Präfix. Bei ungültiger Syntax wird die Eingabe als einfache Wortliste gesucht.

**Hervorhebung** mit dem `plain`-Highlighter (der `unified`-Highlighter in Hibernate Search unterstützt
keine Fragmentgröße). Der Server kodiert den Text als HTML und setzt `<mark>`, das Frontend gibt ihn per
`v-html` aus.

**Indexpflege bei Massenänderungen.** JPQL-Updates (alle als gelesen, Löschen eines Abos, Aufbewahrung)
umgehen Hibernate Search. `IndexSyncService` entfernt gelöschte Artikel im selben Vorgang aus dem Index
und indexiert geänderte nach dem Commit in Blöcken von 200 neu.

**Synchronisierung `read-sync` statt `write-sync`.** Mit dem Standard `write-sync` schreibt Lucene nach
jeder Transaktion einen Commit mit `fsync`. Auf dem Testrechner (Windows) dauerte das über eine Sekunde
je Aufruf, `POST /api/articles/mark-read` lag dadurch weit über den geforderten 100 ms. Mit
`read-sync` sind Änderungen nach dem Commit der Transaktion sofort durchsuchbar, der Lucene-Commit
läuft höchstens einmal pro Sekunde im Hintergrund (`commit_interval`). Bei einem Absturz können die
Indexänderungen der letzten Sekunde fehlen. Fehlende Artikel erkennt der Start (Anzahl im Index ≠
Anzahl in der Datenbank) und baut den Index neu auf. Ein abweichender Gelesen- oder Stern-Status im
Index wirkt sich nur auf die Suchfilter aus, bis der Artikel das nächste Mal geändert wird.

## Regeln (Abschnitt 10.2)

**Wann Regeln laufen.** Beim Abruf für jeden neuen Artikel nach der Duplikaterkennung, vor dem
Speichern (FA-E.2.4). Auch die Artikel, die beim Abonnieren schon im Feed stehen, laufen durch die
Regeln, lösen aber keine Benachrichtigung aus: Sonst käme beim Abonnieren eine Flut alter Meldungen.
Geänderte Artikel (neuer Titel oder Inhalt) laufen nicht erneut durch die Regeln.

**Kein `negate` an Bedingungen.** Das Datenmodell im Anforderungsdokument nennt ein Feld `negate`.
Der Operator „enthält nicht“ deckt den Bedarf ab; eine zweite Art der Verneinung hätte den Editor nur
verwirrender gemacht. Fehlende Werte (z. B. kein Autor) erfüllen nur „enthält nicht“.

**Feld „Inhalt“** prüft den Klartext ohne HTML-Tags, damit „enthält ‚b‘“ nicht auf `<b>` trifft.

**Kategorien** speichert der Abruf jetzt mit (`article.categories`, zeilengetrennt, höchstens 1000
Zeichen), damit „Testen“ und „Auf vorhandene anwenden“ sie auch für gespeicherte Artikel kennen.

**Regel ohne Bedingung** trifft jeden Artikel im Geltungsbereich, unabhängig von „alle“ oder „eine“.
Darauf baut „Bei neuen Artikeln benachrichtigen“ je Abo (FA-E.3.7) auf.

**`notifyOnNew` wird abgeleitet statt gespeichert.** Ein Abo gilt als „benachrichtigen“, wenn es eine
eingeschaltete Regel nur für dieses Abo ohne Bedingung mit genau der Aktion „Benachrichtigung senden“
gibt. Eine eigene Spalte in `feed` könnte von der Regel abweichen, etwa wenn man die Regel löscht.

**Doppelte Aktionen** werden beim Speichern zusammengefasst. Nur „In Speicherordner speichern“ darf
mehrfach vorkommen, mit verschiedenen Ordnern. Je Regel und Artikel geht höchstens eine
Benachrichtigung raus.

**Mehrere Regeln blenden aus.** `hiddenByRuleId` merkt sich die erste Regel, die ausblendet.

**Ausgeblendete Artikel** fehlen in „Alle Artikel“, Feed-Ordnern und Abos und zählen nicht als
ungelesen. „Mit Stern“, Speicherordner und die Suche zeigen sie dagegen: Dort sucht man bewusst. Der
Schalter „Ausgeblendete zeigen“ in der Liste ist Teil der URL (`?hidden=1`) und wird nicht gespeichert.

**„Testen“** prüft die 500 neuesten Artikel nach Veröffentlichungsdatum, auch für einen noch nicht
gespeicherten Entwurf (`POST /api/rules/test`).

**„Auf vorhandene anwenden“** zählt zuerst (`dryRun=true`) für die Rückfrage, prüft dann alle Artikel
in Blöcken zu 500 und ändert sie per Massen-Update. Benachrichtigungen werden dabei nicht gesendet.

**Aufräumen.** Beim Abbestellen eines Abos und beim Löschen eines Feed-Ordners entfallen die Regeln, die
nur dafür gelten. Wird ein Speicherordner gelöscht, entfällt die Aktion „dort speichern“ (die Regel
bleibt). Beides löst die Datenbank über Fremdschlüssel bzw. eine gezielte Löschabfrage.

**KI-Bedingung (FA-E.2.8)** ist das Feld `AI` mit dem Operator `MATCHES` („trifft zu“); Details stehen
unter „KI-Erweiterungen“ bei FA-K.11.

## Benachrichtigungen (Abschnitt 10.3)

**Kodierung.** HTTP-Header sind nur für ASCII sicher. Titel und Tags mit Umlauten gehen deshalb als
RFC 2047 (`=?UTF-8?B?…?=`) raus, wie ntfy es ab Version 2.4 unterstützt. Der Nachrichtentext steht im
Body als UTF-8.

**Versand nach dem Commit, nacheinander.** Benachrichtigungen gehen erst nach erfolgreichem Speichern
der Artikel raus, in einem eigenen Thread, eine nach der anderen. So bremst ein langsamer ntfy-Server
den Abruf nicht, und die Zählung für die Drosselung stimmt. Eine Warteschlange, die einen Neustart
übersteht, gibt es nicht: Beim Beenden noch nicht gesendete Meldungen entfallen.

**Drosselung.** Gezählt werden gesendete Nachrichten je Regel in der letzten Stunde (gleitend). Die
zurückgehaltenen Artikel gehen als eine Sammelnachricht „N weitere Artikel für ‚Regel‘“, sobald die
Regel wieder senden darf. Ein Hintergrundjob prüft das jede Minute. Mit gesetzter App-Adresse führt
ihr Klick auf die Liste des Geltungsbereichs.

**Wiederholungen** bei Netzwerkfehlern, HTTP 5xx und 429: bis zu dreimal, mit 2, 4 und 8 Sekunden
Pause. Andere 4xx-Antworten (z. B. falsches Token) werden nicht wiederholt.

**Ruhezeit** in der Zeitzone des Systems (einstellbar über `reader.notifications.zone`). Sie darf über
Mitternacht gehen. Zurückgehaltene Artikel kommen am Ende als eine Sammelnachricht mit der Anzahl je
Regel.

**Klick-Links.** Standard ist das Original, weil das Smartphone die lokal laufende App meist nicht
erreicht. Mit gesetzter App-Adresse kann der Klick stattdessen `/article/{id}` öffnen. Diese Seite
zeigt den einzelnen Artikel und markiert ihn als gelesen.

**Zugangsdaten.** Token und Passwort liegen mit AES-GCM verschlüsselt in der Tabelle `setting`. Der
Schlüssel kommt aus `READER_SECRET` (per SHA-256 auf 256 Bit gebracht) oder aus `data/secret.key`, die
beim ersten Start entsteht. Unter Windows lassen sich POSIX-Rechte nicht setzen; die App schränkt die
Datei dort so weit ein, wie Java es erlaubt. Die API liefert nur `hasToken` und `hasPassword`. Beim
Speichern bedeutet ein fehlendes Feld „unverändert“, ein leeres „entfernen“. Passt der Schlüssel nicht
mehr, gelten die Zugangsdaten als nicht gesetzt (Warnung im Log, ohne Inhalt).

**Topic-Vorschlag.** Ist noch kein Topic gespeichert, schlägt die Oberfläche ein zufälliges aus 24
Zeichen (a–z, 0–9) vor, erzeugt mit `crypto.getRandomValues`.

**Log.** Jede Benachrichtigung landet in `notification_log` (gesendet, fehlgeschlagen, gedrosselt,
Ruhezeit, in Sammelnachricht). Die tägliche Bereinigung löscht Einträge, die älter als 30 Tage sind.

## Feed-Werkzeuge (Abschnitte 10.5 bis 10.7)

**Reihenfolge der Verarbeitung.** Jeder neue oder geänderte Artikel läuft so durch: Volltext statt
Feed-Inhalt (falls eingeschaltet und geladen), Entfernen-Selektoren aus „Inhalt“, Umschreib-Regeln in
ihrer Reihenfolge, dann erneut die HTML-Bereinigung aus FA-2.6. Erst danach greifen die Regeln aus
Abschnitt 10.2, damit sie den Text sehen, den auch der Nutzer sieht. Zusammenfassung und Lesezeit
entstehen aus dem Ergebnis.

**Feed-Fassung bleibt erhalten.** Weicht das Ergebnis vom Feed ab, merkt sich der Artikel Titel und
Inhalt aus dem Feed (`original_title`, `feed_content`, sonst `null`). Nur so kann „Auf vorhandene
anwenden“ geänderte Einstellungen sauber anwenden und eine gelöschte Regel wieder rückgängig machen.
Ob sich ein Eintrag beim nächsten Abruf geändert hat, wird an dieser Feed-Fassung gemessen, nicht am
bearbeiteten Text.

**Volltext laden (FA-K.1).** Der Extraktor ist eine eigene, schlanke Readability-Heuristik auf jsoup:
Erst `[itemprop=articleBody]`, ein einzelnes `article`, `main` oder `[role=main]`; sonst bewerten
Absätze ihre Eltern nach Textlänge und Kommas, Klassen wie `comment` oder `sidebar` ziehen ab, viele
Links mindern die Bewertung. Unter 200 Zeichen Text gilt die Erkennung als gescheitert, dann bleibt der
Feed-Inhalt. Der Selektor für den Haupttext ersetzt die Erkennung. Beim Abruf lädt die App höchstens
30 Seiten (nur neue Artikel, 4 parallel), „Auf vorhandene anwenden“ lädt die neuesten 100 neu; der
geladene Text liegt in `article.full_text` und wird für ältere Artikel wiederverwendet. Die Vorschau
lädt die Seite des neuesten Artikels immer live.

**Einstellungen je Feed.** `PUT /api/feeds/{id}/settings` ersetzt alle Einstellungen auf einmal.
Pausierte Abos überspringt der Zeitplan und „Alle aktualisieren“; „Abrufen“ im Kontextmenü wirkt
trotzdem. Das eigene Intervall ersetzt das globale, der Backoff aus FA-2.4 verdoppelt es weiterhin.
Selektoren werden beim Speichern mit jsoup geprüft, Muster mit RE2/J; höchstens 20 Entfernen-Selektoren
und 20 Umschreib-Regeln. Der User-Agent gilt für Feed und Volltext und darf nur ASCII enthalten.
„Auf vorhandene anwenden“ im Dialog speichert vorher, damit Vorschau, Speichern und Anwenden dieselben
Werte nutzen.

**Web-Feeds.** CSS-Selektoren statt XPath, weil jsoup sie direkt kann. Trifft der Link-Selektor ein
Element ohne `href`, gilt der erste Link darin; beim Bild ebenso mit `src`. Das Datum kommt aus
`datetime`, sonst aus dem Text; mit Datumsformat wird erst Deutsch, dann Englisch versucht, ohne Format
ISO-8601, RFC 1123 und `1.12.2026`. Daten ohne Zeitzone gelten in der Zeitzone des Systems. Höchstens
200 Einträge je Seite. Die Seiten-URL ist die Feed-Adresse; sie darf nur einmal abonniert sein, auch
für die Vorschau. Inhalt eines Eintrags ist die Zusammenfassung mit dem Bild darüber. Ändert sich der
Selektor, wird ETag und Last-Modified verworfen, damit der nächste Abruf die Seite neu liest.
JSON-Quellen (FA-E.5.5, Kann) sind nicht umgesetzt.

Bekannte Grenze: Ein Eintrag ohne Datum gilt ab dem ersten Abruf als veröffentlicht. Steht er nach der
Aufbewahrungsdauer noch auf der Seite und hat die Aufbewahrung ihn gelöscht, legt der nächste Abruf ihn
erneut als ungelesen an.

**OPML.** Web-Feeds bekommen Attribute im Namensraum `urn:x-rss-reader:opml:1` mit dem Präfix
`reader` (`reader:type="web"`, `reader:itemSelector` usw.). Den Namensraum deklariert der Export nur,
wenn es Web-Feeds gibt. Ungültige Selektoren in einer importierten Datei landen in der Fehlerliste des
Berichts. Die übrigen Einstellungen je Feed (Umschreib-Regeln usw.) exportiert die App nicht.

**Lesezeit.** Wörter im Klartext durch 200, aufgerundet, mindestens 1; Artikel ohne Text haben keine.
Für Artikel von vor dieser Version rechnet die Migration `V4__reading_time` (Java) die Lesezeit einmal
nach. Als Video gilt ein YouTube-Link, ein Enclosure `video/*` oder `media:content` mit Medium oder Typ
Video. Die Dauer kommt aus `media:content duration`, sonst aus `itunes:duration`; ein reiner Podcast
(Audio) zählt nicht als Video. Die Anzeige der Laufzeit ist in den Einstellungen abschaltbar und
standardmäßig aus (FA-E.7.3). Die Regel-Bedingung „Lesezeit länger als n Minuten“ (FA-E.7.4) ist
umgesetzt.

## Seiten speichern (Abschnitt 10.4)

**Ablauf.** `POST /api/pages` lädt die Seite mit denselben Limits wie ein Feed, liest Titel
(`og:title`, `twitter:title`, `<title>`, erstes `h1`), Autor (`author`, `article:author`, Profil-Links
werden verworfen), Datum (`article:published_time`, `datePublished`, sonst erstes `time[datetime]`, zuerst im `article`) und
Bild (`og:image`, sonst das erste Bild im Text) aus den Metadaten und zieht den Haupttext mit demselben
Extraktor wie „Volltext laden“ heraus. Findet er keinen, dient `og:description` als Inhalt. Ohne Datum
gilt der Zeitpunkt des Speicherns.

**Titel aus dem Dialog.** Der Titel im Request ist ein Ersatz: Er gilt nur, wenn die Seite sich nicht
laden lässt oder selbst keinen Titel hat. Das Bookmarklet füllt ihn mit `document.title`, sodass auch
eine nicht ladbare Seite (z. B. hinter einer Anmeldung) einen sinnvollen Namen bekommt. Ohne Titel
dient die Adresse als Titel. Eine nicht ladbare Seite wird mit `fetchFailed` gespeichert, die Antwort
nennt den Grund; „Erneut laden“ ersetzt Titel, Inhalt, Bild und Datum und lässt Lesestatus, Stern und
Speicherordner unverändert.

**Dubletten und Löschen.** Dieselbe Adresse (nach Normalisierung) wird nur einmal gespeichert; ein
zweites Speichern fügt nur die gewählten Speicherordner hinzu und antwortet mit `200` statt `201`. Weil
gespeicherte Seiten nie unter die Aufbewahrung fallen, gibt es an ihnen zusätzlich „Seite löschen“
(`DELETE /api/pages/{id}`), das sie endgültig und aus allen Speicherordnern entfernt.

**Gespeicherte Seiten in Listen.** „Gespeicherte Seiten“ ist wie „Mit Stern“ eine Sammlung: Sie zeigt
immer alle Seiten, neueste zuerst nach dem Zeitpunkt des Speicherns, unabhängig vom Filter „Ungelesen“.
Die Seitenleiste zeigt die Zahl der ungelesenen Seiten. In „Alle Artikel“ und den Feed-Ordnern
erscheinen Seiten nicht, in Speicherordnern und in der Suche schon. Regeln aus Abschnitt 10.2 laufen
nur für Artikel aus Abos.

**Bookmarklet und Feeds.** Das Bookmarklet öffnet `/save?url=…&title=…` in einem neuen Tab, sonst im
selben. Die Feeds, die eine Seite anbietet, nennt die Antwort von „Seite speichern“; „Abonnieren“
erscheint deshalb nach dem Speichern statt schon beim Öffnen des Dialogs. So wird die Seite nur einmal
geladen.

## Feed-Statistiken (Abschnitt 10.8)

**Zählung.** `feed_daily_stat` zählt je Abo und Tag neue und geöffnete Artikel. Neue Artikel zählen
am Tag ihrer Veröffentlichung (höchstens heute), nicht am Tag des Abrufs: So stimmt „Artikel pro Woche“
auch gleich nach dem Abonnieren, wenn der Feed seine letzten Einträge mitliefert. Die Migration
`V5__pages_stats` füllt die Zähler einmal aus den vorhandenen Artikeln. Tage gelten in der Zeitzone des
Servers. Zähler älter als 400 Tage löscht der Aufbewahrungslauf; beim Abbestellen verschwinden sie mit
dem Abo.

**Geöffnet.** Als geöffnet gilt ein Artikel, der aufgeklappt (in beiden Ansichten, auch über die
Tastatur) oder im Original geöffnet wurde. Jeder Artikel zählt nur einmal (`article.opened_at`), am Tag
des Öffnens. Das Frontend meldet die IDs gebündelt wie den Lesestatus an `POST /api/articles/opened`,
beim Verlassen der Seite per `sendBeacon`. „Geöffnet“ ist die Summe der geöffneten durch die Summe der
neuen Artikel der letzten 30 Tage, höchstens 100 %; ohne neue Artikel bleibt die Spalte leer.

**Spalten und Status.** „Artikel pro Woche“ ist die Summe der letzten 28 Tage geteilt durch 4.
„Letzter Artikel“ ist das neueste Veröffentlichungsdatum unter den gespeicherten Artikeln; die
Aufbewahrung behält die neuesten 200 je Abo, daher bleibt es erhalten. „Inaktiv“ heißt: dieser
Artikel (oder, ohne Artikel, das Abonnieren) liegt mehr als 90 Tage zurück. „Fehlerhaft“ hat Vorrang
und gilt ab dem ersten fehlgeschlagenen Abruf in Folge (`feed.error_since`, für schon fehlerhafte Abos
aus der Zeit vor dieser Version geschätzt als letzter Erfolg). Pausierte Abos zeigen ein Symbol, haben
aber keinen eigenen Status. Sind beide Filter an, zeigt die Tabelle inaktive und fehlerhafte Abos.

**Abbestellen.** Mehrere Abos werden nacheinander über `DELETE /api/feeds/{id}` abbestellt, wie aus
der Seitenleiste; ein eigener Sammel-Endpunkt war nicht nötig. Bricht es ab, nennt die Meldung, wie
viele schon abbestellt sind.

**Diagramm.** Statt Chart.js zeichnet eine kleine eigene SVG-Komponente die Balken: Für ein
Säulendiagramm mit einer Reihe lohnt keine weitere Abhängigkeit. Es zeigt 30 Tage über alle Abos oder
einen Feed-Ordner, mit Tooltip je Tag und einer Tabelle für Screenreader.

## KI-Erweiterungen (Abschnitt 9)

**Umfang.** Umgesetzt sind die Meilensteine 8 bis 11: Anbindung, Stufe 1 (FA-K.1 bis FA-K.4), Stufe 2
(FA-K.5 bis FA-K.8) und Stufe 3 (FA-K.9 bis FA-K.13). FA-K.1 („Volltext laden“) gibt es seit Abschnitt
10.6 je Abo und ohne KI. Statt der Tabelle `FilterRule` mit `Article.hiddenByRuleId` nutzt FA-K.11 die
Regel-Engine (FA-E.2.8), siehe unten; `/filter-rules` gibt es deshalb nicht.

**Eigener Client statt Spring AI.** `OpenAiCompatibleClient` nutzt `RestClient` mit dem JDK-HttpClient
und spricht nur `GET /models`, `POST /chat/completions` (auch gestreamt) und `POST /embeddings`. Basis-URL,
Schlüssel und Modelle kommen bei jedem Aufruf aus den Einstellungen, ein Neustart ist dafür nicht
nötig. Weiterleitungen folgt der Client nicht, damit der Schlüssel nur an die eingetragene Adresse
geht. 429 und 5xx wiederholt er zweimal (1 s, 2 s, oder `Retry-After`, höchstens 30 s). Fehlermeldungen
des Anbieters werden gekürzt und um den Schlüssel bereinigt, bevor sie in Logs oder Antworten landen.

**Ein Nadelöhr.** Alle Aufrufe laufen über `AiGateway`. Es prüft Hauptschalter, Modell, Tageslimit und
den Zustand des Endpunkts. 401 und 403 schalten alle KI-Funktionen ab, bis die Einstellungen gespeichert
werden; die Oberfläche nennt den Grund. Nach einem Netzwerkfehler oder Timeout sind die Knöpfe zwei
Minuten lang ausgegraut, damit nicht jede Aktion erneut auf den Timeout wartet; Speichern der
Einstellungen hebt das sofort auf. Gezählt wird jeder Chat-Aufruf, auch ein fehlgeschlagener, weil auch
er beim Anbieter Kosten verursachen kann. Das Tageslimit gilt bis Mitternacht in der Zeitzone des
Servers.

**Einstellungen.** Basis-URLs müssen `https` sein, außer für `localhost`, `127.0.0.1` und `::1`. Die
API-Schlüssel liegen wie die ntfy-Zugangsdaten AES-GCM-verschlüsselt in `setting`; die API gibt nur
„gesetzt“ und die letzten vier Zeichen zurück. Ohne eigenen Embedding-Endpunkt gelten Adresse und
Schlüssel des Chats; mit eigenem Endpunkt geht der Chat-Schlüssel nie dorthin. Die Funktionen, die Embeddings brauchen (FA-K.4 bis FA-K.7), sind nur zusammen mit
FA-K.2 schaltbar. Der Hinweis beim Einschalten nennt den Host, an den Artikeltexte gehen.

**Vektorindex.** `ArticleEmbedding` ist eine eigene indizierte Entität mit Kopien von `feedId` und
`publishedAt` als Filterfeldern; so bleibt der Volltextindex der Artikel unverändert. Das Vektorfeld wird
programmatisch über einen `HibernateOrmSearchMappingConfigurer` angelegt, weil die Dimension aus den
Einstellungen kommt und Hibernate Search sie beim Start festlegt. Der Index heißt
`article_vector_<Dimension>`: Nach einer Änderung der Dimension und einem Neustart entsteht ein frischer
Index, und der alte stört nicht. Bis zum Neustart sind die Vektor-Funktionen aus und die Oberfläche zeigt
„Neustart erforderlich“. Vektoren werden normiert gespeichert und mit `DOT_PRODUCT` verglichen; Vektoren
falscher Länge kommen nicht in den Index. Lese-, Stern- und Ausblende-Filter prüft die Datenbank nach der
Vektorsuche, weil sie sich zu oft ändern, um sie im Vektorindex aktuell zu halten.

**Embedding-Job.** Alle 30 Sekunden bis zu 50 Anfragen mit je 32 Artikeln, neueste zuerst. Liefert das
Modell eine andere Länge als eingestellt, hält der Job an und meldet die richtige Länge. Ändern sich
Modell oder Dimension, rechnet er alle Artikel neu und ersetzt die alten Vektoren nach und nach; bis
dahin zählen sie nicht.

**Dubletten.** Ein neuer Vektor wird mit den 10 nächsten aus anderen Abos innerhalb von 48 Stunden
verglichen. Ab der Schwelle tritt der Artikel dem Cluster des Treffers bei, sonst entsteht ein neuer. Je
Abo steht höchstens ein Artikel in einem Cluster. Leitartikel ist der älteste. Die Liste blendet die
anderen Artikel aus, wenn ihr Leitartikel in derselben Ansicht steht: In „Alle Artikel“ erscheint die
Meldung einmal mit „+2 Quellen“, in der Ansicht eines einzelnen Abos dessen eigener Artikel. Im Filter
„Ungelesen“ gilt das nur, solange der Leitartikel ungelesen ist; sonst wären ungelesene Dubletten
gezählt, aber nirgends zu sehen. Liest man den Leitartikel in der Oberfläche, markiert sie die anderen
Artikel des Clusters mit. „Alle als gelesen markieren“ gilt weiter nur für die gewählte Ansicht. Die
Suche zeigt alle Artikel eines Clusters einzeln.

**Zusammenfassung.** `GET /api/ai/articles/{id}/summary` liefert mit `Accept: text/event-stream` einen
SSE-Stream mit den Ereignissen `delta`, `done` und `failure` (nicht `error`, weil `EventSource` dieses
Ereignis selbst für Verbindungsabbrüche auslöst), sonst die gespeicherte Zusammenfassung als JSON oder
`204`. Eingabe sind höchstens 12.000 Zeichen Text, Ausgabe höchstens 400 Tokens. Die Oberfläche rendert
nur Aufzählungen und Fettdruck, ohne HTML.

**Ergebnisspeicher.** Chat-Ergebnisse liegen in `ai_result` mit einem SHA-256 über Prompt-Vorlagen,
Sprache und Eingabe. Eine geänderte Vorlage oder Sprache erzeugt also ein neues Ergebnis. Ergebnisse
ohne Artikel (Digests) löscht der Aufbewahrungslauf nach 30 Tagen, den Verbrauchszähler nach 400 Tagen.

**Prompts** liegen unter `src/main/resources/prompts/`. Artikeltexte stehen in `<article>`-Tags; ein
`<article` oder `</article` im Text wird entschärft, damit ein Artikel den Rahmen nicht schließen kann.

**Suche nach Bedeutung.** Reciprocal Rank Fusion (k = 60) über die ersten 200 Volltexttreffer und die
50 nächsten Vektoren. Reine Vektor-Treffer brauchen eine Ähnlichkeit von mindestens 0,25 und mindestens
75 % der des besten Treffers, sonst fände die Suche immer 50 Artikel, auch völlig unpassende. Die
Suchvektoren der letzten 100 Anfragen bleiben im Speicher, damit Blättern nichts kostet. Ist der
Endpunkt nicht erreichbar, antwortet die Suche mit Volltexttreffern und `mode=fulltext`.

**Ähnliche Artikel und Ordnervorschläge.** Ähnliche Artikel brauchen eine Ähnlichkeit von mindestens
0,5 und kommen nicht aus demselben Cluster. Ordnervorschläge vergleichen mit dem Mittelwert von
bis zu 200 Artikeln eines Ordners (mindestens 0,3) und lassen Ordner aus, in denen der Artikel schon
liegt.

**Digest.** Bis zu 100 ungelesene Artikel der Ansicht, neueste zuerst, werden vorab gierig nach
Ähnlichkeit zum Gruppen-Mittelwert gruppiert (ab 0,6, höchstens 15 Gruppen). Das Modell bekommt die
Gruppen mit Titel und Anfang des Textes und darf sie zusammenlegen; Artikel ohne Vektor stehen
einzeln. Die Antwort wird gegen ein JSON-Schema geprüft und bei einem Fehler einmal neu
angefordert. Unbekannte IDs fallen weg. „Abgedeckte Artikel als gelesen markieren“ nimmt nur die IDs aus
den Themen.

**Wichtig für dich (FA-K.9).** Signale liegen in `reading_signal` mit dem Schlüssel (Artikel, Art) statt
einer eigenen ID: Dasselbe Signal zweimal zählt einmal. Positiv sind Stern und Speichern (vom Backend
erfasst) sowie „Original öffnen“ und Aufklappen in der kompakten Ansicht; negativ ist Überscrollen,
ebenfalls nur in der kompakten Ansicht, weil man in der ausführlichen beim Scrollen mitliest. Ein
Artikel mit einem positiven Signal gilt als positiv, auch wenn er zuvor überscrollt wurde. Die
Oberfläche sendet Aufklappen, Öffnen und Überscrollen gebündelt an `POST /api/ai/signals` (beim
Verlassen per `sendBeacon`); ist die Funktion aus, werden keine Signale gesammelt. Trainiert wird
nachts um 3:30 Uhr (`reader.ai.ranking-cron`) oder über „Jetzt trainieren“, ab 50 positiven und
10 negativen Artikeln mit aktuellem Vektor, höchstens 5.000 je Klasse (die neuesten). Das Modell ist eine
logistische Regression auf dem Vektor plus einem Bias je Abo, klassengewichtet und mit L2-Regularisierung,
in Java ohne Bibliothek (Gradientenabstieg über alle Daten, 300 Runden). Es liegt in `ranking_model`
(eine Zeile) und gilt nur für das Embedding-Modell und die Dimension, mit denen es trainiert wurde.
Nach dem Training berechnet es `article.rank_score` für alle Artikel mit Vektor neu; neue Vektoren
bekommen ihren Score sofort. `sort=relevance` sortiert nach Score, Artikel ohne Score zuletzt, mit
eigenem Cursor (`S…`); es gilt für „Alle Artikel“, Abos und Feed-Ordner, nicht für Sammlungen. Die
Sortierung wird wie „Neueste/Älteste zuerst“ gespeichert; solange kein passendes Modell da ist,
sortiert die Oberfläche nach „Neueste zuerst“. Für die Sortierung gibt es keinen Index (sie läuft über
`coalesce`); mit 100.000 Artikeln bleibt das p95 der Listen trotzdem unter 200 ms. Die Signale
verlassen den Rechner nicht.

**Fragen (FA-K.10).** `POST /api/ai/ask` antwortet als SSE-Stream: zuerst `sources` mit den nummerierten
Quellen, dann `delta`, am Ende `done` oder `failure`; die Oberfläche liest ihn per `fetch`, weil
`EventSource` kein POST kann. Gesucht wird nur in Artikeln mit Stern, in Speicherordnern und in
gespeicherten Seiten: Volltexttreffer (ein Wort der Frage genügt) und, wenn Embeddings da sind, die
ähnlichsten Vektoren, verbunden per Reciprocal Rank Fusion; die besten acht gehen mit je höchstens
2.500 Zeichen an das Chat-Modell. Ohne solche Artikel oder ohne Treffer antwortet die App selbst, ohne
Anbieter. Antworten werden wie Digests gespeichert (30 Tage), dieselbe Frage zu denselben Quellen kostet
also nichts. Fragen sind höchstens 500 Zeichen lang.

**KI-Bedingung (FA-K.11, FA-E.2.8).** Eine Bedingung „KI-Bedingung trifft zu“ mit einer Beschreibung wie
„Gesponserte Beiträge“; die Aktionen sind die der Regel-Engine, nicht nur „ausblenden“ und „als gelesen
markieren“. Sie wird zuletzt geprüft: Das Modell wird nur gefragt, wenn die übrigen Bedingungen das
Ergebnis offenlassen (bei „alle“ müssen sie zutreffen, bei „eine“ darf keine zutreffen). Beim Abruf
werden die neuen Artikel vor der Schreib-Transaktion verarbeitet und die offenen Fragen gestellt, damit ein
langsamer Anbieter keine Datenbankverbindung hält: günstiges Modell, höchstens 20 Artikel je Anfrage
(Titel und 500 Zeichen Text), JSON `{"matches": [...]}` mit Schema-Prüfung und einem zweiten Versuch,
höchstens 100 Artikel je Abruf. Antworten werden je Beschreibung und Artikeltext gespeichert, sodass
„Testen“, „Auf vorhandene anwenden“ und ein erneuter Abruf nichts kosten. Ohne Antwort (Funktion aus,
Tageslimit, Fehler) trifft die Bedingung nicht zu: Im Zweifel bleibt ein Artikel sichtbar. Beim ersten
Abruf eines neuen Abos wird das Modell nicht gefragt, wie dort auch keine Benachrichtigungen gesendet
werden. „Testen“ und „Auf vorhandene anwenden“ prüfen Regeln mit KI-Bedingung nur an den neuesten
500 Artikeln und legen dem Modell höchstens 100 vor; das Ergebnis nennt, wie viele ungeprüft blieben.

**Übersetzung (FA-K.12).** Die Sprache eines Artikels schätzt das Backend aus Stoppwörtern
(zehn Sprachen, ab 15 Wörtern, mit deutlichem Abstand zur zweitbesten); bei Unsicherheit gibt es keinen
Knopf. „Übersetzen“ erscheint, wenn die erkannte Sprache von der Ausgabesprache der KI-Einstellungen
abweicht. Übersetzt wird ein schlankes HTML (`TranslationHtml`), damit Tabellen, Listen, Überschriften und
Links erhalten bleiben; der frühere Klartext machte aus Tabellen lose Zeilen. Bilder, eingebettete Inhalte
und alle Attribute fallen weg, nur `colspan`/`rowspan` bleiben. Links werden zu Platzhaltern `href="#1"`:
Das spart Tokens, und das Modell kann weder Adressen verfälschen noch eigene einschleusen. Gekürzt wird
nur zwischen ganzen Blöcken (höchstens 16.000 Zeichen HTML, Antwort bis 8.000 Tokens, Hinweis bei Kürzung).
Die Antwort bereinigt das Backend mit einer strengen jsoup-Allowlist und setzt nur bekannte Platzhalter
wieder als Links ein. Während des Streamings kommt das HTML ungeprüft an; das Frontend baut es deshalb
aus einer Allowlist mit neu erzeugten DOM-Knoten auf (`safeHtml`), statt es direkt einzusetzen. Die erste
Zeile ist der übersetzte Titel als Text. Gespeichert wird wie bei FA-K.3; „Original zeigen“ schaltet
zurück. Übersetzungen im alten Klartextformat zeigt das Frontend weiter als Absätze.

**Vorlesen (FA-K.13)** nutzt `speechSynthesis` des Browsers in Satzstücken bis 220 Zeichen, weil lange
Äußerungen in manchen Browsern abbrechen. Die Sprache kommt aus der Erkennung, bei gezeigter Übersetzung
aus der Ausgabesprache. Weil kein Anbieter beteiligt ist, ist der Schalter unabhängig vom Hauptschalter
und vom Endpunkt; ohne Web Speech API fehlt der Knopf.

## YouTube-Videos

**Feed-Adressen.** YouTube bietet je Kanal `/feeds/videos.xml?channel_id=UC…` und je Playlist
`?playlist_id=…`, jeweils mit den 15 neuesten Videos. Im Dialog „Abo hinzufügen“ werden Kanal- und
Playlist-Adressen direkt umgerechnet; bei einem Video lädt die App die Seite und nimmt die Kanal-ID daraus;
`/@name`-Seiten verweisen per `<link rel="alternate">` auf den Feed und laufen über die normale
Feed-Erkennung. „Shorts weglassen“ ersetzt den Kanal-Feed durch die Playlist `UULF…` (statt `UC…`).
Sie ist nicht dokumentiert und kann wegfallen; dann bleibt nur der Kanal-Feed mit Shorts. Ihr Feed heißt
nur „Videos“ und verweist auf sich selbst; bei diesen Kanal-Playlists (`yt:playlist:UU…`) nimmt der Parser
deshalb den Autor als Titel und dessen Adresse als Website. YouTube-Feeds
haben weder `content` noch `summary`: Der Parser nimmt dann `media:description` als Inhalt.

**Abspielen im Reader.** Der offizielle eingebettete Player (`youtube-nocookie.com/embed/<id>`), kein
eigener Player über interne YouTube-Schnittstellen. Der Rahmen entsteht erst auf Klick, damit beim
Lesen keine Anfrage an YouTube geht; es läuft immer höchstens ein Video. Die Video-ID kommt aus dem
Artikel-Link und wird in Backend und Frontend gegen `[A-Za-z0-9_-]{11}` geprüft. Die CSP erlaubt als
einzigen Rahmen `frame-src https://www.youtube-nocookie.com`; der Rahmen hat eine `sandbox` ohne
Zugriff auf den Reader. Weil die Seite `Referrer-Policy: no-referrer` sendet, YouTube eingebettete
Videos ohne Referer aber ablehnt (Fehler 153), setzt der Rahmen selbst
`referrerpolicy="strict-origin-when-cross-origin"`: YouTube sieht nur die Adresse des Readers, nicht
den Artikel. Abspielen zählt als „Original geöffnet“.

**Transkripte mit yt-dlp.** Für fremde Videos gibt es keine offizielle Schnittstelle für Untertitel (die
Captions-API der YouTube Data API verlangt OAuth des Kanalinhabers), und die Untertitel-Adressen der
Videoseite liefern ohne weitere Tokens leere Antworten. Die App ruft deshalb das separat installierte
Programm [yt-dlp](https://github.com/yt-dlp/yt-dlp) auf, das YouTubes Änderungen laufend nachzieht,
statt das selbst nachzubauen. yt-dlp lädt mit `--skip-download --write-subs --write-auto-subs` nur
Untertitel im WebVTT-Format in ein temporäres Verzeichnis. Der erste Aufruf fordert nur `.*-orig` an, die
automatische Spur in der gesprochenen Sprache; nur ohne sie folgt ein zweiter mit `reader.video.sub-langs`
(Standard `de,en`, in dieser Reihenfolge bevorzugt). Im Test mit echten Videos (Dezember 2026) antwortete
YouTube schon auf die zweite Sprache eines Aufrufs mit 429 (Too Many Requests); bei einem englischen Video
wäre „de“ ohnehin nur eine maschinelle Übersetzung. Endet yt-dlp mit Fehler, hat aber Untertitel
geschrieben, werden diese verwendet. Die Video-ID wird vor
dem Aufruf geprüft (11 Zeichen `[A-Za-z0-9_-]`) und steht hinter `--`; der Aufruf läuft mit
`--ignore-config` und Zeitlimit (2 Minuten). Aus dem WebVTT werden Zeitangaben, Tags, Geräuschmarken wie
`[Musik]` und die Wiederholungen automatischer Untertitel (jede Zeile erscheint dort zwei- bis dreimal)
entfernt.

**Hintergrundjob.** Mit dem Schalter „Neue YouTube-Videos aus dem Transkript zusammenfassen“ läuft alle
2 Minuten ein Durchlauf: höchstens 3 neue Videos (Artikel mit YouTube-Link, höchstens 3 Tage alt, nicht
ausgeblendet), fällige Wiederholungen, dann höchstens 3 Zusammenfassungen. Automatische Untertitel
entstehen oft erst Stunden nach dem Hochladen: Ohne Untertitel wird es alle 3 Stunden erneut versucht,
höchstens viermal; bei einem Fehler von yt-dlp stündlich, höchstens dreimal; eine fehlgeschlagene
Zusammenfassung höchstens dreimal. Ältere Videos und alle weiteren Versuche gehen über „Video
zusammenfassen“ am Artikel. Je Video arbeitet nur einer, Job oder Knopfdruck; der Job lädt den Stand vor jedem
Video neu, damit er von Hand Erzeugtes nicht überschreibt. Ohne yt-dlp holt der Job keine Transkripte; der Grund steht in den
KI-Einstellungen und im Tooltip des Knopfs.

**Zusammenfassung.** Eigene Vorlage `video-summary.txt`: vier bis sechs Kernpunkte, höchstens 150 Wörter,
ohne Sponsoren und Aufrufe zum Abonnieren; dem Modell gehen höchstens 30.000 Zeichen Transkript zu.
Gespeichert wird in der Tabelle `video_transcript` (Transkript bis 200.000 Zeichen, Zusammenfassung und
Modell), nicht im Ergebnis-Speicher von FA-K.3: Die Zusammenfassung bleibt erhalten, wenn das Chat-Modell
wechselt, und wird nicht neu bezahlt. Gelöscht wird sie mit dem Artikel. Sie ersetzt in der Liste den
Anrisstext (Kernpunkte mit „·“ verbunden, mit Video-Symbol), weil YouTube-Beschreibungen meist aus Links
und Werbung bestehen; im aufgeklappten Artikel steht sie oben als „Video-Zusammenfassung“, das Transkript
lässt sich aufklappen. Bei YouTube-Artikeln ersetzt „Video zusammenfassen“ den Knopf „Zusammenfassen“, der
nur die Beschreibung hätte. Die Aufrufe zählen zum Tageslimit.

## KI-Einschätzung

Ob ein Artikel von einer KI geschrieben wurde, schätzt das Chat-Modell auf Knopfdruck ein (Schalter
`authorship`, aus). Verlässlich ist das nicht; spezialisierte Detektoren sind es auch nicht, und ein
eigener Detektor (Perplexität, Stilmerkmale) wäre ohne Zugriff auf Token-Wahrscheinlichkeiten nicht
besser. Deshalb:

- **Nur auf Knopfdruck**, nicht im Hintergrund für jeden Artikel: Das spart Kosten und Tageslimit, und
  eine Zahl in der Liste würde verlässlicher wirken, als sie ist.
- **Begründung statt nur Zahl**: Das Modell nennt bis zu drei Merkmale dafür und dagegen. Die Oberfläche
  zeigt drei Stufen (unter 35 %, 35 bis 65 %, über 65 %), die Zahl, Modell und Textgrundlage und
  immer den Hinweis, dass die Einschätzung unsicher ist.
- **Zurückhaltung im Prompt**: Werte unter 15 oder über 85 nur bei sehr deutlichen Hinweisen; formelhafte
  Redaktionstexte und Pressemitteilungen werden ausdrücklich genannt.
- **Mindestens 80 Wörter**, sonst kein Aufruf. Bei Videos fehlt der Knopf, weil nur die Beschreibung
  vorliegt.

Die Antwort ist JSON (`response_format: json_object`, nicht gestreamt); ist sie ungültig, wird einmal
wiederholt. Gespeichert wird wie bei FA-K.3 (`ai_result`, Art `AUTHORSHIP`) als bereinigtes JSON.

## Reasoning-Modelle

Reasoning-Modelle (z. B. `nvidia/nemotron-3.5-lightning`) denken vor der Antwort nach, und diese Tokens
zählen zu `max_tokens`. Mit den knappen Budgets der Funktionen (400 bis 500 Tokens) kam dann
`finish_reason: "length"` ohne Text. Der Client schaltet das Nachdenken nicht ab: Der OpenRouter-Parameter
`reasoning.effort: "none"` lehnen Modelle mit Pflicht-Reasoning ab, und andere OpenAI-kompatible Server
kennen ihn nicht. Stattdessen wiederholt er eine Anfrage, die mit `length` ohne Text endet, einmal mit
8.000 zusätzlichen Tokens und merkt sich Endpunkt und Modell (bis zum Neustart). Auch Reasoning-Text oder
`completion_tokens_details.reasoning_tokens` in einer Antwort führt zur Reserve. `max_tokens` ist nur
eine Obergrenze; bezahlt wird, was das Modell tatsächlich erzeugt, die Länge der Antwort regeln die
Prompts. Beim Streaming ist die Wiederholung unsichtbar, weil ohne Text noch nichts angezeigt wurde. Ein
leerer Text gilt als Fehler, und die Meldung nennt den `finish_reason`. Die Migration V9 gibt Videos, deren
Zusammenfassung an der leeren Antwort gescheitert war, ihre Versuche zurück.

Die Reserve reichte nicht immer: Nemotron dachte beim Übersetzen eines langen HTML-Artikels auch mit
16.000 Tokens nur nach. Bei OpenRouter steuert der Client das Nachdenken deshalb direkt. `GET /models`
nennt je Modell `reasoning.mandatory` und `supported_efforts`; der Client holt die Liste einmal am Tag
und schickt `reasoning: {"effort": "none"}`, wenn das Modell die Stufe kennt, `{"enabled": false}` bei
Modellen ohne Stufen und Pflicht, sonst die kleinste erlaubte Stufe. Andere Anbieter bekommen den
Parameter nicht, und ohne Modellliste geht es mit der Reserve weiter.

**Timeouts beim Streaming.** Spring schließt bei gesetztem Read-Timeout den Antwort-Stream nach Ablauf,
auch wenn noch Daten kommen; lange Übersetzungen brachen so nach 60 Sekunden mit „nicht erreichbar:
IOException“ ab. Gestreamte Anfragen laufen deshalb direkt über den JDK-`HttpClient`: `HttpRequest.timeout`
begrenzt die Wartezeit bis zum Beginn der Antwort, danach schließt ein Wächter den Stream nur, wenn so
lange keine Zeile ankommt (auch Keep-alive-Kommentare zählen). Ohne Streaming begrenzt der Timeout weiter
die ganze Antwort; läuft er dabei ab, heißt die Meldung jetzt „nicht rechtzeitig geantwortet“.

## Startzeit

Gemessen auf dem Entwicklungsrechner (Windows 11, Java 21): `java -jar target/rss-reader.jar` startet
in 10 bis 17 Sekunden. Der größte Teil ist Laden und Prüfen der rund 20.000 Klassen aus dem
verschachtelten JAR (Hibernate ORM, Hibernate Search, Lucene, Spring), kaum CPU-Zeit im Anwendungscode.
`bootstrap-mode: deferred` und Lazy-Initialisierung brachten keinen messbaren Gewinn.

Die Skripte `scripts/start.sh` und `scripts/start.ps1` entpacken das JAR (`-Djarmode=tools extract`)
und erzeugen beim ersten Start ein CDS-Archiv (Class Data Sharing) mit einem Trainingslauf
(`-XX:ArchiveClassesAtExit`, `-Dspring.context.exit=onRefresh`, gut eine Minute, einmal je Build).
Danach startet die Anwendung in 3 bis 4 Sekunden. Das erfüllt die Vorgabe von unter 10 Sekunden. Der
Suchindex wird in beiden Fällen im Hintergrund aufgebaut und verzögert den Start nicht.

## Sicherheit

**Keine Anmeldung, nur lokal.** Die App wird von einem Nutzer auf dem eigenen Rechner verwendet.
Anmeldung und die Anbindung von Reader-Apps (Google-Reader- und Fever-API) sind aus den Anforderungen
gestrichen (Abschnitt 10.1 entfallen).

**CSRF ohne Anmeldung.** Ein Filter lehnt schreibende Aufrufe unter `/api` ab, deren `Origin`-Header
weder zum `Host` noch zu `reader.allowed-origins` passt. So kann eine fremde Website im Browser des
Nutzers keine Abos anlegen oder löschen. Aufrufe ohne `Origin` (z. B. curl) sind erlaubt.

**Content-Security-Policy.** `script-src 'self'` ohne `unsafe-inline`. Für Styles ist `unsafe-inline`
nötig, weil Quasar Inline-Styles setzt. Bilder und Medien dürfen von überall kommen, weil Feed-Inhalte
sie von fremden Servern einbinden. Zusätzlich `Referrer-Policy: no-referrer`, damit Feed-Server beim
Laden von Bildern nicht sehen, was man liest.

**Externe Links** im bereinigten Inhalt erhalten `target="_blank" rel="noopener noreferrer"`, Bilder
`loading="lazy"`. `srcset` wird entfernt, weil es relative Adressen enthalten kann, die jsoup nicht
auflöst.

## OPML

**Import.** Verschachtelte Ordner werden zu einem Feed-Ordner mit dem Pfad als Name zusammengefasst
(„Technik / Linux“), weil das Datenmodell nur eine Ebene kennt. Der Name des Abos kommt aus `title`,
sonst `text`. Er wird als Titel übernommen, nicht als eigener Name, damit der Feed beim ersten Abruf
seinen echten Titel setzen kann. Bereits vorhandene und doppelte Adressen werden übersprungen, Adressen
mit anderem Schema als `http`/`https` als fehlerhaft gemeldet. Die neuen Abos werden nach dem Commit im
Hintergrund abgerufen.

## Performance-Messung

Das Seed-Skript (`PerfDataSeeder`, Profil `perf`) schreibt per JDBC-Batch statt über JPA, weil 100.000
Artikel über JPA mehrere Minuten bräuchten. Die Sequenzen werden danach hinter die höchste ID gesetzt.
Die Messung (`PerformanceTest`, Tag `perf`) läuft nur mit `./mvnw -Pperf verify` und nutzt eine
Datei-Datenbank unter `target/perf-data`, die spätere Läufe wiederverwenden.
