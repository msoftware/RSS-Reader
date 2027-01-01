# Erste Schritte

[← Übersicht](index.md)

## Zweck

So startest du den RSS Reader, verschaffst dir einen Überblick über die Oberfläche und legst dein erstes Abo an.

## Die Oberfläche im Überblick

Die Oberfläche besteht aus drei Bereichen:

- **Kopfzeile** (oben): App-Titel „RSS Reader" (Link zur Startseite), Suchfeld, Schaltflächen zum Aktualisieren und für die Ansichtsumschaltung, der Filter „Ungelesen/Alle" sowie das Menü (⋮) mit Statistiken, Einstellungen, OPML-Import/-Export und Tastaturkürzeln.
- **Seitenleiste** (links): „Alle Artikel", „Mit Stern", „Gespeicherte Seiten", darunter die Speicherordner und die Abos (inkl. Feed-Ordner). Unten der Button **„Abo hinzufügen"**.
- **Hauptbereich** (Mitte): die Artikelliste der jeweiligen Ansicht.

![Startseite](images/01-startseite.jpeg)

Das Menü (⋮) in der Kopfzeile öffnet Statistiken, Einstellungen, OPML-Import/-Export und Tastaturkürzel:

![Hauptmenü](images/14-hauptmenue.jpeg)

## Die Anwendung starten

1. **Voraussetzung:** Java 21 oder neuer (für die gebaute JAR-Datei).
2. **Start:** Führe das mitgelieferte Skript aus:
   ```
   powershell -File scripts/start.ps1
   ```
   Das Skript baut Frontend und Backend und startet die Anwendung.
3. **Im Browser öffnen:** Standardmäßig ist die App unter <http://localhost:8080> erreichbar.
4. **Abweichender Port:** Ist Port 8080 bereits belegt, übergib einen anderen Port, z. B.:
   ```
   powershell -File scripts/start.ps1 --server.port=8081
   ```
   (So wurde das Handbuch getestet, weil Port 8080 durch einen anderen Dienst belegt war.)
5. **Daten:** Die Datenbank (H2) und hochgeladene Dateien liegen im Verzeichnis `./data` neben der Anwendung.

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

- **Ungültige Adresse / Feed nicht gefunden:** Wird die eingegebene URL nicht als Feed erkannt oder ist nicht erreichbar, zeigt das Backend eine Fehlermeldung. *TODO: genaue Wortlaut-Meldung im Browser verifizieren.*
- **Mehrfach-Feeds:** Bietet eine Website mehrere Feeds an, fragt die App zur Auswahl. *TODO: Dialog im Browser verifizieren.*

## Siehe auch

- [Abo hinzufügen](abo-hinzufuegen.md)
- [Artikelliste](artikelliste.md)
- [Tastaturkürzel](tastaturkuerzel.md)