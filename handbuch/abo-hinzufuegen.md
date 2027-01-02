# Abo hinzufügen

[← Übersicht](index.md)

## Zweck

Neue Abos zu RSS-/Atom-Feeds oder zu Websites (die keinen eigenen Feed haben) zu einem RSS Reader hinzufügen.

## Vorauszusetzen

- Die Anwendung ist gestartet (siehe [Erste Schritte](erste-schritte.md)).
- Du kennst die Feed-Adresse (RSS/Atom-URL) oder die Website-Adresse.

## Ein Feed-Abo anlegen

1. Klicke in der Seitenleiste auf **„Abo hinzufügen"**.
2. Gib im Dialog **„Abo hinzufügen"** die **Feed-Adresse** ein (z. B. `https://www.spiegel.de/schlagzeilen/tops/index.rss`).
3. Wähle optional einen **Feed-Ordner** zum Ablegen.
4. Bestätige. Die App prüft die Adresse und legt das Abo an.

![Dialog „Abo hinzufügen"](images/02-abo-hinzufuegen-dialog.jpeg)

## Besonderheiten

- **Mehrere Feeds je Website:** Findet die App auf der Seite mehrere Feeds (der Server antwortet mit HTTP 409), erscheint darunter die Auswahl **"Auf dieser Seite gibt es mehrere Feeds:"** mit Funkbuttons je Feed (Titel, Typ und URL). Der Bestätigungs-Button heißt dann **„Ausgewählten Feed abonnieren“**.

![Auswahl mehrerer gefundener Feeds im Dialog „Abo hinzufügen“: Hinweis „Auf dieser Seite gibt es mehrere Feeds:“, Funkbuttons je Feed und der Button „Ausgewählten Feed abonnieren“](images/27-mehrere-feed-kandidaten.jpeg)
- **YouTube:** Erscheint bei einer `youtube.com`- oder `youtu.be`-Adresse das Kontrollkästchen **„Shorts weglassen"** ein. Hinweis: „YouTube-Kanal, Playlist oder Video: Die App abonniert den Feed des Kanals bzw. der Playlist. Er enthält die 15 neuesten Videos."
- **Website ohne Feed:** Über die Quelle **„Webseite ohne Feed"** kannst du fast jede Website per **CSS-Selektoren** als Feed nachbilden:
  - Selektor für den **Eintrag** (Artikel-Container)
  - Selektoren für **Titel**, **Link**, **Datum**, **Datumsformat**, **Zusammenfassung** und **Bild**
  - Eine **„Vorschau"** zeigt, wie die erkannten Einträge aussehen.

  Die Maske enthält folgende Felder (Pflichtfelder mit \*): **„Eintrag (Selektor für jeden Artikel) \*"** (z. B. `article.teaser`), **„Titel \*"**, **„Link \*"** (Attribut `href`), sowie optional **Datum**, **Datumsformat**, **Zusammenfassung** und **Bild** (Attribut `src`). Mit **„Vorschau"** lädst du die ersten zehn erkannten Einträge zur Prüfung, bevor du speicherst.

## Mögliche Fehlermeldungen

- **Ungültige oder nicht erreichbare Adresse:** Unter dem Adressfeld erscheint eine präzise Meldung, z. B. „Bitte eine Adresse angeben.", „Nur Adressen mit http oder https werden unterstützt.", „Ungültige Adresse: …", „Kein gültiger RSS- oder Atom-Feed: …", „HTTP-Fehler 404 (nicht gefunden)", „Zeitüberschreitung nach … s" oder „Verbindung fehlgeschlagen: …". Vollständige Liste: [Fehlermeldungen](fehlermeldungen.md).

![Fehlermeldung „Bitte eine Adresse angeben.“ unter dem Adressfeld im Dialog „Abo hinzufügen“](images/24-abo-hinzufuegen-fehlermeldung.jpeg)
- **Duplikat:** „Dieser Feed ist bereits abonniert".

## Siehe auch

- [Erste Schritte](erste-schritte.md)
- [Abos verwalten](abo-verwalten.md)