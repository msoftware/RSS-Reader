# RSS Reader

Selbst gehosteter Feed-Reader für einen Nutzer im Stil des Google Reader. Er abonniert RSS- und
Atom-Feeds, zeigt die Artikel in einer kompakten oder erweiterten Liste und markiert sie beim
Durchscrollen automatisch als gelesen. Mit Sternen, Speicherordnern, Volltextsuche, OPML-Import und
-Export, Tastaturkürzeln sowie Regeln, die neue Artikel automatisch markieren, speichern, ausblenden
oder als Push-Nachricht über [ntfy](https://ntfy.sh/) melden. Seiten ohne Feed lassen sich über
CSS-Selektoren abonnieren, und je Abo gibt es Volltext, Umschreib-Regeln und ein eigenes Intervall.
Beliebige Webseiten lassen sich per Bookmarklet speichern, und eine Statistik-Seite hilft beim Aufräumen
der Abos. Optional fassen KI-Funktionen über einen OpenAI-kompatiblen Endpunkt Artikel zusammen, bündeln
dieselbe Meldung aus mehreren Abos, suchen nach Bedeutung, schreiben einen Digest, sortieren nach
„Wichtig für dich“, beantworten Fragen aus den gemerkten Artikeln, prüfen Regeln in normaler Sprache und
übersetzen. Vorlesen läuft im Browser.

Wie man den Reader im Alltag benutzt, erklärt die ausführliche [Anleitung](docs/ANLEITUNG.md). Die
Einrichtung der KI-Funktionen mit OpenRouter beschreibt [KI-Funktionen konfigurieren](docs/KI-KONFIGURATION.md).

Backend: Spring Boot 4.2, Hibernate ORM 7, H2 (Datei), Flyway, ROME, jsoup, Hibernate Search mit Lucene.
Frontend: Vue 3, Quasar 2, Pinia, Vue Router, Axios. Beides wird zu einem JAR gebaut.

## Voraussetzungen

- Java 21 oder neuer
- Für den Build ist nichts weiter nötig: Maven kommt über den Wrapper (`mvnw`), Node.js und npm
  installiert das `frontend-maven-plugin` lokal unter `frontend/node`.
- Für die Frontend-Entwicklung ohne Maven: Node.js 24 (siehe `frontend/package.json`).

## Bauen und starten

```bash
./mvnw verify                      # baut Frontend und Backend, führt alle Tests aus
java -jar target/rss-reader.jar    # startet auf http://127.0.0.1:8080
```

Unter Windows `mvnw.cmd` statt `./mvnw`.

### Schneller Start

`java -jar` startet je nach Rechner in 10 bis 17 Sekunden, weil die JVM rund 20.000 Klassen aus dem
JAR laden und prüfen muss. Die Startskripte entpacken das JAR und legen beim ersten Start ein
CDS-Archiv an (einmalig gut eine Minute, nach jedem neuen Build erneut). Danach startet die Anwendung in
3 bis 4 Sekunden:

```bash
scripts/start.sh                    # Linux, macOS, Git Bash
powershell -File scripts\start.ps1  # Windows
```

Argumente werden durchgereicht (z. B. `scripts/start.sh --server.port=9090`). Der Datenordner liegt
wie bei `java -jar` unter `./data` im aktuellen Verzeichnis.

Die Anwendung lauscht standardmäßig nur auf `127.0.0.1`. Die Daten liegen unter `./data`
(relativ zum Arbeitsverzeichnis):

| Pfad | Inhalt |
| --- | --- |
| `data/reader.mv.db` | H2-Datenbank |
| `data/index/` | Suchindex (Lucene), wird bei Bedarf aus der Datenbank neu aufgebaut |

Der Pfad lässt sich ändern:

```bash
java -jar target/rss-reader.jar --reader.data-dir=/var/lib/rss-reader
```

### Wichtige Einstellungen

| Eigenschaft | Standard | Bedeutung |
| --- | --- | --- |
| `server.address` | `127.0.0.1` | Adresse, auf der die App lauscht |
| `server.port` | `8080` | Port |
| `reader.data-dir` | `./data` | Datenordner |
| `reader.fetch.timeout` | `15s` | Zeitlimit je Abruf |
| `reader.fetch.max-size` | `5MB` | Größenlimit je Feed |
| `reader.fetch.parallelism` | `4` | Gleichzeitige Abrufe |
| `reader.retention.cron` | `0 30 3 * * *` | Zeitpunkt der täglichen Bereinigung |
| `reader.retention.keep-per-feed` | `200` | So viele neueste Artikel je Abo löscht die Bereinigung nie |
| `reader.allowed-origins` | leer | Zusätzlich erlaubte Origins für schreibende API-Aufrufe |
| `reader.notifications.hourly-limit` | `10` | Höchstens so viele Benachrichtigungen je Regel und Stunde |
| `reader.notifications.zone` | Systemzeitzone | Zeitzone für die Ruhezeit |
| `reader.video.yt-dlp-command` | `yt-dlp` | Aufruf von yt-dlp für YouTube-Transkripte, z. B. `C:/Tools/yt-dlp.exe` |
| `reader.video.sub-langs` | `de,en` | Untertitel-Sprachen, falls ein Video keine automatische Spur in der gesprochenen Sprache hat |
| `READER_SECRET` (Umgebung) | leer | Schlüssel für gespeicherte Zugangsdaten statt `data/secret.key` |

Abrufintervall, Aufbewahrungsdauer, Ansicht, Sortierung und dunkles Farbschema stellt man in der
Oberfläche unter „Einstellungen“ ein, ebenso Regeln und Benachrichtigungen.

### Regeln und Benachrichtigungen

Unter „Einstellungen → Regeln verwalten“ prüfen Regeln jeden neuen Artikel beim Abruf, zum Beispiel
„Titel enthält ‚Release‘ → Stern setzen und benachrichtigen“. „Testen“ zeigt, welche der letzten 500
Artikel getroffen wären, „Auf vorhandene anwenden“ wirkt nachträglich (ohne Benachrichtigungen).
Aus einem geöffneten Artikel heraus legt „Regel erstellen“ eine Regel mit Abo und Autor als Vorschlag an.

Für Push-Nachrichten unter „Einstellungen → Benachrichtigungen (ntfy)“ ein Topic eintragen und in der
ntfy-App dasselbe Topic abonnieren. Auf ntfy.sh kann jeder ein Topic lesen, der den Namen kennt: Ein
zufälliges Topic, ein Zugangstoken oder ein eigener ntfy-Server schützen davor. Token und Passwort
liegen mit AES-GCM verschlüsselt in der Datenbank, der Schlüssel in `data/secret.key`. Einzelne Abos
melden neue Artikel auch direkt über ihr Kontextmenü („Bei neuen Artikeln benachrichtigen“).

### Feed-Werkzeuge

- **YouTube:** Im Dialog „Abo hinzufügen“ die Adresse eines Kanals (`/@name`, `/channel/UC…`), einer
  Playlist oder eines Videos eingeben; die App abonniert den Feed des Kanals bzw. der Playlist (die
  15 neuesten Videos). „Shorts weglassen“ nimmt den Kanal-Feed ohne Shorts. „Abspielen“ am
  aufgeklappten Video zeigt den YouTube-Player (youtube-nocookie.com) direkt im Reader.
- **Webseite ohne Feed:** Im Dialog „Abo hinzufügen“ die Quelle „Webseite ohne Feed“ wählen und
  CSS-Selektoren für Eintrag, Titel und Link angeben (optional Datum, Zusammenfassung, Bild).
  „Vorschau“ zeigt die ersten zehn Einträge. JavaScript auf der Seite wird nicht ausgeführt.
- **Feed-Einstellungen** (Kontextmenü eines Abos): Titel, Ordner, eigenes Abrufintervall, Pause,
  User-Agent, „Volltext laden“, Selektoren zum Entfernen und Umschreib-Regeln. „Vorschau“ zeigt den
  neuesten Artikel vorher und nachher, „Auf vorhandene anwenden“ verarbeitet die gespeicherten Artikel
  neu und lässt Lesestatus, Stern und Speicherordner unverändert.
- **Lesezeit** steht neben dem Datum (kompakte Ansicht: im Tooltip). Unter „Einstellungen“ lässt sich
  für Videos die Laufzeit einschalten.

### Seiten speichern und Statistik

- **Seite speichern** (Symbol in der Kopfzeile): Adresse eingeben, Speicherordner wählen. Die App legt
  den Haupttext der Seite ab; sie steht unter „Gespeicherte Seiten“ und wird nie automatisch gelöscht.
  Das **Bookmarklet** unter „Einstellungen“ in die Lesezeichenleiste ziehen: Ein Klick darauf öffnet
  die aktuelle Seite direkt im Speicherdialog, bietet sie einen Feed an, lässt er sich dort abonnieren.
- **Statistiken** (Menü oben rechts): Artikel pro Woche, letzter Artikel, ungelesene, geöffnete und
  gespeicherte Artikel je Abo, dazu der Status (inaktiv seit 90 Tagen, fehlerhaft). Mit den Filtern
  „Nur inaktive“ und „Nur fehlerhafte“ und der Mehrfachauswahl lassen sich Abos gesammelt abbestellen.

### KI-Funktionen (optional)

Ohne Einrichtung bleibt alles aus und die App ruft keinen KI-Dienst auf. Unter „Einstellungen →
KI-Funktionen“ einen OpenAI-kompatiblen Endpunkt eintragen:

- **OpenRouter** (voreingestellt): Basis-URL `https://openrouter.ai/api/v1`, API-Schlüssel, ein
  Chat-Modell und ein Embedding-Modell (z. B. `openai/text-embedding-3-small`).
- **Lokal**, z. B. Ollama oder LM Studio: Basis-URL `http://localhost:11434/v1` bzw.
  `http://localhost:1234/v1`, ohne Schlüssel. Andere Adressen müssen `https` sein.

„Speichern und Verbindung testen“ prüft Modellliste, Chat und Embeddings und zeigt die gelieferte
Vektorlänge. Passt sie nicht zu „Dimensionen“, den angezeigten Wert eintragen; eine geänderte Dimension
wird erst nach einem **Neustart** wirksam. Danach jede Funktion einzeln einschalten:

- **Zusammenfassung** (`z` oder Knopf am aufgeklappten Artikel), gestreamt und gespeichert.
- **Embeddings** rechnet im Hintergrund Vektoren für alle Artikel (Fortschritt in den Einstellungen).
  Darauf bauen auf: **Dubletten** („+2 Quellen“ in der Liste), **Suche nach Bedeutung** (Schalter neben
  der Trefferzahl), **ähnliche Artikel** unter einem Artikel und **Vorschläge** im Dialog „Speichern in …“.
- **Digest** (Knopf über der Liste): die ungelesenen Artikel der Ansicht nach Themen.
- **Wichtig für dich** (Sortierung über der Liste, braucht Embeddings): lernt aus Stern, Speichern,
  „Original öffnen“ sowie Aufklappen und Überscrollen in der kompakten Ansicht. Ab 50 positiven Signalen
  nachts trainiert oder über „Jetzt trainieren“; die Signale bleiben auf dem Rechner.
- **Frage stellen** (Sprechblase in der Kopfzeile): Antworten nur aus Artikeln mit Stern und
  gespeicherten Artikeln, mit nummerierten Quellen.
- **KI-Bedingungen** in Regeln: Feld „KI-Bedingung“, z. B. „Gesponserte Beiträge“ ausblenden. Das
  günstige Modell prüft neue Artikel, höchstens 20 je Anfrage.
- **Übersetzen** an Artikeln in einer anderen Sprache als der Ausgabesprache, gespeichert wie die
  Zusammenfassung.
- **KI-Einschätzung** auf Knopfdruck: wie wahrscheinlich ein Artikel von einer KI stammt, mit Merkmalen
  dafür und dagegen und dem Hinweis, dass das unsicher ist.
- **Vorlesen** über die Stimmen des Browsers, auch ohne Endpunkt.
- **YouTube-Videos zusammenfassen**: Für neue Videos aus YouTube-Abos holt die App im Hintergrund das
  Transkript (die Untertitel) und fasst es mit dem Chat-Modell zusammen. Die Kernpunkte stehen in der
  Liste statt der Videobeschreibung und oben im aufgeklappten Artikel. Dafür muss
  [yt-dlp](https://github.com/yt-dlp/yt-dlp) installiert sein (`winget install yt-dlp`,
  `brew install yt-dlp` oder `pip install yt-dlp`); liegt es nicht im `PATH`, den Pfad mit
  `--reader.video.yt-dlp-command=…` angeben. Die App lädt nur Untertitel, keine Videos.

Artikeltexte, Video-Transkripte und gestellte Fragen gehen dabei an den eingetragenen Anbieter. Der API-Schlüssel liegt verschlüsselt in der
Datenbank (wie die ntfy-Zugangsdaten). Ein Tageslimit (Standard 200 Chat-Aufrufe) begrenzt die Kosten.

## Backup

Ein Backup ist eine Kopie des Datenordners **bei gestoppter Anwendung**:

```bash
# Anwendung beenden, dann:
cp -r data data-backup-$(date +%F)
```

Zum Wiederherstellen die Anwendung stoppen, `data` durch die Kopie ersetzen und neu starten. Fehlt
der Ordner `data/index` oder passt er nicht zur Datenbank, baut die Anwendung den Suchindex beim Start
im Hintergrund neu auf. Zusätzlich sichert der OPML-Export („Menü → OPML-Export“) die Abo-Liste.
Die Datei `data/secret.key` gehört zum Backup: Ohne sie sind gespeicherte ntfy-Zugangsdaten nicht mehr
lesbar und müssen neu eingegeben werden, ebenso die API-Schlüssel der KI-Funktionen.

## Nur lokal betreiben

Die Anwendung ist für einen Nutzer auf dem eigenen Rechner gedacht und hat keine Anmeldung. Sie lauscht
deshalb nur auf `127.0.0.1`. Wer `server.address` ändert, macht alle Abos, Artikel und Einstellungen
ohne Schutz im Netz zugänglich.

Schreibende API-Aufrufe mit fremdem `Origin`-Header lehnt die App ab. So kann eine fremde Website im
Browser keine Abos anlegen oder löschen (Schutz vor CSRF).

Auf einem Server bleibt die App auf `127.0.0.1`; davor gehört ein Reverse Proxy mit HTTPS und Passwort.
Weil die App hinter dem Proxy ihre öffentliche Adresse nicht kennt, braucht sie
`--reader.allowed-origins=https://rss.example.com` (oder der Proxy reicht den `Host`-Header durch),
sonst lehnt sie Änderungen mit „Anfrage von fremder Herkunft abgelehnt“ ab. Beispiele für nginx, Caddy
und systemd stehen in der [Anleitung](docs/ANLEITUNG.md#auf-einem-eigenen-server-betreiben).

## Entwicklung

Backend im Profil `dev` (H2-Konsole unter `/h2-console`, Swagger UI unter `/swagger-ui.html`):

```bash
./mvnw -Dskip.frontend=true spring-boot:run -Dspring-boot.run.profiles=dev
```

Frontend mit Hot Reload auf http://localhost:9000 (leitet `/api` an Port 8080 weiter):

```bash
cd frontend
npm ci
npm run dev
```

### Tests

| Befehl | Inhalt |
| --- | --- |
| `./mvnw verify` | Backend-Tests (JUnit), Frontend-Unit-Tests (Vitest), Abdeckungsprüfung Service-Schicht ≥ 80 % |
| `./mvnw -Dskip.frontend=true test` | Nur Backend-Tests |
| `cd frontend && npm run test` | Nur Frontend-Unit-Tests |
| `cd frontend && npm run lint:check && npm run typecheck` | Prettier, ESLint, TypeScript |
| `cd frontend && npm run test:e2e` | Playwright-E2E-Tests gegen das gebaute JAR (vorher `./mvnw package`) |
| `./mvnw -Pperf verify` | Performance-Messung, siehe unten |
| `OPENROUTER_API_KEY=… ./mvnw -Dskip.frontend=true test -Dtest=OpenRouterLiveTest` | Optionaler Test gegen OpenRouter (kostet einige Tokens; Modelle über `OPENROUTER_CHAT_MODEL`, `OPENROUTER_EMBEDDING_MODEL`) |

Die E2E-Tests starten selbst einen Fixture-Server für Test-Feeds (Port 18181) und das JAR mit leerem
Datenordner (Port 18080). Der Fixture-Server simuliert auch einen OpenAI-kompatiblen Endpunkt für die
KI-Tests; kein Test ruft einen echten KI-Dienst auf. Einmalig `npx playwright install chromium` ausführen, falls noch kein
Browser für Playwright installiert ist.

### Performance-Messung

Das Profil `perf` legt beim ersten Start 200 Abos in 10 Feed-Ordnern und 100.000 Artikel an
(`PerfDataSeeder`) und ruft keine Feeds ab. Zum Ausprobieren in der Oberfläche:

```bash
java -jar target/rss-reader.jar --spring.profiles.active=perf   # Daten unter ./data-perf
```

`./mvnw -Pperf verify` führt `PerformanceTest` aus: Es legt die Daten unter `target/perf-data` an,
wartet auf den Suchindex und misst das 95. Perzentil von `GET /api/articles`, `GET /api/search` und
`POST /api/articles/mark-read` (Ziele: 300 ms, 500 ms, 100 ms). Die Ergebnisse stehen als Zeilen mit
`PERF` in der Ausgabe. Der erste Lauf dauert wegen des Seeds und des Indexaufbaus einige Minuten.

## Tastaturkürzel

`?` in der Oberfläche zeigt die Übersicht. Die wichtigsten: `j`/`k` nächster/vorheriger Artikel,
`s` Stern, `b` Speichern in …, `m` gelesen/ungelesen, `v` Original öffnen, `z` zusammenfassen (KI),
`Shift`+`A` alle als gelesen, `1`/`2` erweiterte/kompakte Ansicht, `/` Suche.

## Projektstruktur

```
├── pom.xml, mvnw, mvnw.cmd
├── docs/DECISIONS.md            Entscheidungen, die das Anforderungsdokument offen lässt
├── docs/ANLEITUNG.md            Anleitung für Nutzer
├── docs/KI-KONFIGURATION.md     KI-Einrichtung mit OpenRouter
├── src/main/java/de/example/reader/
│   ├── domain/                  JPA-Entitäten
│   ├── repository/              Spring Data und Listenabfragen mit Cursor
│   ├── service/                 Abos, Artikel, Abruf, Aufbewahrung, Seiten, Statistik, Einstellungen
│   ├── fetch/                   HTTP-Abruf, Parser (ROME), Feed-Erkennung, HTML-Bereinigung
│   ├── process/                 Volltext, Umschreib-Regeln, Lesezeit, Web-Feeds, Seiten auslesen
│   ├── search/                  Hibernate Search: Analyzer, Suche, Indexpflege
│   ├── opml/                    Import und Export
│   ├── rules/                   Regel-Engine, Regeln verwalten, testen und anwenden
│   ├── notify/                  ntfy-Versand, Drosselung, Ruhezeit, verschlüsselte Zugangsdaten
│   ├── ai/                      KI: Client, Einstellungen, Embeddings, Dubletten, Zusammenfassung, Digest,
│   │                            Ranking, Fragen, KI-Bedingung, Übersetzung
│   ├── video/                   YouTube: Feed-Adressen, Transkripte mit yt-dlp, Video-Zusammenfassungen
│   ├── perf/                    Seed-Skript (Profil perf)
│   └── web/                     REST-Controller, DTOs, Fehlerbehandlung, Sicherheits-Header
├── src/main/java/db/migration/        Flyway-Migrationen in Java (Lesezeit nachrechnen)
├── src/main/resources/db/migration/   Flyway-Skripte
├── src/main/resources/prompts/        Prompt-Vorlagen der KI-Funktionen
└── frontend/                    Quasar-Projekt (Vue 3, TypeScript)
    ├── src/api/                 Axios-Client und Typen
    ├── src/stores/              Pinia: subscriptions, articles, settings, ai
    ├── src/composables/         useMarkReadOnScroll, useKeyboardShortcuts
    ├── src/components/          ArticleList, ArticleRow, ArticleCard, ArticleContent, NavTree, Dialoge
    ├── src/pages/               Artikelliste, Einzelartikel, Regeln, Statistik, Seite speichern, Einstellungen
    ├── test/unit/               Vitest
    └── e2e/                     Playwright
```
