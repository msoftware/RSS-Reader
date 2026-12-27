# Anleitung RSS Reader

Diese Anleitung erklärt Schritt für Schritt, wie du den RSS Reader installierst, einrichtest und im
Alltag nutzt. Sie richtet sich an dich als Nutzer. Technische Hintergründe stehen im
[README](../README.md), Begründungen für Entwurfsentscheidungen in [DECISIONS.md](DECISIONS.md).

## Inhalt

1. [Was der RSS Reader kann](#1-was-der-rss-reader-kann)
2. [Installieren und starten](#2-installieren-und-starten)
3. [Erste Schritte](#3-erste-schritte)
4. [Die Oberfläche im Überblick](#4-die-oberfläche-im-überblick)
5. [Artikel lesen](#5-artikel-lesen)
6. [Abos und Ordner verwalten](#6-abos-und-ordner-verwalten)
7. [Artikel merken: Stern, Speicherordner, Seiten speichern](#7-artikel-merken-stern-speicherordner-seiten-speichern)
8. [Suchen](#8-suchen)
9. [Regeln](#9-regeln)
10. [Benachrichtigungen aufs Handy (ntfy)](#10-benachrichtigungen-aufs-handy-ntfy)
11. [Statistiken und Aufräumen](#11-statistiken-und-aufräumen)
12. [KI-Funktionen](#12-ki-funktionen)
13. [Einstellungen im Überblick](#13-einstellungen-im-überblick)
14. [Tastaturkürzel](#14-tastaturkürzel)
15. [Datensicherung und Aktualisierung](#15-datensicherung-und-aktualisierung)
16. [Häufige Fragen und Probleme](#16-häufige-fragen-und-probleme)

---

## 1. Was der RSS Reader kann

Der RSS Reader sammelt neue Beiträge von Websites, Blogs, Nachrichtenseiten und Podcasts an einem
Ort. Statt viele Seiten einzeln zu besuchen, abonnierst du deren Feeds und liest alles in einer
gemeinsamen Liste. Gelesenes verschwindet, Wichtiges merkst du dir mit einem Stern oder in einem
Speicherordner.

Das Wichtigste in Kürze:

- **Abonnieren** von RSS- und Atom-Feeds. Die Adresse einer Website genügt meist; der Reader findet
  den Feed selbst. YouTube-Kanäle abonnierst du mit ihrer normalen Adresse. Seiten ganz ohne Feed
  lassen sich über CSS-Selektoren abonnieren.
- **Lesen** in einer ausführlichen oder kompakten Liste. Artikel, an denen du vorbeiscrollst, werden
  automatisch als gelesen markiert.
- **Merken** mit Sternen, Speicherordnern und dem Speichern beliebiger Webseiten per Bookmarklet.
- **Suchen** im Volltext aller Artikel.
- **Regeln**, die neue Artikel automatisch markieren, speichern, ausblenden oder dir als
  Push-Nachricht aufs Handy schicken.
- **Optionale KI-Funktionen**: Zusammenfassungen, Bündeln derselben Meldung aus mehreren Quellen,
  Suche nach Bedeutung, Digest, Sortierung „Wichtig für dich“, Fragen an die eigenen Artikel,
  Regeln in normaler Sprache, Übersetzen, Vorlesen, eine Einschätzung, ob ein Artikel von einer KI
  stammt, und Zusammenfassungen neuer YouTube-Videos aus ihrem Transkript.

Der Reader ist für **eine Person auf dem eigenen Rechner** gedacht. Es gibt keine Anmeldung. Deshalb
ist er standardmäßig nur auf diesem Rechner erreichbar (siehe [Abschnitt 16](#16-häufige-fragen-und-probleme)).

---

## 2. Installieren und starten

### Voraussetzungen

- **Java 21 oder neuer.** Prüfen mit `java -version` in einem Terminal. Fehlt Java, installiere zum
  Beispiel [Eclipse Temurin](https://adoptium.net/).
- Sonst nichts: Maven, Node.js und alle Bibliotheken lädt der Build selbst herunter.

### Bauen

Öffne ein Terminal im Projektordner und führe aus:

```bash
./mvnw verify          # Linux, macOS, Git Bash
mvnw.cmd verify        # Windows (Eingabeaufforderung oder PowerShell)
```

Der erste Build dauert einige Minuten, weil er Werkzeuge herunterlädt und alle Tests ausführt. Am Ende
liegt die fertige Anwendung als eine Datei unter `target/rss-reader.jar`.

Wer die Tests überspringen will, nimmt `./mvnw package -DskipTests`.

### Starten

Die einfachste Variante:

```bash
java -jar target/rss-reader.jar
```

Schneller startet die Anwendung über die Startskripte, die beim ersten Start einmalig etwa eine Minute
lang ein Startabbild anlegen. Danach ist sie in drei bis vier Sekunden bereit statt in zehn bis
siebzehn:

```bash
scripts/start.sh                    # Linux, macOS, Git Bash
powershell -File scripts\start.ps1  # Windows
```

Sobald im Terminal `Started ReaderApplication` erscheint, öffne im Browser
**http://127.0.0.1:8080**.

Zum Beenden drückst du im Terminal `Strg`+`C`.

### Wo die Daten liegen

Alle Daten liegen im Ordner `data` **im Verzeichnis, aus dem du die Anwendung startest**:

| Datei oder Ordner | Inhalt |
| --- | --- |
| `data/reader.mv.db` | Die Datenbank mit Abos, Artikeln und Einstellungen |
| `data/index/` | Der Suchindex; er wird bei Bedarf neu aufgebaut |
| `data/secret.key` | Schlüssel für gespeicherte Zugangsdaten (ntfy, KI-Anbieter) |

Starte die Anwendung deshalb immer aus demselben Ordner, sonst beginnt sie mit einem leeren
Datenordner. Alternativ legst du den Ordner fest:

```bash
java -jar target/rss-reader.jar --reader.data-dir=/pfad/zu/meinen/daten
```

### Anderer Port

Ist Port 8080 belegt, wähle einen anderen:

```bash
java -jar target/rss-reader.jar --server.port=9090
```

Die Startskripte reichen solche Angaben durch, zum Beispiel `scripts/start.sh --server.port=9090`.

### Auf einem eigenen Server betreiben

Der Reader ist für einen Nutzer gebaut und hat **keine Anmeldung**. Auf dem eigenen Rechner ist das kein
Problem, weil er nur auf `127.0.0.1` lauscht. Auf einem Server dagegen kann jeder, der die Adresse
erreicht, deine Abos, Artikel und Einstellungen sehen und ändern und die KI-Funktionen auf deine Kosten
nutzen. Den API-Schlüssel selbst zeigt der Reader nie an, benutzen lässt er sich trotzdem.

Bewährt hat sich deshalb dieser Aufbau:

1. Der Reader läuft auf dem Server weiter nur auf `127.0.0.1` und ist von außen nicht direkt erreichbar.
2. Davor steht ein Webserver als **Reverse Proxy** (nginx, Caddy oder Apache). Er sorgt für **HTTPS** und
   fragt ein **Passwort** ab, bevor er etwas an den Reader weiterreicht.
3. Der Reader erfährt mit `--reader.allowed-origins`, unter welcher Adresse du ihn im Browser aufrufst.

Ohne den dritten Punkt lehnt der Reader alle Änderungen mit **„Anfrage von fremder Herkunft
abgelehnt“** ab, zum Beispiel beim Anlegen eines Abos. Das ist ein Schutz davor, dass eine fremde
Webseite im Hintergrund deinen Reader bedient: Der Reader nimmt Änderungen nur an, wenn sie von seiner
eigenen Adresse kommen. Hinter einem Proxy kennt er diese Adresse aber nicht, er sieht nur
`127.0.0.1:8080`. Gib sie ihm deshalb beim Start mit, genau so, wie sie in der Adresszeile des Browsers
steht, mit `https://`, ohne Schrägstrich am Ende und mit Port, falls er nicht 443 ist:

```bash
java -jar rss-reader.jar --reader.allowed-origins=https://rss.example.com
```

Mehrere Adressen trennst du mit Kommas. Alternativ reicht der Proxy die Adresse selbst weiter (bei nginx
`proxy_set_header Host $host;`, bei Apache `ProxyPreserveHost On`, Caddy macht das von sich aus); dann
ist `--reader.allowed-origins` nicht nötig.

#### Beispiel: nginx

Das Passwort legst du einmalig mit `htpasswd` aus dem Paket `apache2-utils` an. Statt `leser` kannst du
einen beliebigen Benutzernamen wählen:

```bash
sudo htpasswd -c /etc/nginx/rss-reader.htpasswd leser
```

```nginx
server {
    listen 443 ssl;
    server_name rss.example.com;
    # ssl_certificate und ssl_certificate_key, z. B. von Let's Encrypt (certbot)

    auth_basic "RSS Reader";
    auth_basic_user_file /etc/nginx/rss-reader.htpasswd;

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-Proto $scheme;
        # Zusammenfassungen und Übersetzungen kommen gestreamt: nicht puffern, länger warten
        proxy_buffering off;
        proxy_read_timeout 300s;
    }
}
```

Ohne `proxy_buffering off` funktionieren Zusammenfassung und Übersetzung zwar auch, der Text erscheint
dann aber erst am Ende auf einmal statt nach und nach.

#### Beispiel: Caddy

Caddy holt das HTTPS-Zertifikat selbst. Den Passwort-Hash erzeugst du mit `caddy hash-password`:

```caddy
rss.example.com {
    basic_auth {
        leser <Hash aus caddy hash-password>
    }
    reverse_proxy 127.0.0.1:8080
}
```

Ältere Caddy-Versionen (vor 2.8) schreiben `basicauth` statt `basic_auth`.

#### Als Dienst starten (Linux mit systemd)

Damit der Reader nach einem Neustart des Servers wieder läuft, richtest du ihn als Dienst ein. Ein
Beispiel für `/etc/systemd/system/rss-reader.service`, mit dem JAR unter `/opt/rss-reader` und den Daten
unter `/var/lib/rss-reader`:

```ini
[Unit]
Description=RSS Reader
After=network-online.target
Wants=network-online.target

[Service]
User=rss-reader
WorkingDirectory=/opt/rss-reader
ExecStart=/usr/bin/java -jar /opt/rss-reader/rss-reader.jar \
  --reader.data-dir=/var/lib/rss-reader \
  --reader.allowed-origins=https://rss.example.com
Restart=on-failure

[Install]
WantedBy=multi-user.target
```

Der Benutzer `rss-reader` muss in `/var/lib/rss-reader` schreiben dürfen. Danach:

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now rss-reader
journalctl -u rss-reader -f      # Ausgabe ansehen
```

Für die YouTube-Zusammenfassungen muss yt-dlp auch auf dem Server installiert sein; liegt es nicht im
`PATH`, ergänzt du `--reader.video.yt-dlp-command=/pfad/zu/yt-dlp`.

#### Gut zu wissen

- **Daten übernehmen:** Kopiere den `data`-Ordner vom eigenen Rechner auf den Server, während beide
  Reader gestoppt sind, siehe [Datensicherung](#15-datensicherung-und-aktualisierung). Die Datei
  `secret.key` muss mit, sonst sind gespeicherte Zugangsdaten nicht mehr lesbar. Alternativ nimmst du
  nur die Abos per OPML-Export und -Import mit.
- **Bookmarklet:** Es öffnet immer die Adresse, von der du es genommen hast. Ziehe es deshalb erneut aus
  den Einstellungen des Readers auf dem Server in die Lesezeichenleiste.
- **Kosten begrenzen:** Halte das Tageslimit in den KI-Einstellungen niedrig (Standard 200 Chat-Aufrufe).
  Es begrenzt die Kosten auch dann, wenn doch einmal jemand Unbefugtes an den Reader kommt.
- **Ohne Webserver:** Wer keinen Proxy einrichten möchte, erreicht den Reader auch über einen
  SSH-Tunnel (`ssh -L 8080:127.0.0.1:8080 benutzer@server`, danach http://127.0.0.1:8080 im
  Browser) oder über ein VPN wie WireGuard oder Tailscale. `server.address` auf eine öffentliche
  Adresse umzustellen, ist dagegen keine gute Idee: Dann ist der Reader ohne jeden Schutz im Netz.

---

## 3. Erste Schritte

### Das erste Abo anlegen

1. Klicke links oben auf **„Abo hinzufügen“**.
2. Lass die Quelle auf **„Feed oder Website“** stehen und gib eine Adresse ein. Das kann die
   Feed-Adresse selbst sein (`https://example.org/feed.xml`) oder einfach die Startseite einer
   Website (`https://example.org`).
3. Wähle optional einen Feed-Ordner.
4. Klicke auf **„Abonnieren“**.

Findet der Reader auf einer Website mehrere Feeds (etwa „Alle Beiträge“ und „Kommentare“), zeigt er sie
zur Auswahl. Wähle einen aus und klicke auf **„Ausgewählten Feed abonnieren“**.

Das neue Abo erscheint sofort links in der Seitenleiste, seine Artikel in der Liste.

### YouTube-Kanäle abonnieren

YouTube bietet für jeden Kanal und jede Playlist einen Feed mit den 15 neuesten Videos. Du musst ihn
nicht selbst suchen: Gib im Dialog **„Abo hinzufügen“** einfach die Adresse ein, die du im Browser
siehst:

- einen Kanal, z. B. `https://www.youtube.com/@kurzgesagt` oder
  `https://www.youtube.com/channel/UCsXVk37bltHxD1rDPwtNM8Q`,
- eine Playlist, z. B. `https://www.youtube.com/playlist?list=PL…`,
- oder ein einzelnes Video, auch als Kurzlink `https://youtu.be/…` – dann abonniert der Reader den
  Kanal, aus dem es stammt.

Bei YouTube-Adressen erscheint die Option **„Shorts weglassen“**. Damit abonnierst du nur die normalen
Videos des Kanals. Bei Kanälen, die viele Shorts veröffentlichen, lohnt sich das: Der Feed enthält nur
15 Einträge, und ohne die Option verdrängen Shorts die langen Videos daraus. YouTube dokumentiert diesen
Feed nicht offiziell; sollte er eines Tages nicht mehr funktionieren, abonniere den Kanal ohne die
Option.

Gut zu wissen:

- Das Abo trägt den Namen des Kanals, auch mit „Shorts weglassen“.
- Beim Abonnieren siehst du nur die 15 neuesten Videos, ältere holt der Reader nicht nach. Danach
  sammelt er jedes neue Video, auch wenn es später aus dem Feed herausfällt.
- Als Text zeigt der Reader die Videobeschreibung. Sie besteht bei vielen Kanälen vor allem aus Links,
  Werbung für Sponsoren und Hashtags. Mit den Video-Zusammenfassungen steht stattdessen der Inhalt des
  Videos in der Liste.

**Videos im Reader ansehen:** Am aufgeklappten Video-Artikel startet **„Abspielen“** den YouTube-Player
direkt in der Liste; **„Video schließen“** beendet ihn. Es läuft immer nur ein Video: Startest du ein
anderes oder klappst den Artikel zu, endet das vorige. Vollbild geht über den Knopf im Player. Das Video
zählt dann wie ein geöffnetes Original, also als gelesen und als Interesse für „Wichtig für dich“.

Der Player kommt von `youtube-nocookie.com`, der Variante ohne Werbe-Cookies. YouTube erfährt erst etwas,
wenn du auf „Abspielen“ klickst; beim bloßen Lesen der Liste lädt der Reader nur das Vorschaubild.
Manche Videos erlauben das Einbetten nicht; dann zeigt der Player einen Hinweis, und du öffnest das
Video mit **„Original öffnen“** bei YouTube.

Mit eingeschalteten KI-Funktionen kann der Reader neue Videos auch zusammenfassen, siehe
[YouTube-Videos zusammenfassen](#youtube-videos-zusammenfassen).

### Abos aus einem anderen Reader übernehmen (OPML-Import)

Fast jeder Feed-Reader kann seine Abo-Liste als OPML-Datei exportieren. So übernimmst du sie:

1. Öffne oben rechts das Menü (**⋮**) und wähle **„OPML-Import“**.
2. Wähle die Datei aus.
3. Nach dem Import zeigt ein Bericht, wie viele Abos und Ordner angelegt wurden und welche Einträge
   übersprungen wurden (zum Beispiel, weil es sie schon gab).

Die Ordnerstruktur aus der Datei bleibt erhalten. Die Artikel werden im Hintergrund abgerufen und
erscheinen nach und nach.

### Grundeinstellungen

Öffne **⋮ → Einstellungen** und lege fest:

- **Ansicht**: ausführlich (mit Textanfang) oder kompakt (eine Zeile pro Artikel).
- **Sortierung**: neueste oder älteste zuerst.
- **Abrufintervall**: Wie oft alle Abos abgerufen werden (Standard 30 Minuten, 5 bis 1.440).
- **Gelesene Artikel löschen nach (Tagen)**: Standard 90 Tage.
- **Dunkles Farbschema**.

Alle Einstellungen werden sofort gespeichert und gelten auch nach einem Neustart.

---

## 4. Die Oberfläche im Überblick

Die Oberfläche besteht aus drei Bereichen.

**Kopfzeile** (oben, blau):

- **Suchfeld** für die Volltextsuche.
- **Frage stellen** (Sprechblase; nur mit KI, siehe [Abschnitt 12](#12-ki-funktionen)).
- **Seite speichern** (Lesezeichen mit Plus).
- **Aktualisieren** ruft alle Abos sofort ab.
- **Ansicht** ausführlich oder kompakt.
- **Ungelesen / Alle** schaltet zwischen nur ungelesenen und allen Artikeln um.
- **Alle als gelesen markieren** (Doppelhaken).
- **Menü (⋮)** mit Statistiken, Einstellungen, OPML-Import und -Export und der Übersicht der
  Tastaturkürzel.

Auf schmalen Bildschirmen wandern einige Knöpfe ins Menü, und die Seitenleiste öffnet sich über das
Symbol ☰ links oben.

**Seitenleiste** (links):

- **Alle Artikel** aus allen Abos, mit der Zahl der ungelesenen.
- **Mit Stern**: alle Artikel, die du mit einem Stern markiert hast.
- **Gespeicherte Seiten**: Webseiten, die du über „Seite speichern“ abgelegt hast.
- **Speicherordner**: deine eigenen Sammlungen.
- **Abos**, auf Wunsch in Feed-Ordnern gruppiert, jeweils mit der Zahl der ungelesenen Artikel.

**Artikelliste** (Mitte): Über der Liste stehen der Name der Ansicht, die Zahl der ungelesenen
Artikel, die Sortierung und – je nach Ansicht – weitere Knöpfe wie **Digest** oder das Auge für
**ausgeblendete Artikel**.

---

## 5. Artikel lesen

### Ansichten

- **Ausführliche Ansicht**: Jeder Artikel zeigt Titel, Quelle, Alter, Lesezeit und den Textanfang.
  Mit **„Weiterlesen“** klappst du den ganzen Artikel auf.
- **Kompakte Ansicht**: Eine Zeile pro Artikel. Ein Klick klappt den Artikel auf.

Beim Aufklappen scrollt die Liste so, dass der Titel des Artikels ganz oben steht. Ein vorher geöffneter
Artikel klappt dabei zu. Ist „Artikel beim Scrollen automatisch als gelesen markieren“ eingeschaltet,
gelten ungelesene Artikel darüber danach als gelesen, weil sie nach oben aus dem Bild gescrollt wurden.

Umschalten über die Knöpfe in der Kopfzeile oder mit den Tasten `1` und `2`.

In beiden Ansichten steht links neben dem Titel das Icon des Abos, dasselbe wie in der Abo-Liste. So
siehst du auf einen Blick, woher ein Artikel stammt; fährst du mit der Maus darüber, erscheint der Name
des Abos. Hat eine Seite kein eigenes Icon, zeigt der Reader das RSS-Symbol. Gespeicherte Seiten
gehören zu keinem Abo und haben kein Icon.

### Gelesen und ungelesen

- **Automatisch**: Scrollst du an einem Artikel vorbei, gilt er als gelesen. Das lässt sich unter
  „Einstellungen → Artikel beim Scrollen automatisch als gelesen markieren“ abschalten. In
  Suchergebnissen markiert der Reader nichts automatisch.
- **Beim Öffnen**: Ein aufgeklappter Artikel ist gelesen.
- **Von Hand**: Knopf **„Als gelesen markieren“** bzw. **„Als ungelesen markieren“** am Artikel oder
  Taste `m`. Hast du einen Artikel als ungelesen markiert, markiert ihn das Scrollen in dieser Sitzung
  nicht erneut.
- **Alle als gelesen markieren** (Doppelhaken oder `Shift`+`A`) gilt für die gerade angezeigte
  Ansicht, also für alle Artikel, für ein Abo oder für einen Ordner. Artikel, die erst nach dem Laden
  der Liste eingetroffen sind, bleiben ungelesen.

Im Filter **„Ungelesen“** verschwinden gelesene Artikel nicht sofort, sondern erst beim nächsten Laden
der Liste. So springt die Liste beim Lesen nicht.

In **„Mit Stern“** und in Speicherordnern werden immer alle Artikel gezeigt, auch gelesene.

### Sortierung

Über der Liste wählst du **„Neueste zuerst“** oder **„Älteste zuerst“**. Mit eingeschalteter KI gibt
es zusätzlich **„Wichtig für dich“** (siehe [Abschnitt 12](#wichtig-für-dich)).

### Aktionen an einem Artikel

Am aufgeklappten Artikel stehen:

| Knopf | Wirkung | Taste |
| --- | --- | --- |
| **Stern** | Stern setzen oder entfernen | `s` |
| **Speichern in …** | In einem oder mehreren Speicherordnern ablegen | `b` |
| **Als gelesen / ungelesen markieren** | Lesestatus umschalten | `m` |
| **Regel erstellen** | Neue Regel mit diesem Abo und Autor als Vorschlag | |
| **Original öffnen** | Den Artikel auf der Website in einem neuen Tab öffnen | `v` |
| **Zusammenfassen**, **Übersetzen**, **Vorlesen** | Nur mit KI-Funktionen | `z` |
| **Video zusammenfassen**, **Transkript** | Nur bei YouTube-Videos mit KI-Funktionen | |

Die **Lesezeit** steht neben dem Datum (in der kompakten Ansicht im Tooltip). Für Videos kann der
Reader stattdessen die Laufzeit zeigen: „Einstellungen → Bei Videos die Laufzeit statt der Lesezeit
zeigen“.

### Mit der Tastatur lesen

Die schnellste Art zu lesen: `j` öffnet den nächsten Artikel, `k` den vorherigen. Mit `s`, `m`, `v`
und `b` bearbeitest du den gerade geöffneten Artikel. `?` zeigt alle Kürzel, die vollständige Liste
steht in [Abschnitt 14](#14-tastaturkürzel).

---

## 6. Abos und Ordner verwalten

### Feed-Ordner

- **Anlegen**: In der Seitenleiste neben „Abos“ auf das Ordner-Symbol mit Plus klicken.
- **Sortieren und verschieben**: Abos und Ordner lassen sich per Drag-and-drop umsortieren und in
  andere Ordner ziehen.
- **Umbenennen, abrufen, löschen**: über das Kontextmenü des Ordners (Rechtsklick, auf dem Handy
  lange tippen). Beim Löschen eines Ordners bleiben die Abos erhalten und rutschen auf die oberste
  Ebene.
- Ein Klick auf einen Ordner zeigt die Artikel aller Abos darin.

Ordner merken sich, ob sie auf- oder zugeklappt sind.

### Das Kontextmenü eines Abos

Rechtsklick auf ein Abo (auf dem Handy lange tippen) bietet:

- **Abrufen**: dieses Abo sofort abrufen.
- **Feed-Einstellungen …**: siehe unten.
- **Bei neuen Artikeln benachrichtigen**: jeder neue Artikel dieses Abos kommt als Push-Nachricht
  (setzt eingerichtete Benachrichtigungen voraus, [Abschnitt 10](#10-benachrichtigungen-aufs-handy-ntfy)).
- **Umbenennen**, **Verschieben** in einen anderen Ordner.
- **Abbestellen**: Das Abo und seine Artikel werden gelöscht. Artikel mit Stern und gespeicherte
  Artikel bleiben erhalten und stehen weiter unter „Mit Stern“ bzw. im Speicherordner.

Hat ein Abo beim letzten Abruf einen Fehler gemeldet (Seite nicht erreichbar, kein gültiger Feed),
erscheint daneben ein Warnsymbol. Fährst du mit der Maus darüber, siehst du die Fehlermeldung. Ein
fehlerhaftes Abo wird automatisch seltener abgerufen und erholt sich von selbst, sobald die Quelle
wieder funktioniert.

### Feed-Einstellungen

Über **„Feed-Einstellungen …“** passt du ein einzelnes Abo an:

- **Titel** und **Feed-Ordner**.
- **Abrufintervall**: eigenes Intervall für dieses Abo, zum Beispiel seltener für ein Blog, das einmal
  im Monat schreibt.
- **Abruf pausieren**: Das Abo wird vorerst nicht abgerufen, bleibt aber mit seinen Artikeln erhalten.
- **Eigener User-Agent**: für Websites, die unbekannte Programme abweisen.
- **Volltext laden**: Viele Feeds liefern nur einen Anriss. Mit dieser Option lädt der Reader für neue
  Artikel die Originalseite und übernimmt den Haupttext. Passt die automatische Erkennung nicht, gib
  unter **„Selektor für den Haupttext“** einen CSS-Selektor an, etwa `article .content`.
- **Elemente entfernen**: CSS-Selektoren für störende Teile, zum Beispiel `.newsletter-box` oder
  `.ad`.
- **Umschreib-Regeln**: Suchen und Ersetzen im Text, auf Wunsch als regulärer Ausdruck. Nützlich, um
  wiederkehrende Floskeln zu entfernen.

**„Vorschau“** zeigt den neuesten Artikel vorher und nachher. **„Auf vorhandene anwenden“** verarbeitet
die bereits gespeicherten Artikel neu; Lesestatus, Sterne und Speicherordner bleiben dabei unverändert.

### Webseiten ohne Feed abonnieren

Manche Seiten (Vereinsnachrichten, Stadtwerke, kleine Firmen) haben keinen Feed. Du kannst sie trotzdem
abonnieren:

1. **„Abo hinzufügen“** → Quelle **„Webseite ohne Feed“**.
2. **Seiten-URL** eingeben, zum Beispiel die Nachrichtenübersicht.
3. CSS-Selektoren angeben:
   - **Eintrag**: das Element, das einen Beitrag umschließt, zum Beispiel `article.teaser`.
   - **Titel** und **Link** innerhalb des Eintrags, zum Beispiel `h2` und `a`.
   - Optional **Datum**, **Zusammenfassung** und **Bild**.
4. **„Vorschau“** zeigt die ersten zehn gefundenen Einträge. Stimmen sie, klicke auf
   **„Abonnieren“**.

Tipp: Die Selektoren findest du in den Entwicklerwerkzeugen des Browsers (`F12`, dann mit der
Element-Auswahl auf einen Beitrag klicken). JavaScript auf der Seite führt der Reader nicht aus; Seiten,
die ihren Inhalt erst im Browser nachladen, funktionieren deshalb nicht.

### Aufbewahrung: Wann werden Artikel gelöscht?

Einmal am Tag (nachts um 3:30 Uhr) räumt der Reader auf. Gelöscht wird ein Artikel nur, wenn **alles**
zutrifft:

- er ist gelesen,
- er hat keinen Stern,
- er liegt in keinem Speicherordner,
- er ist älter als die eingestellte Aufbewahrungsdauer (Standard 90 Tage).

Außerdem bleiben die neuesten 200 Artikel jedes Abos immer erhalten. Gespeicherte Seiten werden nie
automatisch gelöscht.

---

## 7. Artikel merken: Stern, Speicherordner, Seiten speichern

### Stern

Ein Stern ist die schnellste Art, sich etwas zu merken: Klick auf den Stern am Artikel oder Taste `s`.
Alle Artikel mit Stern findest du unter **„Mit Stern“**, sortiert nach dem Zeitpunkt, an dem du den
Stern gesetzt hast. Artikel mit Stern werden nie automatisch gelöscht.

### Speicherordner

Speicherordner sind eigene Sammlungen, zum Beispiel „Rezepte“, „Später lesen“ oder „Projekt X“.

1. **Anlegen**: In der Seitenleiste neben „Speicherordner“ auf das Symbol klicken, oder direkt im
   Dialog „Speichern in …“ einen neuen Ordner anlegen.
2. **Ablegen**: Am Artikel **„Speichern in …“** (Taste `b`) und einen oder mehrere Ordner anhaken.
   Ein Artikel kann in mehreren Ordnern gleichzeitig liegen.
3. **Entfernen**: Im Speicherordner am Artikel **„Aus Ordner entfernen“**, oder im Dialog den Haken
   entfernen.

Ist die KI eingeschaltet, schlägt der Dialog passende Ordner vor („Passt zu den Artikeln, die schon in
diesem Ordner liegen“).

Speicherordner lassen sich über ihr Kontextmenü umbenennen und löschen. Beim Löschen eines Ordners
bleiben die Artikel erhalten, solange sie einen Stern haben, in einem anderen Ordner liegen oder noch
nicht zu alt sind.

### Beliebige Webseiten speichern

Auch Seiten, die zu keinem Abo gehören, kannst du ablegen:

1. Klicke in der Kopfzeile auf **„Seite speichern“**.
2. Gib die Adresse ein und wähle optional einen Speicherordner.
3. Der Reader lädt die Seite, übernimmt den Haupttext ohne Navigation und Werbung und legt sie unter
   **„Gespeicherte Seiten“** ab.

Gespeicherte Seiten werden nie automatisch gelöscht. Am Artikel gibt es zusätzlich **„Erneut laden“**
(falls sich die Seite geändert hat oder beim Speichern nicht erreichbar war) und **„Seite löschen“**.

### Das Bookmarklet

Noch bequemer geht es mit dem Bookmarklet, einem Lesezeichen, das die gerade angezeigte Seite an den
Reader schickt:

1. Öffne **⋮ → Einstellungen** und suche den Abschnitt **„Bookmarklet ‚Seite speichern‘“**.
2. Ziehe den Knopf **„Im RSS Reader speichern“** in die Lesezeichenleiste deines Browsers. Geht das
   nicht, kopiere mit **„Code kopieren“** den Code und lege von Hand ein Lesezeichen mit diesem Code als
   Adresse an.
3. Auf einer beliebigen Website klickst du nun auf das Lesezeichen. Der Reader öffnet sich mit dem
   Speicherdialog für diese Seite.

Bietet die Seite einen Feed an, kannst du ihn im selben Dialog gleich abonnieren.

Damit das Bookmarklet funktioniert, muss der Reader laufen.

---

## 8. Suchen

Gib einen Begriff in das Suchfeld der Kopfzeile ein und drücke `Enter` (oder `/`, um das Suchfeld per
Tastatur zu erreichen). Gesucht wird in Titel, Zusammenfassung, Text, Autor und Name des Abos aller
Artikel, auch in gelesenen. Treffer im Titel zählen am meisten. Fundstellen sind gelb hervorgehoben.

### Suchsyntax

| Eingabe | Findet |
| --- | --- |
| `kernel treiber` | Artikel mit **beiden** Wörtern |
| `"neuer kernel"` | die genaue Wortfolge |
| `daten*` | Wörter, die mit „daten“ beginnen: Daten, Datenschutz, Datenbank … |

Eine Oder-Suche oder das Ausschließen von Wörtern gibt es nicht: Jedes Wort muss vorkommen.

Groß- und Kleinschreibung spielt keine Rolle, ebenso wenig Umlaute (`muller` findet „Müller“) und
einfache Wortformen (`artikel` findet auch „Artikeln“). Zusammengesetzte Wörter werden nicht zerlegt:
„Datenschutz“ findet nicht „Datenschutzgrundverordnung“, wohl aber `datenschutz*`.

### Suchfilter

Über der Trefferliste grenzt du die Suche ein:

- **Suchen in**: alle Abos, ein Ordner oder ein einzelnes Abo.
- **Nur ungelesene** und **Mit Stern**.
- **Sortierung der Treffer**: nach Relevanz oder neueste zuerst.
- **Nach Bedeutung** (nur mit KI): findet auch Artikel, die das Thema mit anderen Worten behandeln.

---

## 9. Regeln

Regeln behandeln neue Artikel automatisch, sobald sie abgerufen werden. Beispiele:

- Alle Artikel, deren Titel „Release“ enthält: **Stern setzen** und **benachrichtigen**.
- Alle Artikel eines Abos, deren Autor „Gastbeitrag“ ist: **als gelesen markieren**.
- Alle Artikel mit „Gewinnspiel“ im Titel: **ausblenden**.
- Alle Videos, die länger als 60 Minuten sind: in den Speicherordner **„Wochenende“**.

### Eine Regel anlegen

1. Öffne **⋮ → Einstellungen → Regeln verwalten** und klicke auf **„Neue Regel“**. Oder nimm am
   Artikel **„Regel erstellen“**: Dann sind Abo und Autor schon vorausgefüllt, und Wörter aus dem
   Titel werden als Bedingung vorgeschlagen.
2. Gib einen **Namen** ein.
3. Wähle unter **„Gilt für“**: alle Abos, einen Feed-Ordner oder ein einzelnes Abo.
4. Lege die **Bedingungen** fest. Jede besteht aus Feld, Operator und Wert:

   | Feld | Operatoren |
   | --- | --- |
   | Titel, Inhalt, Zusammenfassung, Autor | enthält, enthält nicht, beginnt mit, regulärer Ausdruck |
   | Link (URL) | enthält, enthält nicht, regulärer Ausdruck |
   | Kategorie | ist gleich, enthält |
   | Veröffentlicht | älter als (Tage) |
   | Lesezeit | länger als (Minuten) |
   | KI-Bedingung (nur mit KI) | trifft zu |

   Bei mehreren Bedingungen wählst du, ob **alle zutreffen müssen** oder **eine genügt**. Groß- und
   Kleinschreibung spielt keine Rolle.
5. Wähle eine oder mehrere **Aktionen**: als gelesen markieren, Stern setzen, in Speicherordner
   speichern, ausblenden, Benachrichtigung senden (mit Priorität).
6. Optional: **„Weitere Regeln überspringen, wenn diese zutrifft“**.
7. Klicke auf **„Testen“**: Der Reader zeigt, auf welche der neuesten 500 Artikel die Regel zutreffen
   würde. Passt das Ergebnis, klicke auf **„Speichern“**.

### Reihenfolge und Verwaltung

Regeln laufen von oben nach unten. Die Reihenfolge änderst du per Drag-and-drop in der Regel-Liste.
Ein Klick auf eine Regel öffnet sie zum Bearbeiten, der Schalter daneben schaltet sie ein oder aus, und
das Menü der Regel bietet **„Auf vorhandene anwenden …“** und **„Löschen“**.

### Auf vorhandene Artikel anwenden

Regeln wirken zunächst nur auf neue Artikel. Mit **„Auf vorhandene anwenden …“** im Menü einer Regel
führst du ihre Aktionen auch für bereits vorhandene Artikel aus. Vorher fragt der Reader nach und
nennt die Zahl der betroffenen Artikel. Benachrichtigungen werden dabei nicht gesendet.

### Ausgeblendete Artikel wiederfinden

Ausgeblendete Artikel erscheinen nicht mehr in der Liste, werden aber nicht gelöscht. Über das
**Augen-Symbol** über der Liste („Ausgeblendete zeigen“) blendest du sie vorübergehend wieder ein.

---

## 10. Benachrichtigungen aufs Handy (ntfy)

Der Reader kann dir neue Artikel als Push-Nachricht schicken. Dafür nutzt er
[ntfy](https://ntfy.sh/), einen kostenlosen Dienst mit Apps für Android und iOS.

### Einrichten

1. Installiere die **ntfy-App** auf deinem Handy.
2. Öffne im Reader **⋮ → Einstellungen → Benachrichtigungen (ntfy)**.
3. **Server-URL**: Lass `https://ntfy.sh` stehen oder trage einen eigenen ntfy-Server ein.
4. **Topic**: Das ist der „Kanal“, über den die Nachrichten laufen. Klicke auf
   **„Zufälliges Topic“**, damit niemand den Namen erraten kann: Auf ntfy.sh kann jeder ein Topic
   mitlesen, der seinen Namen kennt.
5. Optional: **Zugangstoken** oder **Benutzername und Passwort**, wenn dein ntfy-Server das verlangt.
   Diese Angaben werden verschlüsselt gespeichert.
6. Optional: **„Adresse der App für Klick-Links“**. Trägst du hier die Adresse des Readers ein, öffnet
   ein Tipp auf die Nachricht den Artikel im Reader statt auf der Website.
7. Speichere und klicke auf **„Testnachricht senden“**.
8. Abonniere in der ntfy-App **dasselbe Topic** (und gegebenenfalls denselben Server).

### Was benachrichtigt wird

- Artikel, auf die eine **Regel mit der Aktion „Benachrichtigung senden“** zutrifft.
- Alle neuen Artikel eines Abos, bei dem im Kontextmenü **„Bei neuen Artikeln benachrichtigen“**
  eingeschaltet ist.

### Priorität, Ruhezeit und Drosselung

- **Priorität** 1 (minimal) bis 5 (dringend) steuert, wie auffällig die Nachricht auf dem Handy
  erscheint. Die **Standard-Priorität** gilt, wenn eine Regel keine eigene festlegt.
- **Ruhezeit** (zum Beispiel 22 bis 7 Uhr): In dieser Zeit hält der Reader Nachrichten zurück und
  schickt danach **eine** Sammelnachricht. Nur Priorität 5 kommt auch in der Ruhezeit sofort.
- **Drosselung**: Höchstens zehn Nachrichten je Regel und Stunde. Was darüber hinausgeht, fasst der
  Reader zusammen, damit dein Handy nicht im Minutentakt vibriert.

Benachrichtigt wird nur über wirklich neue Artikel. Beim ersten Abruf eines neuen Abos kommt keine
Nachrichtenflut.

---

## 11. Statistiken und Aufräumen

Unter **⋮ → Statistiken** siehst du für jedes Abo:

- **Artikel pro Woche** und den Zeitpunkt des **letzten Artikels**,
- wie viele Artikel **ungelesen**, **geöffnet** und **gespeichert** sind,
- den **Status**: inaktiv (seit 90 Tagen kein neuer Artikel) oder fehlerhaft.

Ein Diagramm zeigt die Zahl neuer Artikel pro Tag.

Zum Aufräumen filterst du mit **„Nur inaktive“** oder **„Nur fehlerhafte“**, wählst die Abos aus und
bestellst sie gesammelt ab. Abos, die du kaum öffnest, erkennst du an einer niedrigen Zahl geöffneter
Artikel.

---

## 12. KI-Funktionen

Die KI-Funktionen sind **freiwillig**. Ohne Einrichtung bleibt alles aus, und der Reader nimmt keinen
Kontakt zu einem KI-Dienst auf. Einzige Ausnahme ist das Vorlesen, das ganz im Browser läuft.

### Was du brauchst

Einen Zugang zu einem **OpenAI-kompatiblen Endpunkt**. Zwei typische Wege:

- **OpenRouter** (voreingestellt): ein Konto auf [openrouter.ai](https://openrouter.ai/), ein
  API-Schlüssel und etwas Guthaben. Über OpenRouter erreichst du viele Modelle verschiedener Anbieter.
  Die Kosten pro Zusammenfassung liegen je nach Modell meist im Bruchteil eines Cents.
- **Lokal**, zum Beispiel mit [Ollama](https://ollama.com/) oder [LM Studio](https://lmstudio.ai/).
  Das kostet nichts, und keine Daten verlassen den Rechner, braucht aber einen leistungsfähigen
  Rechner.

### Einrichten

Die Kurzfassung folgt hier. Jedes Feld, empfohlene Modelle, Kosten und Fehlermeldungen erklärt
[KI-Funktionen konfigurieren](KI-KONFIGURATION.md) ausführlich am Beispiel OpenRouter.

1. Öffne **⋮ → Einstellungen → KI-Funktionen**.
2. **Basis-URL**:
   - OpenRouter: `https://openrouter.ai/api/v1`
   - Ollama: `http://localhost:11434/v1`
   - LM Studio: `http://localhost:1234/v1`

   Andere Adressen müssen mit `https` beginnen.
3. **API-Schlüssel** eintragen (bei lokalen Modellen leer lassen). Der Schlüssel wird verschlüsselt
   gespeichert; die Oberfläche zeigt danach nur noch die letzten vier Zeichen.
4. **Chat-Modell** eintragen, zum Beispiel ein aktuelles kleines Modell. **„Modelle vom Endpunkt
   laden“** holt die Liste der angebotenen Modelle zur Auswahl.
5. Optional ein **„Günstiges Modell“** für Massenaufgaben (KI-Bedingungen in Regeln). Ohne Angabe
   gilt das Chat-Modell.
6. Für Dubletten, Suche nach Bedeutung, ähnliche Artikel, Ordnervorschläge und „Wichtig für dich“
   brauchst du ein **Embedding-Modell**, zum Beispiel `openai/text-embedding-3-small` bei OpenRouter
   oder `nomic-embed-text` bei Ollama. Liegt es bei einem anderen Anbieter, schalte **„Eigener
   Endpunkt für Embeddings“** ein und trage Adresse und Schlüssel dafür ein.
7. Schalte oben **„KI-Funktionen einschalten“** ein. Ein Hinweis nennt den Server, an den Artikeltexte gehen;
   bestätige mit **„Einschalten“**.
8. Klicke auf **„Speichern und Verbindung testen“**. Der Test prüft Modellliste, Chat und Embeddings
   und zeigt die **Vektorlänge** des Embedding-Modells. Weicht sie vom Feld **„Dimensionen“** ab, trage
   den angezeigten Wert ein, speichere und **starte den Reader neu**.
9. Schalte unter **„Funktionen“** einzeln ein, was du nutzen willst, und speichere.

Unter **„Weitere Einstellungen“** findest du das **Tageslimit** (Standard 200 Chat-Aufrufe pro Tag),
die **Ausgabesprache** (Standard Deutsch), die Schwelle für Dubletten und die Timeouts.

Unter dem Formular zeigt der Reader den heutigen Verbrauch und den Fortschritt der Embeddings.

### Zusammenfassung

Am aufgeklappten Artikel **„Zusammenfassen“** oder Taste `z`. Die Kernpunkte erscheinen nach und nach
über dem Artikel. Die Zusammenfassung wird gespeichert; beim nächsten Öffnen ist sie sofort da und
kostet nichts.

### Embeddings und was darauf aufbaut

Ist **„Embeddings für neue Artikel berechnen“** eingeschaltet, berechnet der Reader im Hintergrund für jeden Artikel einen
Vektor, der seinen Inhalt beschreibt. Beim ersten Einschalten kann das bei vielen Artikeln eine Weile
dauern; der Fortschritt steht in den Einstellungen. Darauf bauen auf:

- **Dubletten bündeln**: Dieselbe Meldung aus mehreren Abos erscheint nur einmal, mit einem Hinweis wie
  **„+2 Quellen“**. Ein Klick darauf zeigt die anderen Quellen. Liest du die Meldung, gelten alle
  Fassungen als gelesen.
- **Suche nach Bedeutung**: Schalter **„Nach Bedeutung“** in der Suche. „Feuerberg“ findet dann auch
  Artikel über einen Vulkan.
- **Ähnliche Artikel** erscheinen unter einem geöffneten Artikel.
- **Ordnervorschläge** im Dialog „Speichern in …“.

### Digest

Der Knopf **„Digest“** über der Liste fasst die ungelesenen Artikel der Ansicht nach Themen zusammen,
wahlweise seit gestern, der letzten 3 oder 7 Tage. Jedes Thema nennt seine Artikel als Links.
**„Abgedeckte Artikel als gelesen markieren“** markiert genau die genannten Artikel.

### Wichtig für dich

Eine Sortierung, die lernt, was dich interessiert. Sie braucht Embeddings.

- **So lernt sie**: Als Interesse zählen Stern, Speichern, „Original öffnen“ und das Aufklappen eines
  Artikels in der **kompakten** Ansicht. Als Desinteresse zählt, wenn du in der kompakten Ansicht an
  einem Artikel nur vorbeiscrollst.
- **Training**: Ab 50 Artikeln mit Interesse und 10 übersprungenen trainiert der Reader jede Nacht ein
  kleines Modell auf deinem Rechner. Mit **„Jetzt trainieren“** in den KI-Einstellungen geht es sofort.
  Dort steht auch, wie viele Signale schon gesammelt sind.
- **Nutzen**: Wähle über der Liste die Sortierung **„Wichtig für dich“**. Solange noch kein Modell da
  ist, ist die Option ausgegraut und nennt den Grund.

Deine Lesesignale verlassen den Rechner nie. Sie gehen nicht an den KI-Anbieter.

### Frage stellen

Über die **Sprechblase** in der Kopfzeile (auf dem Handy im Menü ⋮) stellst du Fragen an deine
gemerkten Artikel, zum Beispiel „Was stand in meinen Artikeln über Wärmepumpen im Altbau?“.

- Geantwortet wird **nur aus Artikeln mit Stern, aus Speicherordnern und aus gespeicherten Seiten**,
  nicht aus allen Artikeln und nicht aus dem Allgemeinwissen des Modells.
- Die Antwort nennt ihre Quellen als Nummern wie **[1]**. Ein Klick auf die Nummer oder auf die
  Quelle darunter öffnet den Artikel.
- Steht die Antwort nicht in deinen Artikeln, sagt der Reader das.

Tipp: Je mehr du mit Stern und in Speicherordnern sammelst, desto mehr weiß die Frage-Funktion.

### KI-Bedingungen in Regeln

Statt Wörter aufzuzählen, beschreibst du in normaler Sprache, welche Artikel gemeint sind:

1. Lege eine Regel an ([Abschnitt 9](#9-regeln)).
2. Wähle als Feld **„KI-Bedingung“**, Operator **„trifft zu“**, und schreibe als Wert zum Beispiel
   „Gesponserte Beiträge“, „Fußballergebnisse“ oder „Produkttests von Kopfhörern“.
3. Wähle eine Aktion, etwa **„Ausblenden“**.
4. **„Testen“** zeigt die Treffer unter den neuesten Artikeln und wie viele das Modell geprüft hat.

Gut zu wissen:

- Das **günstige Modell** prüft neue Artikel beim Abruf, bis zu 20 auf einmal. Jede Antwort wird
  gespeichert und kostet kein zweites Mal.
- Kombinierst du eine KI-Bedingung mit normalen Bedingungen, fragt der Reader das Modell nur, wenn die
  normalen Bedingungen nicht schon entscheiden. Das spart Kosten: „Titel enthält ‚Test‘“ **und**
  „KI-Bedingung: Produkttests von Kopfhörern“ prüft nur Artikel mit „Test“ im Titel.
- Ist die KI nicht erreichbar oder das Tageslimit erreicht, trifft die KI-Bedingung **nicht** zu. Im
  Zweifel bleibt ein Artikel also sichtbar.
- Beim ersten Abruf eines neu abonnierten Feeds wird das Modell nicht gefragt. Für vorhandene Artikel
  nutze **„Auf vorhandene anwenden“**; mit KI-Bedingung gilt das für die neuesten 500 Artikel.

### Übersetzen

Ist ein Artikel in einer anderen Sprache als deiner Ausgabesprache geschrieben, erscheint am
aufgeklappten Artikel **„Übersetzen“**. Die Übersetzung ersetzt den Text, **„Original zeigen“**
schaltet zurück. Übersetzungen werden gespeichert. Tabellen, Listen, Zwischenüberschriften und Links
bleiben erhalten; Bilder siehst du nur im Original.

Der Reader erkennt Deutsch, Englisch, Französisch, Spanisch, Italienisch, Niederländisch,
Portugiesisch, Polnisch, Schwedisch und Dänisch. Bei sehr kurzen Texten ist er unsicher und zeigt den
Knopf nicht. Sehr lange Artikel werden nur am Anfang übersetzt; ein Hinweis sagt das.

### Von einer KI geschrieben?

**„KI-Text prüfen“** am aufgeklappten Artikel lässt dein Chat-Modell einschätzen, wie wahrscheinlich der
Text ganz oder überwiegend von einer KI stammt. Du siehst:

- ein farbiges Kennzeichen mit der Wahrscheinlichkeit: **„Eher von Menschen“** (grün, unter 35 %),
  **„Unklar“** (grau, 35 bis 65 %) oder **„Eher KI“** (orange, über 65 %),
- einen Satz zur Einschätzung und bis zu drei Merkmale, die für eine KI oder einen Menschen sprechen,
- worauf die Einschätzung beruht: das Modell, die Zahl der Wörter und ob nur der Anriss aus dem Feed
  vorlag.

**Verlass dich nicht darauf.** Ob ein Text von einer KI stammt, lässt sich nicht sicher erkennen, auch
nicht mit spezialisierten Werkzeugen. Viele Redaktionen und Pressestellen schreiben formelhaft, und
KI-Texte werden oft von Menschen überarbeitet. Nimm das Ergebnis als Hinweis, bei dem sich ein zweiter
Blick lohnt, nicht als Urteil. Am aussagekräftigsten sind die genannten Merkmale.

Für Texte unter 80 Wörtern gibt es keine Einschätzung. Liefert der Feed nur einen Anriss, schalte in den
Feed-Einstellungen **„Volltext laden“** ein. Die Einschätzung wird gespeichert; bei YouTube-Videos gibt es
den Knopf nicht. Einschalten lässt sich die Funktion in den KI-Einstellungen mit **„Einschätzen, ob ein
Artikel von einer KI stammt“**.

### Vorlesen

**„Vorlesen“** am aufgeklappten Artikel liest Titel und Text mit den Stimmen deines Browsers bzw.
Betriebssystems vor. **„Vorlesen beenden“** stoppt. Wird gerade die Übersetzung gezeigt, liest der
Reader die Übersetzung.

Vorlesen braucht keinen KI-Anbieter und funktioniert auch, wenn die übrigen KI-Funktionen aus sind.
Welche Stimmen zur Verfügung stehen, hängt von Browser und Betriebssystem ab. Fehlt eine Stimme für
die Sprache des Artikels, nimmt der Browser seine Standardstimme.

### YouTube-Videos zusammenfassen

Statt ein Video anzusehen, kannst du dir erst die Kernpunkte durchlesen. Der Reader holt dafür das
Transkript des Videos (die Untertitel, bei den meisten Videos von YouTube automatisch erzeugt) und
lässt es von deinem Chat-Modell zusammenfassen. Die Zusammenfassung ist in deiner Ausgabesprache, auch
bei englischen Videos.

#### yt-dlp installieren

Die Untertitel holt das kostenlose Programm [yt-dlp](https://github.com/yt-dlp/yt-dlp), das du einmal
installierst:

- Windows: `winget install yt-dlp.yt-dlp`
- macOS: `brew install yt-dlp`
- Linux und andere: `pip install yt-dlp` oder das Paket deiner Distribution

Unter Windows installiert winget dabei auch FFmpeg und Deno mit. Das dauert eine Weile, weil FFmpeg
groß ist; der Reader braucht beides nicht, yt-dlp aber für andere Aufgaben. winget ergänzt den
Suchpfad, doch ein schon geöffnetes Terminal kennt ihn noch nicht. Öffne deshalb ein **neues
Terminal**, prüfe mit `yt-dlp --version`, ob das Programm gefunden wird, und starte den Reader darin
neu.

Findet das Terminal yt-dlp nicht, gib den Pfad beim Start an. Unter Windows liegt es nach der
Installation mit winget unter
`%LOCALAPPDATA%\Microsoft\WinGet\Packages\yt-dlp.yt-dlp_Microsoft.Winget.Source_8wekyb3d8bbwe\yt-dlp.exe`,
also zum Beispiel:

```
java -jar target/rss-reader.jar --reader.video.yt-dlp-command=C:/Users/DEINNAME/AppData/Local/Microsoft/WinGet/Packages/yt-dlp.yt-dlp_Microsoft.Winget.Source_8wekyb3d8bbwe/yt-dlp.exe
```

Der Reader lädt mit yt-dlp nur die Untertitel, nie das Video selbst.

#### Einschalten

In den KI-Einstellungen **„Neue YouTube-Videos aus dem Transkript zusammenfassen“** einschalten und
speichern. Fehlt yt-dlp, steht der Grund direkt unter dem Schalter.

#### So sieht es aus

- Neue Videos fasst der Reader im Hintergrund zusammen, drei Videos alle zwei Minuten. Ein einzelnes
  Video dauert etwa fünf bis zehn Sekunden plus die Antwortzeit des Modells. Abonnierst du einen
  Kanal mit 15 Videos aus den letzten drei Tagen, ist er nach etwa zehn Minuten durch.
- In der Liste steht statt der Videobeschreibung die Zusammenfassung, mit einem kleinen Video-Symbol
  davor.
- Klappst du das Video auf, steht oben die **„Video-Zusammenfassung“** mit den Kernpunkten.
  **„Transkript“** zeigt den vollständigen Text der Untertitel.
- Im Hintergrund bearbeitet der Reader nur Videos, die **höchstens drei Tage alt** sind, und keine
  ausgeblendeten. Ältere Videos – etwa bei einem Kanal, der nur alle paar Wochen etwas hochlädt –
  fasst du mit dem Knopf **„Video zusammenfassen“** am aufgeklappten Video zusammen.

#### Was du erwarten kannst

- **Hörfehler:** Automatische Untertitel schreiben Namen und Fachbegriffe oft falsch, in einem
  Nachrichtenvideo etwa „Bundesinmiss Dobrint“ statt „Bundesinnenminister Dobrindt“. Das Modell
  gleicht vieles aus. Prüfe Namen und Zahlen aber im Video, bevor du dich darauf verlässt.
- **Lange Videos:** Dem Modell gehen höchstens 30.000 Zeichen Transkript zu, das ist etwa eine halbe
  Stunde gesprochener Text. Bei längeren Videos (Podcasts, Livestream-Aufzeichnungen) fasst der Reader
  nur diesen Anfang zusammen. Das Transkript selbst speichert er vollständig.
- **Sprache:** Der Reader nimmt die Untertitel in der Sprache, die im Video gesprochen wird. Gibt es
  keine automatischen Untertitel, nimmt er von Hand erstellte, zuerst deutsche, dann englische.
- **Kosten:** Ein Video von zehn Minuten hat etwa 1.500 bis 2.000 Wörter, also rund 2.000 bis 3.000
  Tokens Eingabe. Jede Zusammenfassung ist ein Chat-Aufruf und zählt zum Tageslimit. Eine fertige
  Zusammenfassung bleibt gespeichert, auch wenn du das Modell wechselst.

#### Wenn es nicht klappt

- **„Das Video hat (noch) keine Untertitel.“** Automatische Untertitel erzeugt YouTube oft erst
  einige Stunden nach dem Hochladen. Der Reader versucht es im Abstand von drei Stunden noch dreimal.
  Livestreams, Premieren vor dem Start, Musikvideos und Videos ohne Sprache haben oft gar keine
  Untertitel.
- **„Too Many Requests“ (HTTP 429):** YouTube bremst, wenn in kurzer Zeit viele Anfragen von deinem
  Anschluss kommen. Der Reader holt deshalb pro Video nur eine Untertitelspur und versucht es nach
  einem Fehler stündlich noch zweimal. Schalte die Funktion nicht direkt nach dem Abonnieren
  Dutzender Kanäle ein, sondern lass den Reader die Videos nach und nach abarbeiten.
- **Andere Meldungen von yt-dlp** (etwa „Video unavailable“, Altersbeschränkung, nur für
  Kanalmitglieder): Solche Videos kann yt-dlp ohne Anmeldung nicht lesen; der Reader meldet sich bei
  YouTube nicht an. Taucht dieselbe Meldung bei vielen Videos auf, ist yt-dlp meist veraltet:
  `winget upgrade yt-dlp.yt-dlp`, `brew upgrade yt-dlp` oder `pip install -U yt-dlp`.

### Kosten und Datenschutz

- An den Anbieter gehen **Artikeltexte** (für Zusammenfassung, Digest, Übersetzung, KI-Bedingungen
  und Embeddings), **Video-Transkripte** und deine **Fragen**. Lesestatus, Lesesignale, Abo-Liste und Einstellungen gehen
  nicht dorthin.
- Anfragen gehen nur an die Adressen, die du eingetragen hast. Ausnahme: yt-dlp holt die Untertitel
  direkt bei YouTube.
- Das **Tageslimit** begrenzt die Zahl der Chat-Aufrufe pro Tag. Ist es erreicht, sind die Knöpfe bis
  Mitternacht ausgegraut; der Grund steht im Tooltip.
- Lehnt der Anbieter den Schlüssel ab, schaltet der Reader alle KI-Funktionen ab, bis du die
  Einstellungen speicherst.
- Ergebnisse (Zusammenfassungen, Übersetzungen, Antworten) werden gespeichert und nicht erneut
  bezahlt.

---

## 13. Einstellungen im Überblick

Alle Einstellungen erreichst du über **⋮ → Einstellungen**.

| Bereich | Einstellung | Standard |
| --- | --- | --- |
| Lesen | Ansicht (ausführlich/kompakt) | ausführlich |
| | Sortierung | neueste zuerst |
| | Beim Scrollen automatisch als gelesen markieren | an |
| | Dunkles Farbschema | aus |
| | Bei Videos die Laufzeit statt der Lesezeit zeigen | aus |
| Abruf und Aufbewahrung | Abrufintervall in Minuten (5 bis 1.440) | 30 |
| | Gelesene Artikel löschen nach (Tagen) | 90 |
| Regeln | Regeln verwalten | – |
| Benachrichtigungen (ntfy) | Server, Topic, Zugangsdaten, Ruhezeit, Priorität | aus |
| KI-Funktionen | Anbieter, Modelle, Funktionen, Tageslimit | aus |
| Bookmarklet | Lesezeichen „Im RSS Reader speichern“ | – |
| Abos | OPML-Import und -Export | – |

Für Fortgeschrittene gibt es Startoptionen wie Port, Datenordner, Abruf-Zeitlimit oder Größenlimit
für Feeds. Sie stehen im [README](../README.md#wichtige-einstellungen).

---

## 14. Tastaturkürzel

Die Kürzel funktionieren, solange kein Eingabefeld aktiv ist. `?` zeigt die Übersicht in der App.

| Taste | Wirkung |
| --- | --- |
| `j` / `k` | Nächsten / vorherigen Artikel öffnen |
| `n` / `p` | Nächsten / vorherigen Artikel auswählen, ohne ihn zu öffnen |
| `o` oder `Enter` | Ausgewählten Artikel öffnen oder schließen |
| `s` | Stern umschalten |
| `b` | „Speichern in …“ öffnen |
| `m` | Gelesen / ungelesen umschalten |
| `v` | Original in neuem Tab öffnen |
| `z` | Zusammenfassen (KI) |
| `r` | Aktuelle Ansicht aktualisieren |
| `Shift`+`A` | Alle als gelesen markieren |
| `1` / `2` | Ausführliche / kompakte Ansicht |
| `/` | Suchfeld |
| `g`, dann `a` | Zu „Alle Artikel“ |
| `g`, dann `s` | Zu „Mit Stern“ |
| `Shift`+`J` / `Shift`+`K` | Nächstes / vorheriges Abo in der Seitenleiste |
| `?` | Übersicht der Tastaturkürzel |
| `Esc` | Dialog schließen, Suchfeld verlassen |

---

## 15. Datensicherung und Aktualisierung

### Sichern

Eine Sicherung ist eine Kopie des Ordners `data`, **während der Reader nicht läuft**:

1. Reader beenden (`Strg`+`C` im Terminal).
2. Ordner kopieren, zum Beispiel:

   ```bash
   cp -r data data-backup-2026-12-21
   ```

   Unter Windows kopierst du den Ordner einfach im Explorer.
3. Reader wieder starten.

Wichtig: Die Datei `data/secret.key` gehört zur Sicherung. Ohne sie sind gespeicherte Zugangsdaten
(ntfy, KI-Schlüssel) nicht mehr lesbar und müssen neu eingegeben werden.

Zusätzlich sichert **⋮ → OPML-Export** deine Abo-Liste in einer Datei, die jeder Feed-Reader lesen
kann.

### Wiederherstellen

Reader beenden, den Ordner `data` durch die Sicherung ersetzen und neu starten. Fehlt der Suchindex
oder passt er nicht zur Datenbank, baut der Reader ihn beim Start im Hintergrund neu auf. Die Suche ist
dann für kurze Zeit unvollständig.

### Auf eine neue Version aktualisieren

1. Neuen Stand holen und bauen (`./mvnw package -DskipTests`).
2. Reader beenden.
3. Zur Sicherheit den Ordner `data` sichern.
4. Reader starten. Notwendige Änderungen an der Datenbank nimmt er beim Start selbst vor.

Mit den Startskripten wird nach einem neuen Build das Startabbild einmalig neu angelegt; der erste
Start dauert dann wieder etwa eine Minute.

Nutzt du die YouTube-Zusammenfassungen, aktualisiere auch **yt-dlp** alle paar Wochen
(`winget upgrade yt-dlp.yt-dlp`, `brew upgrade yt-dlp` oder `pip install -U yt-dlp`). YouTube ändert
seine Seiten regelmäßig, und neue Versionen von yt-dlp ziehen diese Änderungen nach.

---

## 16. Häufige Fragen und Probleme

**Die Seite http://127.0.0.1:8080 lässt sich nicht öffnen.**
Läuft der Reader noch? Im Terminal muss `Started ReaderApplication` stehen und kein Fehler danach. Ist
der Port belegt, meldet der Start „Port 8080 was already in use“; starte dann mit
`--server.port=9090` und öffne http://127.0.0.1:9090.

**„Anfrage von fremder Herkunft abgelehnt“ beim Anlegen eines Abos oder bei anderen Änderungen.**
Der Reader läuft hinter einem Proxy und kennt die Adresse nicht, unter der du ihn aufrufst. Starte ihn
mit `--reader.allowed-origins=https://deine-adresse`, siehe
[Auf einem eigenen Server betreiben](#auf-einem-eigenen-server-betreiben).

**Meine Abos und Artikel sind weg.**
Wahrscheinlich hast du den Reader aus einem anderen Ordner gestartet und er hat dort einen neuen,
leeren `data`-Ordner angelegt. Starte ihn aus dem ursprünglichen Ordner oder gib den Datenordner mit
`--reader.data-dir=…` an.

**Ein Abo zeigt ein Warnsymbol.**
Der letzte Abruf ist fehlgeschlagen; der Tooltip nennt den Grund. Häufige Ursachen: Die Website ist
vorübergehend nicht erreichbar (erledigt sich von selbst), der Feed ist umgezogen (Abo abbestellen und
mit der neuen Adresse neu anlegen) oder die Seite weist unbekannte Programme ab (in den
Feed-Einstellungen einen **eigenen User-Agent** eintragen).

**Artikel zeigen nur einen Satz.**
Der Feed liefert nur einen Anriss. Schalte in den Feed-Einstellungen **„Volltext laden“** ein und
wende es mit **„Auf vorhandene anwenden“** auch auf die vorhandenen Artikel an.

**Ein Artikel ist verschwunden.**
Prüfe, ob eine Regel ihn ausgeblendet hat (Augen-Symbol über der Liste), ob der Filter „Ungelesen“
aktiv ist (oben auf **„Alle“** umschalten) oder ob die Aufbewahrung ihn gelöscht hat. Gelöscht werden
nur gelesene Artikel ohne Stern und ohne Speicherordner; setze bei wichtigen Artikeln also einen Stern.

**Gelöschte Artikel tauchen nicht wieder auf, obwohl sie noch im Feed stehen.**
Das ist Absicht: Sonst würden alte Einträge nach dem Aufräumen als neu und ungelesen zurückkommen.

**Es kommen keine Push-Nachrichten.**
Sende in den Einstellungen eine Testnachricht. Kommt sie nicht an, stimmt Topic oder Server in der
ntfy-App nicht mit den Einstellungen überein. Kommt sie an, prüfe die Ruhezeit und ob die Regel
eingeschaltet ist und mit „Testen“ Treffer findet.

**Die KI-Knöpfe sind ausgegraut.**
Fahre mit der Maus über den Knopf; der Tooltip nennt den Grund, etwa „Tageslimit erreicht“, ein
abgelehnter Schlüssel oder ein nicht erreichbarer Server. Nach einem Netzwerkfehler sind die Knöpfe
zwei Minuten lang gesperrt; Speichern der KI-Einstellungen hebt das sofort auf.

**„Neustart erforderlich“ in den KI-Einstellungen.**
Du hast die Dimension des Embedding-Modells geändert. Diese Änderung wird erst nach einem Neustart
wirksam; danach berechnet der Reader die Vektoren im Hintergrund neu.

**„Wichtig für dich“ lässt sich nicht auswählen.**
Es sind noch nicht genug Signale gesammelt, oder es wurde noch nicht trainiert. Der Grund steht unter
der ausgegrauten Option. Lies eine Weile in der **kompakten** Ansicht (dort zählen Aufklappen und
Überscrollen) und klicke danach in den KI-Einstellungen auf **„Jetzt trainieren“**.

**YouTube-Videos werden nicht zusammengefasst.**
Steht unter dem Schalter in den KI-Einstellungen „yt-dlp wurde nicht gefunden“, findet der Reader das
Programm nicht: Starte ihn aus einem neuen Terminal oder gib den Pfad mit
`--reader.video.yt-dlp-command=…` an (siehe [YouTube-Videos zusammenfassen](#youtube-videos-zusammenfassen)).
Sonst prüfe, ob das Video älter als drei Tage ist; dann gibt es nur den Knopf **„Video
zusammenfassen“**. Steht am Video eine Fehlermeldung, hilft oft ein Update von yt-dlp.

**Ein YouTube-Abo zeigt keine älteren Videos.**
YouTube liefert im Feed nur die 15 neuesten Videos. Ältere Videos eines Kanals kann kein Feed-Reader
nachladen.

**Kann ich den Reader vom Handy oder einem anderen Rechner aus nutzen?**
Nicht direkt: Der Reader hat keine Anmeldung und lauscht deshalb nur auf diesem Rechner. Wer
`--server.address=0.0.0.0` setzt, macht alle Abos, Artikel und Einstellungen **ohne Schutz** im Netz
zugänglich. Das ist nicht empfohlen.
