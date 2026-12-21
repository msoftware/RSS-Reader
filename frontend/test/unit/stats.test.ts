import { describe, expect, it } from 'vitest';
import type { FeedStat, FeedStatus } from '@/api/types';
import { compareNullable, compareStatus, filterStats } from '@/utils/stats';

function row(feedId: number, status: FeedStatus): FeedStat {
  return {
    feedId,
    title: `Feed ${feedId}`,
    folderId: null,
    folderName: null,
    paused: false,
    articlesPerWeek: 1,
    lastArticleAt: null,
    unread: 0,
    openedPercent: null,
    starredOrSaved: 0,
    status,
    errorSince: null,
    lastError: null,
  };
}

describe('Statistik-Hilfsfunktionen', () => {
  const rows = [row(1, 'OK'), row(2, 'INACTIVE'), row(3, 'ERROR')];

  it('filtert nach inaktiven und fehlerhaften Abos', () => {
    const ids = (r: FeedStat[]) => r.map((x) => x.feedId);
    expect(ids(filterStats(rows, { inactive: false, failing: false }))).toEqual([1, 2, 3]);
    expect(ids(filterStats(rows, { inactive: true, failing: false }))).toEqual([2]);
    expect(ids(filterStats(rows, { inactive: false, failing: true }))).toEqual([3]);
    expect(ids(filterStats(rows, { inactive: true, failing: true }))).toEqual([2, 3]);
  });

  it('sortiert Status und leere Werte', () => {
    expect(
      ['ERROR', 'OK', 'INACTIVE'].sort((a, b) => compareStatus(a as FeedStatus, b as FeedStatus)),
    ).toEqual(['OK', 'INACTIVE', 'ERROR']);
    expect([null, 5, 1].sort(compareNullable)).toEqual([1, 5, null]);
  });
});
