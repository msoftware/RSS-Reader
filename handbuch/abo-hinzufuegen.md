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

- **Mehrere Feeds je Website:** Bietet eine Website mehrere Feeds an, erscheint eine **Auswahl**, aus der du den passenden Feed auswählst. *TODO: Auswahldialog im Browser verifizieren.*
- **YouTube:** Für YouTube-Feeds kann **„Shorts weglassen"** aktiviert werden. *TODO: Option im Browser verifizieren.*
- **Website ohne Feed:** Über die Quelle **„Webseite ohne Feed"** kannst du fast jede Website per **CSS-Selektoren** als Feed nachbilden:
  - Selektor für den **Eintrag** (Artikel-Container)
  - Selektoren für **Titel**, **Link**, **Datum**, **Datumsformat**, **Zusammenfassung** und **Bild**
  - Eine **„Vorschau"** zeigt, wie die erkannten Einträge aussehen.

  *TODO: Selektor-Maske und Vorschau im Browser verifizieren.*

## Mögliche Fehlermeldungen

- **Adresse nicht erreichbar / kein Feed:** Die App kann die Adresse nicht als Feed laden und meldet einen Fehler. *TODO: genauen Wortlaut im Browser erfassen.*
- **Leere oder ungültige Eingabe:** Das Dialogfeld validiert die Eingabe. *TODO: Validierungstexte erfassen.*

## Siehe auch

- [Erste Schritte](erste-schritte.md)
- [Abos verwalten](abo-verwalten.md)