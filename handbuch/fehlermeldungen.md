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
| Status „fehlerhaft" (Statistiken) | Abo zuletzt mit Fehler abgerufen. |
| Status „inaktiv seit 90 Tagen" (Statistiken) | Abo wurde länger nicht abgerufen. |

## Allgemein

| Meldung | Bedeutung / Abhilfe |
| --- | --- |
| Rote Quasar-Meldung (unten) | Backend-Fehlermeldung wird so angezeigt; Wortlaut je nach Operation. |
| „Seite nicht gefunden" (404) | Ungültige Adresse; zur Startseite zurück. |

## Offene Punkte (TODO)

- *TODO: Exakte Meldung bei ungültiger Feed-URL beim Hinzufügen live erfassen.*
- *TODO: OPML-Import – Meldung bei fehlerhafter Datei erfassen.*
- *TODO: Meldung bei fehlgeschlagenem Volltext-Abruf prüfen.*

## Siehe auch

- [Einstellungen](einstellungen.md)
- [Benachrichtigungen (ntfy)](benachrichtigungen.md)
- [KI-Funktionen](ki-funktionen.md)
- [Abos verwalten](abo-verwalten.md)