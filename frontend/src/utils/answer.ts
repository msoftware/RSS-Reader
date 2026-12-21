import type { AskSource } from '@/api/types';
import { parseSummary, type SummaryBlock } from './summary';

/** Ein Stück Antworttext: Text, fett oder Verweis auf eine Quelle wie [2] (FA-K.10). */
export type AnswerPart =
  | { kind: 'text'; text: string; bold: boolean }
  | { kind: 'cite'; number: number; source: AskSource };

export interface AnswerBlock {
  bullet: boolean;
  parts: AnswerPart[];
}

const CITATION = /\[(\d{1,2})\]/g;

/**
 * Zerlegt eine Antwort in Absätze und Listenpunkte; [n] wird zum Verweis, wenn es Quelle n gibt.
 * Markdown wird wie bei der Zusammenfassung ohne HTML dargestellt.
 */
export function parseAnswer(text: string, sources: AskSource[]): AnswerBlock[] {
  const byNumber = new Map(sources.map((s) => [s.number, s]));
  return parseSummary(text).map((block: SummaryBlock) => ({
    bullet: block.bullet,
    parts: block.parts.flatMap((part) => {
      const out: AnswerPart[] = [];
      let last = 0;
      for (const match of part.text.matchAll(CITATION)) {
        const source = byNumber.get(Number(match[1]));
        if (!source) {
          continue;
        }
        if (match.index > last) {
          out.push({ kind: 'text', text: part.text.slice(last, match.index), bold: part.bold });
        }
        out.push({ kind: 'cite', number: source.number, source });
        last = match.index + match[0].length;
      }
      if (last < part.text.length) {
        out.push({ kind: 'text', text: part.text.slice(last), bold: part.bold });
      }
      return out;
    }),
  }));
}
