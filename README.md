# RSS Reader

Selbst gehosteter Feed-Reader für einen Nutzer im Stil des Google Reader. Er abonniert RSS- und
Atom-Feeds, zeigt die Artikel in einer kompakten oder erweiterten Liste und markiert sie beim
Durchscrollen automatisch als gelesen. Mit Sternen, Speicherordnern, Volltextsuche, OPML-Import und
-Export sowie Tastaturkürzeln.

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

Abrufintervall, Aufbewahrungsdauer, Ansicht, Sortierung und dunkles Farbschema stellt man in der
Oberfläche unter „Einstellungen“ ein.

## Backup

Ein Backup ist eine Kopie des Datenordners **bei gestoppter Anwendung**:

```bash
# Anwendung beenden, dann:
cp -r data data-backup-$(date +%F)
```

Zum Wiederherstellen die Anwendung stoppen, `data` durch die Kopie ersetzen und neu starten. Fehlt
der Ordner `data/index` oder passt er nicht zur Datenbank, baut die Anwendung den Suchindex beim Start
im Hintergrund neu auf. Zusätzlich sichert der OPML-Export („Menü → OPML-Export“) die Abo-Liste.

## Nur lokal betreiben

Die Anwendung ist für einen Nutzer auf dem eigenen Rechner gedacht und hat keine Anmeldung. Sie lauscht
deshalb nur auf `127.0.0.1`. Wer `server.address` ändert, macht alle Abos, Artikel und Einstellungen
ohne Schutz im Netz zugänglich.

Schreibende API-Aufrufe mit fremdem `Origin`-Header lehnt die App ab. So kann eine fremde Website im
Browser keine Abos anlegen oder löschen (Schutz vor CSRF).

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

Die E2E-Tests starten selbst einen Fixture-Server für Test-Feeds (Port 18181) und das JAR mit leerem
Datenordner (Port 18080). Einmalig `npx playwright install chromium` ausführen, falls noch kein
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
`s` Stern, `b` Speichern in …, `m` gelesen/ungelesen, `v` Original öffnen, `Shift`+`A` alle als
gelesen, `1`/`2` erweiterte/kompakte Ansicht, `/` Suche.

## Projektstruktur

```
├── pom.xml, mvnw, mvnw.cmd
├── docs/DECISIONS.md            Entscheidungen, die das Anforderungsdokument offen lässt
├── src/main/java/de/example/reader/
│   ├── domain/                  JPA-Entitäten
│   ├── repository/              Spring Data und Listenabfragen mit Cursor
│   ├── service/                 Abos, Artikel, Abruf, Aufbewahrung, Einstellungen
│   ├── fetch/                   HTTP-Abruf, Parser (ROME), Feed-Erkennung, HTML-Bereinigung
│   ├── search/                  Hibernate Search: Analyzer, Suche, Indexpflege
│   ├── opml/                    Import und Export
│   ├── perf/                    Seed-Skript (Profil perf)
│   └── web/                     REST-Controller, DTOs, Fehlerbehandlung, Sicherheits-Header
├── src/main/resources/db/migration/   Flyway-Skripte
└── frontend/                    Quasar-Projekt (Vue 3, TypeScript)
    ├── src/api/                 Axios-Client und Typen
    ├── src/stores/              Pinia: subscriptions, articles, settings
    ├── src/composables/         useMarkReadOnScroll, useKeyboardShortcuts
    ├── src/components/          ArticleList, ArticleRow, ArticleCard, ArticleContent, NavTree, Dialoge
    ├── test/unit/               Vitest
    └── e2e/                     Playwright
```
