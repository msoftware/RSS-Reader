import { describe, expect, it } from 'vitest';
import { parseSseEvents } from '@/api/api';
import type { AskSource } from '@/api/types';
import { parseAnswer } from '@/utils/answer';
import { hasAiCondition, normalizeOperator } from '@/utils/rules';
import { speechChunks } from '@/utils/speech';
import { safeHtml, splitTranslation } from '@/utils/translation';

const source = (number: number, id: number): AskSource => ({
  number,
  id,
  feedId: 1,
  feedTitle: 'A',
  title: `Artikel ${id}`,
  link: null,
  publishedAt: '2026-12-01T10:00:00Z',
});

describe('Antworten mit Quellen (FA-K.10)', () => {
  it('macht aus [n] Verweise, wenn es die Quelle gibt', () => {
    const blocks = parseAnswer('Der Vulkan ist aktiv [1], sagt **die Behörde** [2][7].', [
      source(1, 10),
      source(2, 20),
    ]);
    expect(blocks).toHaveLength(1);
    const parts = blocks[0]?.parts ?? [];
    expect(
      parts.filter((p) => p.kind === 'cite').map((p) => p.kind === 'cite' && p.source.id),
    ).toEqual([10, 20]);
    expect(parts.some((p) => p.kind === 'text' && p.text.includes('[7]'))).toBe(true);
    expect(parts.some((p) => p.kind === 'text' && p.bold && p.text === 'die Behörde')).toBe(true);
  });
});

describe('SSE über fetch', () => {
  it('trennt vollständige Ereignisse und behält den Rest', () => {
    const { events, rest } = parseSseEvents(
      'event:sources\ndata:[{"id":1}]\n\nevent:delta\r\ndata:{"text":"a"}\r\n\r\nevent:done\ndata:{"an',
    );
    expect(events).toEqual([
      { event: 'sources', data: '[{"id":1}]' },
      { event: 'delta', data: '{"text":"a"}' },
    ]);
    expect(rest).toBe('event:done\ndata:{"an');
  });
});

describe('Vorlesen (FA-K.13)', () => {
  it('teilt an Satzgrenzen und begrenzt die Länge', () => {
    expect(speechChunks('Erster Satz. Zweiter Satz!\nDritter?', 30)).toEqual([
      'Erster Satz. Zweiter Satz!',
      'Dritter?',
    ]);
    const long = 'Wort '.repeat(100).trim() + '.';
    const chunks = speechChunks(long, 50);
    expect(chunks.every((c) => c.length <= 50)).toBe(true);
    expect(chunks.join(' ')).toBe(long);
    expect(speechChunks('  \n ')).toEqual([]);
  });
});

describe('KI-Bedingung (FA-E.2.8)', () => {
  it('hat nur den Operator „trifft zu“', () => {
    expect(normalizeOperator('AI', 'CONTAINS')).toBe('MATCHES');
    expect(
      hasAiCondition({ conditions: [{ field: 'AI', operator: 'MATCHES', value: 'Werbung' }] }),
    ).toBe(true);
    expect(hasAiCondition({ conditions: [] })).toBe(false);
  });
});

describe('Übersetzung als HTML (FA-K.12)', () => {
  it('behält Tabellen, Listen und sichere Links', () => {
    const html = safeHtml(
      '<h2>Daten</h2><table><tr><th>Merkmal</th><td colspan="2">Wert</td></tr></table>' +
        '<ul><li>Eins</li></ul><a href="https://example.org/x">Link</a>',
    );
    expect(html).toContain('<h2>Daten</h2>');
    expect(html).toContain(
      '<table><tbody><tr><th>Merkmal</th><td colspan="2">Wert</td></tr></tbody></table>',
    );
    expect(html).toContain('<ul><li>Eins</li></ul>');
    expect(html).toContain(
      '<a href="https://example.org/x" target="_blank" rel="noopener noreferrer">Link</a>',
    );
  });

  it('entfernt Skripte, Ereignisse, Bilder und unsichere Links', () => {
    const html = safeHtml(
      '<p onclick="x()" style="color:red">Text<script>alert(1)</script></p>' +
        '<img src="x" onerror="alert(1)"><a href="javascript:alert(1)">böse</a><a href="#3">Platzhalter</a>' +
        '<div><span>innen</span></div><iframe src="https://evil.example"></iframe><td rowspan="x">z</td>',
    );
    expect(html).toBe('<p>Text</p><a>böse</a><a>Platzhalter</a>innenz');
  });

  it('übersteht halb gestreamtes HTML', () => {
    expect(safeHtml('<table><tr><td>Zelle')).toBe(
      '<table><tbody><tr><td>Zelle</td></tr></tbody></table>',
    );
  });

  it('trennt Titel und HTML, ältere Übersetzungen bleiben Absätze', () => {
    const html = splitTranslation('Neue Modelle\n\n<p>Absatz</p><ul><li>Punkt</li></ul>');
    expect(html).toEqual({
      title: 'Neue Modelle',
      html: '<p>Absatz</p><ul><li>Punkt</li></ul>',
      paragraphs: [],
    });
    const plain = splitTranslation('Titel\n\nErster Absatz.\n\nZweiter Absatz.');
    expect(plain).toEqual({
      title: 'Titel',
      html: '',
      paragraphs: ['Erster Absatz.', 'Zweiter Absatz.'],
    });
  });
});
