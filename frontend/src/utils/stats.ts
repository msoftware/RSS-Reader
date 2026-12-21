import type { FeedStat, FeedStatus } from '@/api/types';

export interface StatFilter {
  /** Nur inaktive (seit 90 Tagen kein neuer Artikel) */
  inactive: boolean;
  /** Nur fehlerhafte */
  failing: boolean;
}

/**
 * FA-E.8.2: Beide Filter aus → alle Abos. Ein Filter an → nur diese. Beide an → inaktive oder
 * fehlerhafte, also alle Kandidaten zum Aufräumen.
 */
export function filterStats(rows: FeedStat[], filter: StatFilter): FeedStat[] {
  if (!filter.inactive && !filter.failing) {
    return rows;
  }
  return rows.filter(
    (row) =>
      (filter.inactive && row.status === 'INACTIVE') || (filter.failing && row.status === 'ERROR'),
  );
}

const STATUS_ORDER: Record<FeedStatus, number> = { OK: 0, INACTIVE: 1, ERROR: 2 };

/** Sortierung der Spalte „Status“: OK, inaktiv, fehlerhaft */
export function compareStatus(a: FeedStatus, b: FeedStatus): number {
  return STATUS_ORDER[a] - STATUS_ORDER[b];
}

/** Leere Werte (z. B. „Geöffnet“ ohne neue Artikel) stehen beim Sortieren immer unten. */
export function compareNullable(a: number | string | null, b: number | string | null): number {
  if (a === null && b === null) return 0;
  if (a === null) return 1;
  if (b === null) return -1;
  return a < b ? -1 : a > b ? 1 : 0;
}

export const STATUS_LABELS: Record<FeedStatus, string> = {
  OK: 'OK',
  INACTIVE: 'Inaktiv',
  ERROR: 'Fehlerhaft',
};
