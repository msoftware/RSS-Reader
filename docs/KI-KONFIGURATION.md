# KI-Funktionen konfigurieren (OpenRouter)

Diese Anleitung beschreibt Schritt für Schritt, wie du die KI-Funktionen des RSS Readers mit
[OpenRouter](https://openrouter.ai/) einrichtest. Sie erklärt jedes Feld der KI-Einstellungen, empfiehlt
Modelle, schätzt die Kosten und hilft bei Fehlern. Was die einzelnen Funktionen im Alltag tun, steht
in der [Anleitung](ANLEITUNG.md#12-ki-funktionen).

Stand der Preise und Modelle: 21. Dezember 2026. Modelle und Preise ändern sich; die aktuelle Liste
steht auf [openrouter.ai/models](https://openrouter.ai/models).

## Inhalt

1. [Überblick](#1-überblick)
2. [Konto, Guthaben und API-Schlüssel bei OpenRouter](#2-konto-guthaben-und-api-schlüssel-bei-openrouter)
3. [Den Reader starten](#3-den-reader-starten)
4. [Die KI-Einstellungen Feld für Feld](#4-die-ki-einstellungen-feld-für-feld)
5. [Speichern und Verbindung testen](#5-speichern-und-verbindung-testen)
6. [Empfohlene Konfiguration und Alternativen](#6-empfohlene-konfiguration-und-alternativen)
7. [Funktionen und ihre Kosten](#7-funktionen-und-ihre-kosten)
8. [YouTube-Zusammenfassungen und yt-dlp](#8-youtube-zusammenfassungen-und-yt-dlp)
9. [Kosten im Blick behalten](#9-kosten-im-blick-behalten)
10. [Startoptionen für Fortgeschrittene](#10-startoptionen-für-fortgeschrittene)
11. [Sicherheit und Datenschutz](#11-sicherheit-und-datenschutz)
12. [Ohne Cloud: lokale Modelle](#12-ohne-cloud-lokale-modelle)
13. [Fehlerbehebung](#13-fehlerbehebung)

---

## 1. Überblick

Der Reader spricht mit jedem Dienst, der die **OpenAI-kompatible Schnittstelle** anbietet. OpenRouter
ist ein solcher Dienst: Über einen Schlüssel erreichst du Hunderte Modelle verschiedener Hersteller und
zahlst nur, was du verbrauchst.

Der Reader braucht zwei Arten von Modellen:

| Art | Wofür | Beispiel |
| --- | --- | --- |
| **Chat-Modell** | Texte schreiben: Zusammenfassungen, Digest, Übersetzung, Antworten, KI-Bedingungen in Regeln | `anthropic/claude-haiku-5.5` |
| **Embedding-Modell** | Texte in Zahlenvektoren umrechnen: Dubletten, Suche nach Bedeutung, ähnliche Artikel, Ordnervorschläge, „Wichtig für dich“, Quellen für „Frage stellen“ | `openai/text-embedding-3-small` |

Ohne Einrichtung bleibt alles aus, und der Reader nimmt keinen Kontakt zu einem KI-Dienst auf. Jede
Funktion hat einen eigenen Schalter.

## 2. Konto, Guthaben und API-Schlüssel bei OpenRouter

1. **Konto anlegen** auf [openrouter.ai](https://openrouter.ai/), etwa mit einem Google- oder
   GitHub-Konto oder einer E-Mail-Adresse.
2. **Guthaben aufladen** unter *Credits*. Für den Reader reichen wenige Euro für Monate (siehe
   [Abschnitt 9](#9-kosten-im-blick-behalten)). OpenRouter arbeitet mit Vorkasse: Ist das Guthaben
   aufgebraucht, werden Anfragen abgelehnt, es entstehen aber keine weiteren Kosten.
3. **API-Schlüssel anlegen** unter *Keys* → *Create Key*:
   - Gib ihm einen Namen, an dem du ihn wiedererkennst, z. B. „RSS Reader“.
   - Setze ein **Ausgabenlimit** (*Credit limit*) für den Schlüssel, z. B. 5 US-Dollar. Selbst wenn
     etwas schiefgeht, kann der Reader dann nicht mehr ausgeben.
   - Kopiere den Schlüssel (er beginnt mit `sk-or-`). OpenRouter zeigt ihn nur dieses eine Mal.
4. Optional unter *Settings*: Lege fest, ob Anbieter deine Anfragen speichern oder zum Training nutzen
   dürfen. OpenRouter leitet dann nur an Anbieter weiter, die deine Vorgaben erfüllen.

Bewahre den Schlüssel wie ein Passwort auf. Brauchst du ihn nicht mehr oder ist er in falsche Hände
geraten, lösche ihn bei OpenRouter unter *Keys*.

## 3. Den Reader starten

Starte den Reader im Projektordner, am besten aus einem **neuen Terminal** (so findet er auch yt-dlp,
falls du es gerade installiert hast):

```powershell
powershell -File scripts\start.ps1
```

Unter Linux, macOS oder in Git Bash: `scripts/start.sh`. Öffne dann http://127.0.0.1:8080 und gehe zu
**⋮ → Einstellungen**. Der Bereich **„KI-Funktionen“** enthält alle Felder dieser Anleitung.

## 4. Die KI-Einstellungen Feld für Feld

### Hauptschalter

**„KI-Funktionen einschalten“** schaltet alles ein oder aus, was mit dem Anbieter spricht. Ist er aus,
bleiben deine Einstellungen erhalten, aber kein Knopf ruft den Anbieter, und die Hintergrundjobs
(Embeddings, Video-Zusammenfassungen) ruhen. Beim Einschalten fragt der Reader einmal nach, ob Artikeltexte
an den eingetragenen Server gehen dürfen.

Nur **Vorlesen** funktioniert auch bei ausgeschaltetem Hauptschalter, weil es ganz im Browser läuft.

### Anbieter

| Feld | Bedeutung | Für OpenRouter |
| --- | --- | --- |
| **Basis-URL** | Adresse der Schnittstelle, ohne `/chat/completions`. Muss `https` verwenden; `http` ist nur für Server auf diesem Rechner (`localhost`, `127.0.0.1`) erlaubt. | `https://openrouter.ai/api/v1` (voreingestellt) |
| **API-Schlüssel** | Wird verschlüsselt gespeichert und danach nie wieder angezeigt, nur seine letzten vier Zeichen. Leer lassen = unverändert. | dein Schlüssel `sk-or-…` |
| **Schlüssel entfernen** | Löscht den gespeicherten Schlüssel beim nächsten Speichern. | – |

### Modelle

| Feld | Bedeutung |
| --- | --- |
| **Chat-Modell** | Das Modell für alle Textfunktionen, geschrieben als `hersteller/modell`. Du kannst es frei eintippen oder aus der Liste wählen. |
| **Modelle vom Endpunkt laden** | Holt die Modellliste vom Anbieter (bei OpenRouter mehrere Hundert Einträge) und füllt damit die Auswahl. Tippe zum Filtern einen Teil des Namens, z. B. `haiku`. |
| **Günstiges Modell (optional)** | Wird nur für **KI-Bedingungen in Regeln** genutzt: Dort prüft der Reader jeden neuen Artikel, und es kommen viele kleine Anfragen zusammen. Leer = das Chat-Modell. |

### Embeddings

| Feld | Bedeutung |
| --- | --- |
| **Eigener Endpunkt für Embeddings** | Nur nötig, wenn die Embeddings von einem anderen Anbieter kommen sollen, etwa von einem lokalen Server. Dann erscheinen **„Basis-URL Embeddings“** und **„API-Schlüssel Embeddings“** (leer = ohne Schlüssel; der Chat-Schlüssel geht nie an eine andere Adresse). Für OpenRouter ausgeschaltet lassen. |
| **Embedding-Modell** | Ohne Modell sind alle Funktionen aus, die Embeddings brauchen. |
| **Dimensionen** | Länge der Vektoren. Der Reader schickt sie als Parameter `dimensions` mit; Modelle, die das unterstützen, liefern dann genau diese Länge. Standard **1024**, erlaubt 1 bis 4096. Eine Änderung braucht einen **Neustart**, weil der Suchindex auf eine feste Länge eingerichtet ist. |

Wechselst du das Embedding-Modell oder die Dimension, berechnet der Reader die Vektoren aller Artikel
im Hintergrund neu. Das kostet einmal wieder die Embedding-Gebühren (siehe [Abschnitt 7](#7-funktionen-und-ihre-kosten)).

### Funktionen

Jede Funktion hat einen eigenen Schalter. Ausgegraute Schalter brauchen erst **„Embeddings für neue
Artikel berechnen“**.

| Schalter | Braucht | Ruft den Anbieter |
| --- | --- | --- |
| Zusammenfassung auf Knopfdruck (Taste z) | Chat | nur auf Knopfdruck |
| Digest der ungelesenen Artikel nach Themen | Chat | nur auf Knopfdruck |
| Embeddings für neue Artikel berechnen (im Hintergrund) | Embeddings | im Hintergrund, für alle Artikel |
| Dieselbe Meldung aus mehreren Abos bündeln | Embeddings | nein, rechnet lokal mit den Vektoren |
| Suche nach Bedeutung | Embeddings | ein kleiner Aufruf je Suche |
| Ähnliche Artikel unter einem Artikel | Embeddings | nein |
| Vorschläge für Speicherordner | Embeddings | nein |
| Sortierung „Wichtig für dich“ | Embeddings | nein; das Modell lernt lokal aus deinem Lesen |
| Fragen an Artikel mit Stern und gespeicherte Artikel | Chat, Embeddings | je Frage |
| KI-Bedingungen in Regeln | Chat (günstiges Modell) | beim Abruf neuer Artikel, wenn eine Regel eine KI-Bedingung hat |
| Übersetzen fremdsprachiger Artikel | Chat | nur auf Knopfdruck |
| Einschätzen, ob ein Artikel von einer KI stammt (auf Knopfdruck) | Chat | nur auf Knopfdruck |
| Vorlesen (im Browser) | – | nie |
| Neue YouTube-Videos aus dem Transkript zusammenfassen | Chat, yt-dlp | im Hintergrund, für neue Videos |

### Weitere Einstellungen

Aufklappen über **„Weitere Einstellungen“**:

| Feld | Standard | Bedeutung |
| --- | --- | --- |
| **Tageslimit Chat-Aufrufe** | 200 | Höchstens so viele Chat-Aufrufe pro Tag (1 bis 100.000). Danach sind die Knöpfe bis Mitternacht ausgegraut, und die Hintergrundjobs pausieren. Embeddings zählen nicht mit. |
| **Ausgabesprache** | Deutsch | In dieser Sprache schreibt das Modell Zusammenfassungen, Digest, Antworten und Übersetzungen. „Übersetzen“ erscheint an Artikeln in anderen Sprachen. |
| **Schwelle für Dubletten** | 0,92 | Wie ähnlich sich zwei Artikel sein müssen, damit sie als dieselbe Meldung gebündelt werden (Kosinus-Ähnlichkeit, 0,5 bis 0,999). Höher = strenger. Bündelt der Reader zu viel, erhöhe auf 0,94; bündelt er zu wenig, senke auf 0,90. |
| **Timeout Chat (s)** | 60 | So lange wartet der Reader auf eine Antwort (5 bis 600 Sekunden). Bei gestreamten Antworten (Zusammenfassung, Übersetzung, Frage stellen) gilt der Wert nur bis zum Beginn der Antwort und zwischen zwei Teilen; eine lange Übersetzung darf also länger dauern, solange Text kommt. Bei langsamen Modellen erhöhen. |
| **Timeout Embeddings (s)** | 30 | Dasselbe für Embeddings (5 bis 600 Sekunden). |
| **HTTP-Referer** | leer | Optional, nur für OpenRouter: Eine Adresse, unter der OpenRouter deine Anfragen in seinen Statistiken einer App zuordnet. Für den privaten Gebrauch leer lassen. |
| **X-OpenRouter-Title** | leer | Optional: der App-Name dazu, z. B. „RSS Reader“. Leer lassen, wenn du nichts übermitteln willst. |

## 5. Speichern und Verbindung testen

- **„Speichern“** speichert die Einstellungen ohne Test.
- **„Speichern und Verbindung testen“** speichert und prüft dann drei Dinge:
  1. **Modelle:** Lässt sich die Modellliste abrufen? Das zeigt, ob Basis-URL und Netzwerk stimmen.
  2. **Chat:** Eine kurze Testfrage an das Chat-Modell. Das zeigt, ob Schlüssel, Guthaben und
     Modellname stimmen. Die Antwort wird angezeigt.
  3. **Embeddings:** Ein Testtext an das Embedding-Modell. Angezeigt wird die **gelieferte
     Vektorlänge**.

Passt die Vektorlänge nicht zu „Dimensionen“, trage den angezeigten Wert ein, speichere und **starte
den Reader neu**. Oben im Bereich steht dann „Neustart erforderlich“, bis du das getan hast.

Unter den Schaltern zeigt der Bereich den **Fortschritt der Embeddings** (berechnet / alle Artikel)
und den **Verbrauch heute** („Heute: 12 von 200 Chat-Aufrufen, 40 Embedding-Anfragen, 35.000
Tokens“).

## 6. Empfohlene Konfiguration und Alternativen

### Empfehlung

| Feld | Wert |
| --- | --- |
| KI-Funktionen einschalten | an |
| Basis-URL | `https://openrouter.ai/api/v1` |
| API-Schlüssel | dein Schlüssel `sk-or-…` |
| Chat-Modell | `anthropic/claude-haiku-5.5` |
| Günstiges Modell | leer |
| Eigener Endpunkt für Embeddings | aus |
| Embedding-Modell | `openai/text-embedding-3-small` |
| Dimensionen | 1024 |
| Funktionen | alle an |
| Tageslimit | 200 |
| Ausgabesprache | Deutsch |

Warum diese Modelle:

- **Claude Haiku 5.5** ($0,10 je Million Eingabe-Tokens, $0,50 je Million Ausgabe-Tokens) ist schnell,
  günstig und vom Hersteller für Aufgaben wie Zusammenfassungen gedacht. Es schreibt gutes Deutsch und
  hält sich an Formatvorgaben wie „drei bis fünf Kernpunkte“.
- **text-embedding-3-small** ($0,02 je Million Tokens) versteht viele Sprachen und unterstützt den
  Parameter `dimensions`. Mit 1024 passt es zur Voreinstellung, ein Neustart ist nicht nötig.

### Alternativen für das Chat-Modell

| Modell | Eingabe / Ausgabe je Million Tokens | Wann sinnvoll |
| --- | --- | --- |
| `deepseek/deepseek-v4.1-flash-1214` | $0,034 / $0,60 | noch günstiger bei viel Eingabe, z. B. vielen langen Videos |
| `openai/gpt-6.1-terra` | $1,00 / $5,00 | wenn dir die Zusammenfassungen zu knapp oder ungenau sind |
| `google/gemini-4-hydrogen` | $1,50 / $7,50 | sehr großer Kontext, schnell |

Als **günstiges Modell** für KI-Bedingungen eignet sich `deepseek/deepseek-v4.1-flash-1214`, wenn du
viele Regeln mit KI-Bedingung nutzt. Sonst bleibt das Feld leer.

### Alternativen für Embeddings

| Modell | Preis je Million Tokens | Hinweis |
| --- | --- | --- |
| `baai/bge-m3` | $0,01 | mehrsprachig, liefert von sich aus 1024 Dimensionen |
| `intfloat/multilingual-e5-large` | $0,01 | mehrsprachig, 1024 Dimensionen |
| `openai/text-embedding-3-large` | $0,13 | genauer, unterstützt `dimensions` |

Prüfe nach einem Wechsel mit „Speichern und Verbindung testen“, ob die gelieferte Vektorlänge zu
„Dimensionen“ passt. Ein Wechsel berechnet alle Vektoren neu.

**Reasoning-Modelle** denken vor der Antwort nach, zum Beispiel `nvidia/nemotron-3.5-lightning` oder
DeepSeek mit Standardeinstellung. Das Nachdenken kostet Tokens und Zeit, bringt beim Zusammenfassen aber
wenig. Bei OpenRouter schaltet der Reader das Nachdenken deshalb ab oder stellt es auf die kleinste
Stufe, die das Modell erlaubt; die Angaben dazu holt er einmal am Tag aus der Modellliste. Denkt ein
Modell trotzdem nach (oder bei anderen Anbietern), erkennt der Reader das bei der ersten Antwort und gibt
ihm 8.000 Tokens Reserve. Am schnellsten und günstigsten sind trotzdem Modelle ohne Reasoning.

Kostenlose Modelle (Name endet auf `:free`) sind stark begrenzt und für Hintergrundjobs ungeeignet:
Schon bei wenigen Anfragen pro Minute antworten sie mit „Zu viele Anfragen“.

## 7. Funktionen und ihre Kosten

Grobe Werte mit der Empfehlung aus Abschnitt 6. Ein Token entspricht im Deutschen etwa drei bis vier
Zeichen. 1 Cent = 0,01 US-Dollar.

| Funktion | Was an das Modell geht | Kosten je Aufruf |
| --- | --- | --- |
| Zusammenfassung | Titel und bis zu 12.000 Zeichen Text | unter 0,05 Cent |
| Video-Zusammenfassung | bis zu 30.000 Zeichen Transkript; ein Video von zehn Minuten hat etwa 2.000 bis 3.000 Tokens | etwa 0,05 Cent |
| KI-Einschätzung | Titel, Quelle und bis zu 12.000 Zeichen Text, Antwort bis zu 600 Tokens | unter 0,05 Cent |
| Übersetzung | Artikel als schlankes HTML (Tabellen, Listen, Links bleiben), bis zu 16.000 Zeichen, Antwort bis zu 8.000 Tokens | höchstens 0,5 Cent |
| Digest | bis zu 100 Artikel mit je 300 Zeichen, Antwort bis zu 2.500 Tokens | etwa 0,2 Cent |
| Frage stellen | Frage und bis zu 8 Artikel mit je 2.500 Zeichen | etwa 0,1 Cent |
| KI-Bedingung | bis zu 20 Artikel je Anfrage, je Titel und 500 Zeichen | unter 0,05 Cent je Anfrage |
| Embedding | Titel und bis zu 2.000 Zeichen je Artikel, etwa 600 Tokens | 10.000 Artikel zusammen etwa 12 Cent |

Ergebnisse speichert der Reader: Eine Zusammenfassung, Übersetzung oder Antwort für denselben Text mit
demselben Modell kostet nur beim ersten Mal. Video-Zusammenfassungen bleiben sogar beim Modellwechsel
erhalten.

**Beim ersten Einschalten** berechnet der Reader Embeddings für **alle vorhandenen Artikel**: bis zu
1.600 Artikel alle 30 Sekunden, in Paketen zu 32. Bei 10.000 Artikeln dauert das einige Minuten und
kostet einmalig etwa 12 Cent. Den Fortschritt zeigen die KI-Einstellungen.

**Beispielrechnung für einen Monat:** 20 Video-Zusammenfassungen und 10 Artikel-Zusammenfassungen am
Tag, zwei Digests in der Woche, Embeddings für 3.000 neue Artikel: rund 40 bis 50 Cent im Monat.

## 8. YouTube-Zusammenfassungen und yt-dlp

Für **„Neue YouTube-Videos aus dem Transkript zusammenfassen“** braucht der Reader zusätzlich das
Programm [yt-dlp](https://github.com/yt-dlp/yt-dlp), das die Untertitel holt:

```powershell
winget install yt-dlp.yt-dlp
```

(macOS: `brew install yt-dlp`, sonst `pip install yt-dlp`.) Danach ein neues Terminal öffnen, mit
`yt-dlp --version` prüfen und den Reader darin neu starten. Findet der Reader yt-dlp nicht, steht unter
dem Schalter „yt-dlp wurde nicht gefunden“. Dann gibst du den Pfad beim Start an:

```powershell
powershell -File scripts\start.ps1 --reader.video.yt-dlp-command=C:/Pfad/zu/yt-dlp.exe
```

Die YouTube-Zusammenfassungen nutzen das **Chat-Modell** und zählen zum **Tageslimit**. Bei Kanälen
mit vielen Uploads kommt einiges zusammen: Ein Nachrichtenkanal lädt 5 bis 10 Videos am Tag hoch. Plane
das beim Tageslimit ein. Alles Weitere, auch zu Fehlern wie „Too Many Requests“, steht in der
[Anleitung](ANLEITUNG.md#youtube-videos-zusammenfassen).

## 9. Kosten im Blick behalten

- **Im Reader:** Die KI-Einstellungen zeigen den Verbrauch des heutigen Tages (Chat-Aufrufe,
  Embedding-Anfragen, Tokens).
- **Tageslimit:** Begrenzt die Chat-Aufrufe pro Tag. 200 reichen für normale Nutzung mit
  YouTube-Zusammenfassungen. Wird es regelmäßig erreicht, erhöhe es oder schalte Funktionen ab.
- **Bei OpenRouter:** Unter *Activity* siehst du jede Anfrage mit Modell, Tokens und Kosten, unter
  *Credits* das restliche Guthaben.
- **Ausgabenlimit am Schlüssel:** Die sicherste Grenze. Ist es erreicht, lehnt OpenRouter Anfragen ab,
  und der Reader zeigt die Meldung im Tooltip der Knöpfe.

## 10. Startoptionen für Fortgeschrittene

Diese Werte setzt du beim Start, z. B. `scripts\start.ps1 --reader.ai.embedding-interval=60s`. In der
Oberfläche gibt es sie nicht, weil man sie selten braucht.

| Eigenschaft | Standard | Bedeutung |
| --- | --- | --- |
| `reader.ai.scheduler-enabled` | `true` | Hintergrundjobs für Embeddings, „Wichtig für dich“ und Video-Zusammenfassungen |
| `reader.ai.initial-delay` | `20s` | Wartezeit nach dem Start bis zur ersten Embedding-Runde |
| `reader.ai.embedding-interval` | `30s` | Pause zwischen zwei Embedding-Runden |
| `reader.ai.ranking-cron` | `0 30 3 * * *` | Wann „Wichtig für dich“ nachts neu trainiert wird |
| `reader.ai.retry-base` | `1s` | Erste Wartezeit vor einem neuen Versuch nach 429 oder Serverfehler (zwei Wiederholungen, wachsender Abstand) |
| `reader.ai.max-retry-wait` | `30s` | Längste Wartezeit, auch wenn der Anbieter mit `Retry-After` mehr verlangt |
| `reader.video.yt-dlp-command` | `yt-dlp` | Aufruf von yt-dlp |
| `reader.video.sub-langs` | `de,en` | Untertitel-Sprachen, falls ein Video keine automatische Spur in der gesprochenen Sprache hat |
| `reader.video.timeout` | `2m` | Höchstdauer eines yt-dlp-Aufrufs |
| `reader.video.max-age` | `3d` | Nur so junge Videos fasst der Hintergrundjob zusammen |
| `reader.video.batch-size` | `3` | So viele Videos je Durchlauf |
| `reader.video.interval` | `2m` | Pause zwischen zwei Durchläufen |
| `READER_SECRET` (Umgebungsvariable) | leer | Schlüssel zum Verschlüsseln gespeicherter Zugangsdaten, statt `data/secret.key` |

## 11. Sicherheit und Datenschutz

- **Der API-Schlüssel** wird mit AES-GCM verschlüsselt in der Datenbank gespeichert. Den Schlüssel
  dafür legt der Reader beim ersten Start in `data/secret.key` ab, oder er kommt aus der
  Umgebungsvariable `READER_SECRET`. Der API-Schlüssel erscheint nie in Logs, Fehlermeldungen oder
  Antworten der Oberfläche; angezeigt werden nur die letzten vier Zeichen.
- **Sichere `data/secret.key` zusammen mit der Datenbank.** Ohne sie lässt sich der gespeicherte
  Schlüssel nicht mehr entschlüsseln, und du musst ihn neu eingeben.
- **An OpenRouter gehen:** Artikeltexte (für Zusammenfassung, Digest, Übersetzung, KI-Bedingungen und
  Embeddings), Video-Transkripte und deine Fragen. OpenRouter leitet sie an den Hersteller des Modells
  weiter.
- **Nicht dorthin gehen:** Lesestatus, Sterne, Lesesignale für „Wichtig für dich“, deine Abo-Liste und
  deine Einstellungen.
- **Die Untertitel** holt yt-dlp direkt bei YouTube, ohne Anmeldung.
- Lehnt OpenRouter den Schlüssel ab (HTTP 401 oder 403), sperrt der Reader **alle** KI-Funktionen, bis
  du die Einstellungen neu speicherst. So läuft ein falscher oder gelöschter Schlüssel nicht immer
  wieder gegen den Anbieter.

## 12. Ohne Cloud: lokale Modelle

Statt OpenRouter kannst du ein Modell auf deinem eigenen Rechner nutzen, etwa mit
[Ollama](https://ollama.com/) oder [LM Studio](https://lmstudio.ai/). Dann verlassen keine Texte den
Rechner, und es kostet nichts, braucht aber einen leistungsfähigen Rechner, am besten mit Grafikkarte.

| Feld | Ollama | LM Studio |
| --- | --- | --- |
| Basis-URL | `http://localhost:11434/v1` | `http://localhost:1234/v1` |
| API-Schlüssel | leer | leer |
| Chat-Modell | z. B. ein Modell, das du mit `ollama pull` geladen hast | das in LM Studio geladene Modell |
| Embedding-Modell | ein Embedding-Modell, z. B. `bge-m3` | ein geladenes Embedding-Modell |

Auch gemischt geht es: Chat über OpenRouter, Embeddings lokal. Schalte dazu **„Eigener Endpunkt für
Embeddings“** ein und trage dort die lokale Adresse ein. Lokale Modelle antworten oft langsamer;
erhöhe dann **„Timeout Chat“** auf 120 bis 300 Sekunden.

## 13. Fehlerbehebung

Die meisten Probleme zeigt der Reader selbst an: im Ergebnis von „Speichern und Verbindung testen“ und
im Tooltip ausgegrauter Knöpfe.

| Meldung | Ursache und Lösung |
| --- | --- |
| „Der Anbieter lehnt den API-Schlüssel ab (HTTP 401)“ | Schlüssel falsch kopiert, gelöscht oder deaktiviert. Neuen Schlüssel bei OpenRouter anlegen, eintragen, speichern. Bis dahin sind alle KI-Funktionen gesperrt. |
| „Anfrage abgelehnt (HTTP 402)“ | Guthaben aufgebraucht oder Ausgabenlimit des Schlüssels erreicht. Bei OpenRouter aufladen oder das Limit erhöhen. |
| „Anfrage abgelehnt (HTTP 404)“ beim Chat-Test | Das Modell gibt es unter diesem Namen nicht (mehr). Mit „Modelle vom Endpunkt laden“ den richtigen Namen wählen. |
| „Zu viele Anfragen beim Anbieter (HTTP 429)“ | Das Modell ist gerade überlastet oder ein kostenloses Modell ist ausgeschöpft. Der Reader wartet und versucht es zweimal erneut. Bleibt es dabei, ein anderes Modell wählen. |
| „Das Chat-Modell hat sein Limit von … Tokens aufgebraucht, ohne Text zu liefern“ | Ein Reasoning-Modell hat auch mit der Reserve nur nachgedacht. Ein Modell ohne Reasoning wählen, z. B. `anthropic/claude-haiku-5.5`. |
| „Die Antwort des Chat-Modells enthält keinen Text (finish_reason: …)“ | Das Modell hat leer geantwortet. Erneut versuchen; tritt es häufig auf, ein anderes Modell wählen. |
| „Das Modell liefert Vektoren der Länge … statt …“ | Das Embedding-Modell ignoriert `dimensions`. Den angezeigten Wert unter „Dimensionen“ eintragen und den Reader neu starten. |
| „Neustart erforderlich“ | Die Dimension wurde geändert. Reader beenden und neu starten. |
| Knöpfe zwei Minuten lang ausgegraut nach einem Netzwerkfehler | Der Reader pausiert nach Verbindungsfehlern kurz. Speichern der KI-Einstellungen hebt die Pause sofort auf. |
| „Tageslimit von 200 Chat-Aufrufen erreicht“ | Ab Mitternacht geht es weiter. Sonst unter „Weitere Einstellungen“ erhöhen. |
| Zeitüberschreitung bei langen Artikeln | „Timeout Chat“ erhöhen, z. B. auf 120 Sekunden. |
| „yt-dlp wurde nicht gefunden“ | Siehe [Abschnitt 8](#8-youtube-zusammenfassungen-und-yt-dlp). |
| Embeddings kommen nicht voran | Ist „Embeddings für neue Artikel berechnen“ an und ein Embedding-Modell eingetragen? Die Fehlermeldung des letzten Versuchs steht rot unter dem Fortschritt. |
