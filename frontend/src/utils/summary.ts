/** Ein Stück Text, fett oder normal. */
export interface TextPart {
  text: string;
  bold: boolean;
}

/** Ein Block der Zusammenfassung: Aufzählungspunkt oder Absatz. */
export interface SummaryBlock {
  bullet: boolean;
  parts: TextPart[];
}

const BULLET = /^\s*(?:[-*•–]|\d+[.)])\s+/;

/**
 * Zerlegt die Antwort des Modells in Blöcke. Gerendert wird nur Text (kein HTML): Aufzählungen und
 * **fett** sind die einzigen Auszeichnungen, die erhalten bleiben.
 */
export function parseSummary(text: string): SummaryBlock[] {
  return text
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((line) => line.length > 0)
    .map((line) => {
      const bullet = BULLET.test(line);
      return { bullet, parts: boldParts(bullet ? line.replace(BULLET, '') : line) };
    });
}

function boldParts(line: string): TextPart[] {
  const parts: TextPart[] = [];
  const pattern = /\*\*(.+?)\*\*/g;
  let last = 0;
  for (const match of line.matchAll(pattern)) {
    const index = match.index;
    if (index > last) {
      parts.push({ text: line.slice(last, index), bold: false });
    }
    parts.push({ text: match[1] ?? '', bold: true });
    last = index + match[0].length;
  }
  if (last < line.length) {
    parts.push({ text: line.slice(last), bold: false });
  }
  return parts;
}
