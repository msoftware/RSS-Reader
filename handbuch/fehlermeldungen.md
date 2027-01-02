# Fehlermeldungen

[← Übersicht](index.md)

> **Hinweis:** Die folgenden Meldungen sind teils aus dem **Quelltext** übernommen und ließen sich nicht alle live auslösen. Was im Test tatsächlich beobachtet wurde, ist als „beobachtet" gekennzeichnet; der Rest ist aus dem Code belegt.

## Einstellungen

| Meldung | Bedeutung / Abhilfe |
| --- | --- |
| „Bitte 5 bis 1440 Minuten angeben." | Abrufintervall außerhalb des gültigen Bereichs. Wert zwischen 5 und 1440 Minuten eingeben. |
| „Bitte 1 bis 3650 Tage angeben." | Aufbewahrungsdauer außerhalb des gültigen Bereichs. Wert zwischen 1 und 3650 Tagen eingeben. |

## Benachrichtigungen (ntfy)

| Meldung | Bedeutung / Abhilfe |
| --- | --- |
| „Gesendet." / „Fehlgeschlagen." (+ HTTP-Status, Antwort) | Ergebnis der Testnachricht. Bei „Fehlgeschlagen" Server-URL, Topic und Zugangsdaten prüfen. |
| „Benachrichtigungen gespeichert" | Erfolgsmeldung nach dem Speichern. |

## KI-Funktionen

| Meldung | Bedeutung / Abhilfe |
| --- | --- |
| „… Die KI-Funktionen sind aus, bis du die Einstellungen speicherst." | Authentifizierungsfehler (z. B. ungültiger API-Schlüssel). Schlüssel korrigieren und speichern. |
| „Neustart erforderlich: Die Embedding-Dimensionen wurden geändert. Bis zum Neustart sind Dubletten, Suche nach Bedeutung, ähnliche Artikel und Ordnervorschläge aus." | Dimension der Embeddings wurde geändert; App neu starten. |
| „OK" / „Fehler" (je Teil: Modellliste, Chat, Embeddings) | Ergebnis von „Speichern und Verbindung testen"; beim Fehler die angezeigte Meldung beachten. |
| „KI-Einstellungen gespeichert" | Erfolgsmeldung nach dem Speichern. |

## Regeln

| Meldung | Bedeutung / Abhilfe |
| --- | --- |
| Rotes Banner oben (Ladefehler) | Regeln konnten nicht geladen werden; Fehlermeldung des Banners abwarten/lesen. |
| Rote Meldung (Aktion) | Eine Regelaktion schlug fehl; die Fehlermeldung des Backends wird angezeigt. |

## Abos / Feeds

| Meldung | Bedeutung / Abhilfe |
| --- | --- |
| Warn-Symbol am Abo (Tooltip mit `lastError`) | Letzter Abruf des Feeds ist fehlgeschlagen; Tooltip zeigt die Ursache. |
| Status „Fehlerhaft" (Statistiken) | Abo zuletzt mit Fehler abgerufen. |
| Status „Inaktiv" (Statistiken) | Seit 90 Tagen kein neuer Artikel (Filter „Nur inaktive"; Quelle: `utils/stats.ts`). |

## Allgemein

| Meldung | Bedeutung / Abhilfe |
| --- | --- |
| Rote Quasar-Meldung (unten) | Backend-Fehlermeldung wird so angezeigt; Wortlaut je nach Operation. |
| „Seite nicht gefunden" (404) | Ungültige Adresse; zur Startseite zurück. |

![Fehlerseite „Seite nicht gefunden“ bei ungültiger Adresse](images/25-seite-nicht-gefunden.jpeg)

## Beim Hinzufügen eines Abos

Erscheinen **unter dem Adressfeld** im Dialog „Abo hinzufügen“ (Quelle: `UrlUtils`, `FeedParser`, `HttpFetcher`, `FeedService`):

| Meldung | Bedeutung |
| --- | --- |
| „Bitte eine Adresse angeben.“ | Leere Eingabe. |
| „Nur Adressen mit http oder https werden unterstützt.“ | Adresse ohne http/https. |
| „Ungültige Adresse: …“ | Adresse nicht parsebar. |
| „Kein gültiger RSS- oder Atom-Feed: …“ | Seite ist kein Feed. |
| „HTTP-Fehler …“ | Server meldet einen Fehler; dahinter Code und Zusatz (siehe unten). |
| „Zeitüberschreitung nach … s“ | Server antwortet nicht (zeitgerecht). |
| „Verbindung fehlgeschlagen: …“ | Keine/fehlerhafte Verbindung. |
| „Lesen der Antwort fehlgeschlagen: …“ | Antwort konnte nicht gelesen werden. |
| „Abruf abgebrochen“ | Abruf wurde abgebrochen. |
| „Antwort größer als … MB“ | Antwort zu groß. |
| „Dieser Feed ist bereits abonniert“ | Duplikat (HTTP 409). |

**Zusätze zu „HTTP-Fehler“** (`describeStatus`): „(Zugriff verweigert)“ (401, 403), „(nicht gefunden)“ (404), „(dauerhaft entfernt)“ (410), „(zu viele Anfragen)“ (429), „(Serverfehler)“ (ab 500). Beispiel: „HTTP-Fehler 404 (nicht gefunden)“.

**Mehrere Feeds:** Bei HTTP 409 mit Kandidaten erscheint darunter „Auf dieser Seite gibt es mehrere Feeds:“ zur Auswahl.

## OPML-Import

| Meldung | Bedeutung |
| --- | --- |
| „Die Datei ist größer als 5 MB oder hat den falschen Typ.“ | Frontend-Prüfung (falscher Typ oder zu groß). |
| „Die Datei ist größer als 5 MB.“ | Backend (HTTP 413). |
| „Bereits abonniert“ | Grund für einen übersprungenen Eintrag. |
| „Adresse ist zu lang.“ | Grund für einen fehlerhaften Eintrag. |

Der Abschlussbericht lautet: „X neue Abos importiert, Y übersprungen, Z fehlerhaft.“ plus neu angelegte Feed-Ordner.

## Volltext

| Meldung | Bedeutung |
| --- | --- |
| „Der Volltext konnte nicht geladen werden, es bleibt der Inhalt aus dem Feed.“ | Vorschau im Dialog „Feed-Einstellungen“, wenn der Volltext nicht laden war. |

## Siehe auch

- [Einstellungen](einstellungen.md)
- [Benachrichtigungen (ntfy)](benachrichtigungen.md)
- [KI-Funktionen](ki-funktionen.md)
- [Abos verwalten](abo-verwalten.md)