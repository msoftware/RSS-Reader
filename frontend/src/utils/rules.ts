import type {
  ActionType,
  ArticleListItem,
  ConditionField,
  ConditionOperator,
  Rule,
  RuleAction,
  RuleDraft,
} from '@/api/types';

/** Felder mit erlaubten Operatoren, wie im Backend (FA-E.2.2). */
export const FIELD_OPERATORS: Record<ConditionField, ConditionOperator[]> = {
  TITLE: ['CONTAINS', 'NOT_CONTAINS', 'STARTS_WITH', 'REGEX'],
  CONTENT: ['CONTAINS', 'NOT_CONTAINS', 'STARTS_WITH', 'REGEX'],
  SUMMARY: ['CONTAINS', 'NOT_CONTAINS', 'STARTS_WITH', 'REGEX'],
  AUTHOR: ['CONTAINS', 'NOT_CONTAINS', 'STARTS_WITH', 'REGEX'],
  LINK: ['CONTAINS', 'NOT_CONTAINS', 'REGEX'],
  CATEGORY: ['EQUALS', 'CONTAINS'],
  PUBLISHED: ['OLDER_THAN_DAYS'],
  READING_TIME: ['LONGER_THAN_MINUTES'],
  AI: ['MATCHES'],
};

export const FIELD_LABELS: Record<ConditionField, string> = {
  TITLE: 'Titel',
  CONTENT: 'Inhalt',
  SUMMARY: 'Zusammenfassung',
  AUTHOR: 'Autor',
  LINK: 'Link (URL)',
  CATEGORY: 'Kategorie',
  PUBLISHED: 'Veröffentlicht',
  READING_TIME: 'Lesezeit',
  AI: 'KI-Bedingung',
};

export const OPERATOR_LABELS: Record<ConditionOperator, string> = {
  CONTAINS: 'enthält',
  NOT_CONTAINS: 'enthält nicht',
  STARTS_WITH: 'beginnt mit',
  REGEX: 'regulärer Ausdruck',
  EQUALS: 'ist gleich',
  OLDER_THAN_DAYS: 'älter als (Tage)',
  LONGER_THAN_MINUTES: 'länger als (Minuten)',
  MATCHES: 'trifft zu',
};

export const ACTION_LABELS: Record<ActionType, string> = {
  MARK_READ: 'Als gelesen markieren',
  STAR: 'Stern setzen',
  SAVE: 'In Speicherordner speichern',
  HIDE: 'Ausblenden',
  NOTIFY: 'Benachrichtigung senden',
};

export const ACTION_ICONS: Record<ActionType, string> = {
  MARK_READ: 'done',
  STAR: 'star',
  SAVE: 'bookmark',
  HIDE: 'visibility_off',
  NOTIFY: 'notifications',
};

export function operatorsFor(field: ConditionField): ConditionOperator[] {
  return FIELD_OPERATORS[field];
}

/** Passt den Operator an, wenn er nach einem Feldwechsel nicht mehr erlaubt ist. */
export function normalizeOperator(
  field: ConditionField,
  operator: ConditionOperator,
): ConditionOperator {
  const allowed = operatorsFor(field);
  return allowed.includes(operator) ? operator : (allowed[0] as ConditionOperator);
}

/** Regel mit KI-Bedingung (FA-E.2.8): kostet Anfragen beim Anbieter. */
export function hasAiCondition(rule: Pick<RuleDraft, 'conditions'>): boolean {
  return rule.conditions.some((c) => c.field === 'AI');
}

export function emptyDraft(): RuleDraft {
  return {
    name: '',
    enabled: true,
    scopeType: 'ALL',
    scopeId: null,
    matchMode: 'ALL',
    stopProcessing: false,
    conditions: [{ field: 'TITLE', operator: 'CONTAINS', value: '' }],
    actions: [{ type: 'STAR', saveFolderId: null, priority: null }],
  };
}

export function draftFromRule(rule: Rule): RuleDraft {
  return {
    name: rule.name,
    enabled: rule.enabled,
    scopeType: rule.scopeType,
    scopeId: rule.scopeId,
    matchMode: rule.matchMode,
    stopProcessing: rule.stopProcessing,
    conditions: rule.conditions.map((c) => ({ ...c })),
    actions: rule.actions.map((a) => ({ ...a })),
  };
}

const STOP_WORDS = new Set([
  'der',
  'die',
  'das',
  'und',
  'oder',
  'ein',
  'eine',
  'einen',
  'mit',
  'für',
  'von',
  'im',
  'in',
  'am',
  'an',
  'auf',
  'aus',
  'zu',
  'zum',
  'zur',
  'ist',
  'sind',
  'wie',
  'was',
  'den',
  'dem',
  'des',
  'bei',
  'nach',
  'über',
  'the',
  'a',
  'an',
  'and',
  'or',
  'of',
  'for',
  'to',
  'in',
  'on',
  'with',
  'is',
  'are',
  'how',
  'what',
]);

/** Wörter aus dem Titel als Vorschläge für Bedingungen (FA-E.2.7). */
export function titleWords(title: string | null): string[] {
  if (!title) {
    return [];
  }
  const words: string[] = [];
  for (const raw of title.split(/[\s,;:!?„“"'()[\]–—|/]+/)) {
    const word = raw.replace(/^[.-]+|[.-]+$/g, '');
    if (word.length < 3 || STOP_WORDS.has(word.toLowerCase())) {
      continue;
    }
    if (!words.some((w) => w.toLowerCase() === word.toLowerCase())) {
      words.push(word);
    }
  }
  return words.slice(0, 12);
}

/** „Regel erstellen“ aus einem Artikel: Abo als Geltungsbereich, Autor als Bedingung (FA-E.2.7). */
export function draftFromArticle(article: ArticleListItem): RuleDraft {
  const draft = emptyDraft();
  draft.name = article.feedTitle ? `Regel für ${article.feedTitle}`.slice(0, 100) : 'Neue Regel';
  if (article.feedId !== null) {
    draft.scopeType = 'FEED';
    draft.scopeId = article.feedId;
  }
  draft.conditions = article.author
    ? [{ field: 'AUTHOR', operator: 'CONTAINS', value: article.author }]
    : [];
  return draft;
}

/** Kurze Beschreibung der Aktionen für die Regel-Liste. */
export function describeActions(
  actions: RuleAction[],
  saveFolderName: (id: number) => string,
): string {
  return actions
    .map((a) => {
      if (a.type === 'SAVE' && a.saveFolderId !== null) {
        return `In „${saveFolderName(a.saveFolderId)}“ speichern`;
      }
      if (a.type === 'NOTIFY' && a.priority !== null) {
        return `${ACTION_LABELS.NOTIFY} (Priorität ${a.priority})`;
      }
      return ACTION_LABELS[a.type];
    })
    .join(', ');
}

/** Zufälliges Topic aus 24 Zeichen für ntfy (FA-E.3.3). */
export function randomTopic(random: (n: number) => Uint8Array = defaultRandom): string {
  const alphabet = 'abcdefghijklmnopqrstuvwxyz0123456789';
  return Array.from(random(24), (b) => alphabet[b % alphabet.length]).join('');
}

function defaultRandom(n: number): Uint8Array {
  return crypto.getRandomValues(new Uint8Array(n));
}
