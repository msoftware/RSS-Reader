# Erste Schritte

[← Übersicht](index.md)

## Zweck

So startest du den RSS Reader, verschaffst dir einen Überblick über die Oberfläche und legst dein erstes Abo an.

## Die Oberfläche im Überblick

Die Oberfläche besteht aus drei Bereichen:

- **Kopfzeile** (oben): App-Titel „RSS Reader" (Link zur Startseite), Suchfeld, Schaltflächen **„Frage stellen“** (nur wenn die KI-Funktion eingeschaltet ist) und **„Seite speichern“**, dazu **„Aktualisieren“**, die Ansichtsumschaltung (Erweitert/Kompakt), der Filter „Ungelesen/Alle“, **„Alle als gelesen markieren“** sowie das Menü (⋮) mit Ansicht, Frage stellen, Statistiken, Einstellungen, OPML-Import/-Export und Tastaturkürzeln.
- **Seitenleiste** (links): „Alle Artikel", „Mit Stern", „Gespeicherte Seiten", darunter die Speicherordner und die Abos (inkl. Feed-Ordner). Unten der Button **„Abo hinzufügen"**.
- **Hauptbereich** (Mitte): die Artikelliste der jeweiligen Ansicht.

![Startseite](images/01-startseite.jpeg)

Das Menü (⋮) in der Kopfzeile öffnet unter anderem Statistiken, Einstellungen, OPML-Import/-Export und Tastaturkürzel:

![Hauptmenü](images/14-hauptmenue.jpeg)

## Die Anwendung starten

1. **Voraussetzung:** Java 21 oder neuer (für die gebaute JAR-Datei).
2. **Start:** Führe das mitgelieferte Skript aus:
   ```
   powershell -File scripts/start.ps1
   ```
   Das Skript **baut nicht selbst**: Es erwartet die gebaute Datei `target/rss-reader.jar` (vorher `./mvnw.cmd package` ausführen). Beim ersten Start erzeugt es zusätzlich ein CDS-Archiv für einen schnelleren Start. Alle weiteren Argumente gehen an die Anwendung (Quelle: `scripts/start.ps1`).
3. **Im Browser öffnen:** Standardmäßig ist die App unter <http://localhost:8080> erreichbar.
4. **Abweichender Port:** Ist Port 8080 bereits belegt, übergib einen anderen Port, z. B.:
   ```
   powershell -File scripts/start.ps1 --server.port=8081
   ```
   (So wurde das Handbuch getestet, weil Port 8080 durch einen anderen Dienst belegt war.)
5. **Daten:** Die Datenbank (H2), der Suchindex und hochgeladene Dateien liegen im Ordner `data` im **aktuellen Verzeichnis** – beim Start aus dem Projektroot also `./data` (Quelle: `scripts/start.ps1`, `application.yml`).

## Dein erstes Abo anlegen

1. Klicke in der linken Seitenleiste unten auf **„Abo hinzufügen"**.
2. Im Dialog **„Abo hinzufügen"** gib die **Feed-Adresse** (RSS/Atom-URL) oder eine **Website-Adresse** ein.
3. Wähle optional einen **Feed-Ordner**, in dem das Abo abgelegt werden soll.
4. Bestätige mit der Schaltfläche zum Hinzufügen.
5. Die Anwendung ruft den Feed ab; das neue Abo erscheint in der Seitenleiste und seine Artikel in der Artikelliste.

![Dialog „Abo hinzufügen"](images/02-abo-hinzufuegen-dialog.jpeg)

Nach dem Anlegen ist das Abo (hier „DER SPIEGEL – Schlagzeilen – Tops") in der Seitenleiste sichtbar und wird abgerufen:

![Abo hinzugefügt](images/03-abo-hinzugefuegt.jpeg)

## Mögliche Fehlermeldungen

- **Ungültige Adresse / kein Feed:** Unter dem Adressfeld erscheint eine präzise Meldung, z. B. „Bitte eine Adresse angeben.", „Nur Adressen mit http oder https werden unterstützt.", „Ungültige Adresse: …", „Kein gültiger RSS- oder Atom-Feed: …" oder „HTTP-Fehler 404 (nicht gefunden)". Vollständige Liste: [Fehlermeldungen](fehlermeldungen.md).
- **Mehrfach-Feeds:** Findet die App mehrere Feeds auf der Seite (HTTP 409), wird darunter „Auf dieser Seite gibt es mehrere Feeds:" zur Auswahl angezeigt; der Bestätigungs-Button heißt dann „Ausgewählten Feed abonnieren".
- **Duplikat:** „Dieser Feed ist bereits abonniert".

## Siehe auch

- [Abo hinzufügen](abo-hinzufuegen.md)
- [Artikelliste](artikelliste.md)
- [Tastaturkürzel](tastaturkuerzel.md)