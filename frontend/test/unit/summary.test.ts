import { describe, expect, it } from 'vitest';
import { parseSummary } from '@/utils/summary';

describe('parseSummary', () => {
  it('erkennt Aufzählungen und Fettdruck, ohne HTML zu erzeugen', () => {
    const blocks = parseSummary('- **Kernel 7.0** erschienen\n* Neue Treiber\n\n1. Rust <b>ok</b>');
    expect(blocks).toEqual([
      {
        bullet: true,
        parts: [
          { text: 'Kernel 7.0', bold: true },
          { text: ' erschienen', bold: false },
        ],
      },
      { bullet: true, parts: [{ text: 'Neue Treiber', bold: false }] },
      { bullet: true, parts: [{ text: 'Rust <b>ok</b>', bold: false }] },
    ]);
  });

  it('behält Absätze ohne Aufzählungszeichen und wächst beim Streamen mit', () => {
    expect(parseSummary('Kurz gesagt:')).toEqual([
      { bullet: false, parts: [{ text: 'Kurz gesagt:', bold: false }] },
    ]);
    expect(parseSummary('- Erster Pu')).toHaveLength(1);
    expect(parseSummary('')).toEqual([]);
  });
});
