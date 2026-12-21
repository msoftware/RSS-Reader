import { describe, expect, it } from 'vitest';
import { parseSseEvents } from '@/api/api';
import type { AskSource } from '@/api/types';
import { parseAnswer } from '@/utils/answer';
import { hasAiCondition, normalizeOperator } from '@/utils/rules';
import { speechChunks } from '@/utils/speech';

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
