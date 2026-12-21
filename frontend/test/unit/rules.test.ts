import { describe, expect, it } from 'vitest';
import type { ArticleListItem } from '@/api/types';
import {
  FIELD_OPERATORS,
  describeActions,
  draftFromArticle,
  emptyDraft,
  normalizeOperator,
  randomTopic,
  titleWords,
} from '@/utils/rules';

function article(overrides: Partial<ArticleListItem> = {}): ArticleListItem {
  return {
    id: 1,
    feedId: 7,
    feedTitle: 'Heise',
    title: 'Release: Linux Kernel 7.0 bringt Rust-Treiber',
    link: 'https://example.org/1',
    author: 'Max Muster',
    summary: null,
    imageUrl: null,
    publishedAt: '2026-12-01T10:00:00Z',
    read: false,
    starred: false,
    hidden: false,
    readingTimeMinutes: 1,
    videoDurationSeconds: null,
    origin: 'FEED',
    fetchFailed: false,
    saveFolderIds: [],
    ...overrides,
  };
}

describe('Regel-Hilfsfunktionen', () => {
  it('kennt dieselben Operatoren je Feld wie das Backend', () => {
    expect(FIELD_OPERATORS.LINK).not.toContain('STARTS_WITH');
    expect(FIELD_OPERATORS.CATEGORY).toEqual(['EQUALS', 'CONTAINS']);
    expect(FIELD_OPERATORS.PUBLISHED).toEqual(['OLDER_THAN_DAYS']);
  });

  it('passt den Operator nach einem Feldwechsel an', () => {
    expect(normalizeOperator('TITLE', 'REGEX')).toBe('REGEX');
    expect(normalizeOperator('CATEGORY', 'REGEX')).toBe('EQUALS');
    expect(normalizeOperator('PUBLISHED', 'CONTAINS')).toBe('OLDER_THAN_DAYS');
  });

  it('schlägt Titelwörter ohne Füllwörter und Dubletten vor', () => {
    expect(titleWords('Release: Linux Kernel 7.0 bringt Rust-Treiber für den Kernel')).toEqual([
      'Release',
      'Linux',
      'Kernel',
      '7.0',
      'bringt',
      'Rust-Treiber',
    ]);
    expect(titleWords(null)).toEqual([]);
  });

  it('legt aus einem Artikel einen Entwurf für das Abo mit dem Autor an', () => {
    const draft = draftFromArticle(article());
    expect(draft.scopeType).toBe('FEED');
    expect(draft.scopeId).toBe(7);
    expect(draft.name).toBe('Regel für Heise');
    expect(draft.conditions).toEqual([
      { field: 'AUTHOR', operator: 'CONTAINS', value: 'Max Muster' },
    ]);

    const withoutAuthor = draftFromArticle(
      article({ author: null, feedId: null, feedTitle: null }),
    );
    expect(withoutAuthor.scopeType).toBe('ALL');
    expect(withoutAuthor.conditions).toEqual([]);
    expect(withoutAuthor.name).toBe('Neue Regel');
  });

  it('beschreibt Aktionen lesbar', () => {
    const text = describeActions(
      [
        { type: 'STAR', saveFolderId: null, priority: null },
        { type: 'SAVE', saveFolderId: 3, priority: null },
        { type: 'NOTIFY', saveFolderId: null, priority: 5 },
      ],
      (id) => (id === 3 ? 'Später' : '?'),
    );
    expect(text).toBe('Stern setzen, In „Später“ speichern, Benachrichtigung senden (Priorität 5)');
  });

  it('erzeugt zufällige Topics aus 24 Zeichen', () => {
    const topic = randomTopic();
    expect(topic).toMatch(/^[a-z0-9]{24}$/);
    expect(randomTopic()).not.toBe(topic);
    expect(randomTopic((n) => new Uint8Array(n))).toBe('a'.repeat(24));
  });

  it('startet mit einer leeren Bedingung und einer Aktion', () => {
    const draft = emptyDraft();
    expect(draft.conditions).toHaveLength(1);
    expect(draft.actions).toHaveLength(1);
    expect(draft.enabled).toBe(true);
  });
});
