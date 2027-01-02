# Regeln

[← Übersicht](index.md)

## Zweck

Regeln prüfen **jeden neuen Artikel beim Abruf** und lösen automatisch Aktionen aus – z. B. Artikel markieren, speichern, ausblenden oder eine Benachrichtigung senden.

## Die Regel-Seite

Regeln verwaltest du auf der Seite **„Regeln"** (Route `/rules`). Zugriff über:

- **Einstellungen** → Karte „Regeln" → **„Regeln verwalten"**, oder
- direkt über die URL `/rules`.

Die Liste zeigt je Regel Name, Geltungsbereich, Bedingung und die Aktionen (als Symbole). Die **Reihenfolge lässt sich per Drag-and-drop** ändern – Regeln laufen von oben nach unten.

![Regel-Seite](images/10-regeln-seite.jpeg)

Pro Regel findest du:

- **Ein/Aus-Schalter** (Regel temporär deaktivieren),
- **Bearbeiten** (Stift-Symbol),
- **Weitere Aktionen** (⋮) mit **„Auf vorhandene anwenden …"** und **„Löschen"**.

Sind noch keine Regeln vorhanden, erscheint der Hinweis **„Noch keine Regeln."**

## Eine Regel anlegen

1. Klicke auf **„Neue Regel"**.
2. Im Dialog **„Regel bearbeiten"**:
   - **Name** vergeben.
   - **Geltungsbereich** wählen: „Alle Abos", ein **Ordner** oder ein einzelnes **Abo**.
   - **Bedingungen** festlegen: *Feld* + *Operator* + *Wert*; mehrere Bedingungen mit **und/oder** verknüpfen. Eine Bedingung kann auch **KI-basiert** sein (erfordert KI-Endpunkt).
   - **Aktionen** wählen: als gelesen markieren, Stern setzen, **in Ordner speichern**, ausblenden, **benachrichtigen** (ntfy; siehe [Benachrichtigungen](benachrichtigungen.md)).
   - Optional **„danach keine weiteren Regeln"** aktivieren (Regel-Stopp).
3. Speichern.

![Regel-Editor](images/11-regel-editor.jpeg)

## Auf vorhandene Artikel anwenden

Über **„Auf vorhandene anwenden …"** (Menü ⋮ einer Regel) wird die Regel auf bereits vorhandene Artikel angewendet. *Hinweis: dabei werden **keine** Benachrichtigungen ausgelöst (Drosselung).*

## Hinweise

- Regeln laufen **beim Abruf** neuer Artikel.
- **Benachrichtigungen** werden gedrosselt, damit nicht jede Regel eine Nachricht sendet. Die Grund-Einstellungen (Topic, Ruhezeit etc.) nimmst du in den **Einstellungen** vor (siehe [Benachrichtigungen](benachrichtigungen.md)).

## Mögliche Fehlermeldungen

- **Bedingungen sind optional:** Eine Regel **kann ohne Bedingungen** existieren – sie trifft dann **jeden** neuen Artikel im Geltungsbereich (Hinweis im Editor: „Ohne Bedingung trifft die Regel jeden neuen Artikel im Geltungsbereich.“). Der **Name** ist Pflicht; solange er leer ist, bleibt **„Speichern“** deaktiviert. Feld und Operator sind feste Auswahlen (kein Freitext), ein „ungültiger Operator“ kann daher nicht auftreten (Quelle: `RuleEditorDialog.vue`, `utils/rules.ts`).
- **KI-Bedingung:** Die Feld-Option **„KI-Bedingung“** wird nur angeboten, wenn die KI-Funktion eingeschaltet ist (Hauptschalter plus Umschalter „KI-Bedingungen in Regeln“) **oder** die Regel sie schon nutzt. Ist die Funktion eingeschaltet, aber nicht verfügbar (z. B. kein Endpunkt), nennt ein Banner den Grund; andernfalls steht dort „KI-Bedingungen sind in den KI-Einstellungen ausgeschaltet.“ (Quelle: `stores/ai.ts`, `RuleEditorDialog.vue`).

## Siehe auch

- [Benachrichtigungen](benachrichtigungen.md)
- [Artikel speichern](artikel-speichern.md)
- [KI-Funktionen](ki-funktionen.md)