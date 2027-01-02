# Benachrichtigungen (ntfy)

[← Übersicht](index.md)

## Zweck

Regeln mit der Aktion **„Benachrichtigung senden"** schicken eine Push-Nachricht an einen [ntfy](https://ntfy.sh/)-Server. Die ntfy-App auf dem Smartphone zeigt sie an, wenn sie dasselbe **Topic** abonniert. So wirst du z. B. bei wichtigen Treffern aus deinem Feed sofort informiert.

> Die grundlegenden ntfy-Einstellungen nimmst du in den **Einstellungen** vor (Karte „Benachrichtigungen (ntfy)", erreichbar unter `/settings#benachrichtigungen`). Welche Artikel eine Benachrichtigung auslösen, legst du in [Regeln](regeln.md) fest.

![Karte „Benachrichtigungen (ntfy)"](images/18-einstellungen-benachrichtigungen.jpeg)

## Einrichtung

1. Öffne die **Einstellungen** (Menü ⋮ → „Einstellungen") und scrolle zur Karte **„Benachrichtigungen (ntfy)"**.
2. **Server-URL:** Standard ist `https://ntfy.sh`. Für einen eigenen Server dessen URL eintragen.
3. **Topic:** Ein Topic eingeben oder über das Würfel-Symbol (**„Zufälliges Topic vorschlagen"**) ein zufälliges erzeugen lassen.
   > **Wichtig (Hinweis der App):** „Auf ntfy.sh kann jeder ein Topic lesen, der seinen Namen kennt. Nimm ein zufälliges Topic, ein Zugangstoken oder einen eigenen Server."
4. **Optional – Zugangsschutz:**
   - **Zugangstoken** oder
   - **Benutzername** + **Passwort**.
   - Bereits gespeicherte Werte werden mit *„gespeichert"* angezeigt; *„Leer lassen = unverändert"*. Mit den Häkchen **„Token entfernen"** / **„Passwort entfernen"** löscht du sie.
5. **Standard-Priorität:** 1–5 (Standard 3).
6. **Optional – Adresse der App für Klick-Links** (z. B. `http://mein-rechner:8080`). Erscheint die Adresse, kannst du wählen:
   - „Klick öffnet das Original" oder
   - „Klick öffnet den Artikel in der App".
   Ohne Adresse öffnet ein Klick auf die Nachricht den Originalartikel.
7. **Optional – Ruhezeit** (Schalter ist standardmäßig **aus**; Zeiten von/bis, Standard 22:00–07:00):
   > „Nachrichten in der Ruhezeit kommen gesammelt am Ende, außer mit Priorität 5."
8. Klicke **„Speichern"**. Die Bestätigung lautet: *„Benachrichtigungen gespeichert"*.

## Testen

- Klick auf **„Testnachricht senden"** (erst aktiv, sobald ein Topic gespeichert ist).
- Das Ergebnis-Banner zeigt grün **„Gesendet."** oder rot **„Fehlgeschlagen."** inklusive HTTP-Status und Server-Antwort.

## Abo-spezifische Benachrichtigungen

Über das Kontextmenü eines Abos → **„Bei neuen Artikeln benachrichtigen"** schaltest du Benachrichtigungen für ein einzelnes Abo ein oder aus (Häkchen). Bestätigung: *„Benachrichtigung für „⟨Abo⟩" eingeschaltet/ausgeschaltet"*. Intern legt die App dafür eine **Regel ohne Bedingung** mit der Aktion „Benachrichtigung senden" für dieses Abo an (Name „Neue Artikel: ⟨Abo⟩"; Quelle: `RuleService.java`). Siehe auch [Regeln](regeln.md) und [Abos verwalten](abo-verwalten.md).

## Mögliche Fehlermeldungen

- **Test „Fehlgeschlagen."**: Server nicht erreichbar oder Topic/Zugangsdaten falsch; das Banner zeigt HTTP-Status und Antworttext.
- **Ladefehler der Einstellungen:** Ein rotes Banner oben auf der Karte zeigt die Fehlermeldung vom Backend.

## Siehe auch

- [Regeln](regeln.md)
- [Einstellungen](einstellungen.md)
- [KI-Funktionen](ki-funktionen.md)