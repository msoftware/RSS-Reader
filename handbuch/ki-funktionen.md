# KI-Funktionen

[← Übersicht](index.md)

## Zweck

Optionale KI-Unterstützung: Zusammenfassungen, Digest, Übersetzung, semantische Suche, Dubletten-Bündelung, „Wichtig für dich" u. v. m. Die App nutzt dafür einen **OpenAI-kompatiblen Endpunkt** – z. B. [OpenRouter](https://openrouter.ai/) oder einen lokalen Server wie **Ollama** oder **LM Studio**.

> **Ohne Endpunkt arbeitet der Reader wie gewohnt** – alle KI-Funktionen sind dann einfach nicht verfügbar. Volltext nachladen gibt es ohne KI in den Einstellungen jedes Abos (siehe [Abos verwalten](abo-verwalten.md)).

![Karte „KI-Funktionen"](images/19-einstellungen-ki.jpeg)

## Einschalten

1. Öffne die **Einstellungen** → Karte **„KI-Funktionen"** (`/settings#ki`).
2. Schalter **„KI-Funktionen einschalten"** aktivieren.
3. Es erscheint eine **Rückfrage zum Datenschutz**: Die App weist darauf hin, dass für Zusammenfassungen, Digest, Übersetzungen, KI-Bedingungen und Embeddings Artikeltexte an den eingetragenen Endpunkt gesendet werden; für „Frage stellen" auch deine Fragen. Lesestatus und Lesesignale verlassen den Rechner nicht. Mit **„Einschalten"** bestätigen oder **„Abbrechen"**.

## Chat (für Textgenerierung)

- **Basis-URL:** z. B. `https://openrouter.ai/api/v1` (Hinweis: *„https, außer für localhost"*).
- **API-Schlüssel:** Stored werden mit *„gespeichert (…)"*; *„Leer lassen = unverändert"*; *„Leer für lokale Server"*. Häkchen **„Schlüssel entfernen"** löscht ihn.
- **Chat-Modell:** Auswahl oder freie Eingabe (z. B. `anbieter/modell`).
- **Günstiges Modell (optional):** *„Leer = wie Chat-Modell"*.
- **„Modelle vom Endpunkt laden":** füllt die Modellauswahl; daneben erscheint *„N Modelle"*.

## Embeddings (für Bedeutung/Dubletten)

- Häkchen **„Eigener Endpunkt für Embeddings"** → **Basis-URL Embeddings** + **API-Schlüssel Embeddings** (*„Leer = ohne Schlüssel"*).
- **Embedding-Modell:** *„Ohne Modell sind alle Embedding-Funktionen aus"*.
- **Dimensionen** (1–4096, Standard 1024): *„Änderung braucht einen Neustart"*.

## Funktionen (einzeln zuschaltbar)

Folgende Umschalter stehen bereit (Original-Beschriftungen):

- „Zusammenfassung auf Knopfdruck (Taste z)"
- „Digest der ungelesenen Artikel nach Themen"
- „Embeddings für neue Artikel berechnen (im Hintergrund)"
- „Dieselbe Meldung aus mehreren Abos bündeln"
- „Suche nach Bedeutung"
- „Ähnliche Artikel unter einem Artikel"
- „Vorschläge für Speicherordner"
- „Sortierung „Wichtig für dich" (lernt aus deinem Lesen)"
- „Fragen an Artikel mit Stern und gespeicherte Artikel"
- „KI-Bedingungen in Regeln"
- „Übersetzen fremdsprachiger Artikel"
- „Einschätzen, ob ein Artikel von einer KI stammt (auf Knopfdruck)"
- „Vorlesen (im Browser)"
- „Neue YouTube-Videos aus dem Transkript zusammenfassen"

> **Hinweise der App:** Dubletten, Suche nach Bedeutung, ähnliche Artikel, Ordnervorschläge und „Wichtig für dich“ brauchen **Embeddings**. Lesesignale für „Wichtig für dich“ bleiben auf diesem Rechner. **Vorlesen** nutzt die Stimmen des Browsers und funktioniert auch ohne Anbieter. **YouTube-Transkripte** holt das Programm **yt-dlp**, das separat installiert sein muss.
>
> **Sichtbarkeit der Knöpfe:** Die zugehörigen Knöpfe in der Oberfläche sind **ausgeblendet**, solange der Hauptschalter oder der jeweilige Umschalter aus ist (Ausnahme: Vorlesen braucht keinen Hauptschalter), und **ausgegraut** – mit Begründung als Tooltip – wenn die Funktion eingeschaltet, aber gerade nicht verfügbar ist (Quelle: `stores/ai.ts`).

## Weitere Einstellungen (aufklappbar)

- **Tageslimit Chat-Aufrufe** (Standard 200)
- **Ausgabesprache** (Standard „Deutsch")
- **Schwelle für Dubletten** (0.5–0.999; *„Kosinus-Ähnlichkeit, Standard 0,92"*)
- **Timeout Chat (s)** / **Timeout Embeddings (s)**
- **HTTP-Referer** (*„Optional, für OpenRouter"*) und **X-OpenRouter-Title** (*„Optional"*)

## Speichern und Verbindung testen

- **„Speichern"** → Bestätigung *„KI-Einstellungen gespeichert"*.
- **„Speichern und Verbindung testen"** prüft **Modellliste**, **Chat** und **Embeddings**; je Teil wird **„OK"** oder **„Fehler"** mit Meldung angezeigt.

## Nutzung und Training

- Verbrauchsanzeige: *„Heute: X von Y Chat-Aufrufen, Z Embedding-Anfragen, N Tokens"*; dazu *„Embeddings: X von Y Artikeln"* (ggf. „(läuft)").
- Für die Sortierung „Wichtig für dich": Anzeige der positiven/negativen Signale und Schaltfläche **„Jetzt trainieren"** (sonst trainiert das Modell nachts).

## Mögliche Fehlermeldungen

- **Authentifizierungsfehler:** Ein rotes Banner (*„… Die KI-Funktionen sind aus, bis du die Einstellungen speicherst."*) erscheint, wenn der Schlüssel abgelehnt wird.
- **Neustart erforderlich:** *„Die Embedding-Dimensionen wurden geändert. Bis zum Neustart sind Dubletten, Suche nach Bedeutung, ähnliche Artikel und Ordnervorschläge aus."*
- **Verbindungstest „Fehler":** Meldung des jeweiligen Teils (Modellliste/Chat/Embeddings).
- **YouTube-Zusammenfassung:** Ist yt-dlp nicht installiert, zeigt die App einen entsprechenden Hinweis.

## Siehe auch

- [Einstellungen](einstellungen.md)
- [Artikelliste](artikelliste.md) (Suche nach Bedeutung, Digest, „Wichtig für dich")
- [Regeln](regeln.md) (KI-Bedingungen)