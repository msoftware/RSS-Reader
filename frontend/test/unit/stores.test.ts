import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import type { ArticleListItem, Subscriptions } from '@/api/types';

const apiMock = vi.hoisted(() => ({
  subscriptions: vi.fn(),
  counts: vi.fn(),
  articles: vi.fn(),
  article: vi.fn(),
  search: vi.fn(),
  markRead: vi.fn(),
  markAllRead: vi.fn(),
  star: vi.fn(),
  setSaveFolders: vi.fn(),
  removeFromSaveFolder: vi.fn(),
  reportOpened: vi.fn(),
  refetchPage: vi.fn(),
  deletePage: vi.fn(),
  settings: vi.fn(),
  updateSettings: vi.fn(),
}));

vi.mock('@/api/api', () => ({
  api: apiMock,
  beaconMarkRead: vi.fn(() => true),
  beaconOpened: vi.fn(() => true),
}));

import { resetMarkReadQueue, useArticlesStore } from '@/stores/articles';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import { useSettingsStore, DEFAULT_SETTINGS } from '@/stores/settings';

function feed(id: number, folderId: number | null, unreadCount: number) {
  return {
    id,
    title: `Feed ${id}`,
    customTitle: null,
    feedUrl: `https://example.org/${id}.xml`,
    siteUrl: null,
    faviconUrl: null,
    folderId,
    position: id,
    unreadCount,
    lastError: null,
    errorCount: 0,
    lastFetchedAt: null,
    lastSuccessAt: null,
    notifyOnNew: false,
    sourceType: 'FEED' as const,
    paused: false,
  };
}

function subscriptions(): Subscriptions {
  return {
    totalUnread: 5,
    starredCount: 1,
    pagesUnread: 2,
    saveFolders: [{ id: 50, name: 'Später', position: 0, articleCount: 0 }],
    folders: [{ id: 10, name: 'Technik', position: 0, unreadCount: 3, feeds: [feed(1, 10, 3)] }],
    feeds: [feed(2, null, 2)],
  };
}

function item(id: number, feedId: number, read = false): ArticleListItem {
  return {
    id,
    feedId,
    feedTitle: `Feed ${feedId}`,
    title: `Artikel ${id}`,
    link: `https://example.org/a/${id}`,
    author: null,
    summary: 'Zusammenfassung',
    imageUrl: null,
    publishedAt: '2026-06-01T10:00:00Z',
    read,
    starred: false,
    hidden: false,
    readingTimeMinutes: 1,
    videoDurationSeconds: null,
    origin: 'FEED',
    fetchFailed: false,
    saveFolderIds: [],
  };
}

describe('Stores', () => {
  beforeEach(async () => {
    vi.useFakeTimers();
    setActivePinia(createPinia());
    Object.values(apiMock).forEach((fn) => fn.mockReset());
    apiMock.subscriptions.mockResolvedValue(subscriptions());
    apiMock.markRead.mockResolvedValue({ updated: 1 });
    apiMock.articles.mockResolvedValue({
      items: [item(100, 1), item(101, 1), item(102, 2)],
      nextCursor: 'c1',
    });
    await useSubscriptionsStore().load();
  });

  afterEach(() => {
    resetMarkReadQueue();
    vi.useRealTimers();
  });

  it('lädt eine Ansicht mit Filter und Cursor', async () => {
    const store = useArticlesStore();
    await store.loadView({ kind: 'feed', id: 1 }, { unreadOnly: true, sort: 'newest' });

    expect(apiMock.articles).toHaveBeenCalledWith(
      expect.objectContaining({
        feedId: 1,
        unreadOnly: true,
        sort: 'newest',
        cursor: null,
        size: 50,
      }),
    );
    expect(store.items).toHaveLength(3);
    expect(store.hasMore).toBe(true);

    apiMock.articles.mockResolvedValue({ items: [item(103, 1)], nextCursor: null });
    await store.loadMore();
    expect(apiMock.articles).toHaveBeenLastCalledWith(expect.objectContaining({ cursor: 'c1' }));
    expect(store.items.map((a) => a.id)).toEqual([100, 101, 102, 103]);
    expect(store.hasMore).toBe(false);
  });

  it('markiert sofort lokal, passt Zähler an und sendet gebündelt', async () => {
    const store = useArticlesStore();
    const subs = useSubscriptionsStore();
    await store.loadView({ kind: 'all' }, { unreadOnly: true, sort: 'newest' });

    store.markRead(100);
    store.markRead(101);
    store.markRead(100);

    expect(store.find(100)?.read).toBe(true);
    expect(subs.feedById(1)?.unreadCount).toBe(1);
    expect(subs.folderById(10)?.unreadCount).toBe(1);
    expect(subs.totalUnread).toBe(3);
    // Gelesene Artikel bleiben in der Liste (FA-4.8)
    expect(store.items).toHaveLength(3);

    await vi.advanceTimersByTimeAsync(1000);
    expect(apiMock.markRead).toHaveBeenCalledTimes(1);
    expect(apiMock.markRead).toHaveBeenCalledWith([100, 101], true);
  });

  it('markiert die anderen Artikel einer gebündelten Meldung mit (FA-K.4)', async () => {
    const lead = item(100, 1);
    lead.cluster = {
      id: 7,
      leadId: 100,
      sources: [
        {
          id: 200,
          feedId: 2,
          feedTitle: 'Feed 2',
          title: 'Dublette',
          link: null,
          read: false,
          publishedAt: lead.publishedAt,
        },
        {
          id: 101,
          feedId: 1,
          feedTitle: 'Feed 1',
          title: 'Auch hier',
          link: null,
          read: false,
          publishedAt: lead.publishedAt,
        },
      ],
    };
    apiMock.articles.mockResolvedValue({ items: [lead, item(101, 1)], nextCursor: null });
    const store = useArticlesStore();
    const subs = useSubscriptionsStore();
    await store.loadView({ kind: 'all' }, { unreadOnly: true, sort: 'newest' });

    store.markRead(100);
    expect(store.find(101)?.read).toBe(true);
    expect(subs.feedById(1)?.unreadCount).toBe(1);
    expect(subs.feedById(2)?.unreadCount).toBe(1);
    expect(subs.totalUnread).toBe(2);
    // Erneutes Lesen zählt nichts doppelt
    store.markRead(101);
    store.markRead(100);
    expect(subs.totalUnread).toBe(2);

    await vi.advanceTimersByTimeAsync(1000);
    expect(apiMock.markRead).toHaveBeenCalledTimes(1);
    expect([...(apiMock.markRead.mock.calls[0]?.[0] as number[])].sort()).toEqual([100, 101, 200]);
  });

  it('sucht auf Wunsch auch nach Bedeutung (FA-K.5)', async () => {
    apiMock.search.mockResolvedValue({
      items: [],
      total: 0,
      page: 0,
      size: 50,
      hasMore: false,
      mode: 'hybrid',
    });
    await useArticlesStore().loadView(
      { kind: 'search', q: 'Feuerberg', sort: 'relevance', semantic: true },
      { unreadOnly: true, sort: 'newest' },
    );
    expect(apiMock.search).toHaveBeenCalledWith(
      expect.objectContaining({ q: 'Feuerberg', mode: 'hybrid' }),
    );
  });

  it('ändert die Zähler nicht für ausgeblendete Artikel und fragt sie nur auf Wunsch ab', async () => {
    const store = useArticlesStore();
    const subs = useSubscriptionsStore();
    apiMock.articles.mockResolvedValue({
      items: [{ ...item(100, 1), hidden: true }, item(101, 1)],
      nextCursor: null,
    });
    await store.loadView(
      { kind: 'all' },
      { unreadOnly: true, sort: 'newest', includeHidden: true },
    );
    expect(apiMock.articles).toHaveBeenLastCalledWith(
      expect.objectContaining({ includeHidden: true }),
    );

    store.markRead(100);
    expect(store.find(100)?.read).toBe(true);
    expect(subs.totalUnread).toBe(5);
    store.markRead(101);
    expect(subs.totalUnread).toBe(4);

    await store.loadView({ kind: 'all' }, { unreadOnly: true, sort: 'newest' });
    expect(apiMock.articles).toHaveBeenLastCalledWith(
      expect.not.objectContaining({ includeHidden: expect.anything() }),
    );
  });

  it('nimmt als ungelesen markierte Artikel vom automatischen Markieren aus', async () => {
    const store = useArticlesStore();
    await store.loadView({ kind: 'all' }, { unreadOnly: true, sort: 'newest' });

    store.markRead(100);
    await vi.advanceTimersByTimeAsync(1000);
    await store.markUnread(100);

    expect(store.find(100)?.read).toBe(false);
    expect(apiMock.markRead).toHaveBeenLastCalledWith([100], false);
    expect(store.shouldSkipAutoRead(100)).toBe(true);
    expect(store.shouldSkipAutoRead(101)).toBe(false);
    expect(useSubscriptionsStore().totalUnread).toBe(5);
  });

  it('meldet aufgeklappte und im Original geöffnete Artikel gebündelt und nur einmal', async () => {
    const store = useArticlesStore();
    await store.loadView({ kind: 'all' }, { unreadOnly: true, sort: 'newest' });
    apiMock.article.mockResolvedValue({ ...item(100, 1), content: null, starredAt: null });
    apiMock.reportOpened.mockResolvedValue({ updated: 2 });

    await store.open(100);
    store.close();
    await store.open(100);
    store.openedOriginal(101);

    expect(store.find(101)?.read).toBe(true);
    await vi.advanceTimersByTimeAsync(1000);
    expect(apiMock.reportOpened).toHaveBeenCalledTimes(1);
    expect(apiMock.reportOpened).toHaveBeenCalledWith([100, 101]);
  });

  it('zeigt gespeicherte Seiten und zählt sie getrennt', async () => {
    const store = useArticlesStore();
    const subs = useSubscriptionsStore();
    const page = { ...item(200, 0), feedId: null, origin: 'PAGE' as const, saveFolderIds: [50] };
    apiMock.articles.mockResolvedValue({ items: [page], nextCursor: null });
    await store.loadView({ kind: 'pages' }, { unreadOnly: true, sort: 'newest' });
    expect(apiMock.articles).toHaveBeenLastCalledWith(expect.objectContaining({ origin: 'PAGE' }));

    store.markRead(200);
    expect(subs.pagesUnread).toBe(1);
    expect(subs.totalUnread).toBe(5);
    await store.markUnread(200);
    expect(subs.pagesUnread).toBe(2);

    apiMock.refetchPage.mockResolvedValue({
      ...page,
      title: 'Neu geladen',
      read: true,
      content: '<p>Text</p>',
      starredAt: null,
    });
    const refetched = await store.refetchPage(200);
    expect(refetched.title).toBe('Neu geladen');
    // Lokaler Lesestatus hat Vorrang
    expect(store.find(200)?.read).toBe(false);

    apiMock.deletePage.mockResolvedValue(undefined);
    await store.deletePage(200);
    expect(store.items).toHaveLength(0);
    expect(subs.pagesUnread).toBe(1);
    expect(subs.saveFolderById(50)?.articleCount).toBe(0);
  });

  it('setzt den Stern zurück, wenn das Backend ablehnt', async () => {
    const store = useArticlesStore();
    await store.loadView({ kind: 'all' }, { unreadOnly: true, sort: 'newest' });
    apiMock.star.mockRejectedValue(new Error('Fehler'));

    await store.toggleStar(100);

    expect(store.find(100)?.starred).toBe(false);
    expect(useSubscriptionsStore().starredCount).toBe(1);
    expect(store.errorMessage).toBe('Fehler');
  });

  it('öffnen markiert als gelesen und lädt den Inhalt', async () => {
    const store = useArticlesStore();
    await store.loadView({ kind: 'all' }, { unreadOnly: true, sort: 'newest' });
    apiMock.article.mockResolvedValue({ ...item(101, 1), content: '<p>Text</p>', starredAt: null });

    await store.open(101);

    expect(store.openId).toBe(101);
    expect(store.selectedId).toBe(101);
    expect(store.find(101)?.read).toBe(true);
    expect(store.details[101]?.content).toBe('<p>Text</p>');
    expect(store.details[101]?.read).toBe(true);
  });

  it('markiert alles mit dem Ladezeitpunkt als Grenze', async () => {
    const store = useArticlesStore();
    await store.loadView({ kind: 'folder', id: 10 }, { unreadOnly: true, sort: 'newest' });
    apiMock.markAllRead.mockResolvedValue({ updated: 3 });
    apiMock.counts.mockResolvedValue({
      total: 2,
      starred: 1,
      feeds: { '1': 0, '2': 2 },
      folders: { '10': 0 },
    });

    const updated = await store.markAllRead();

    expect(updated).toBe(3);
    expect(apiMock.markAllRead).toHaveBeenCalledWith({ feedFolderId: 10, before: store.loadedAt });
    expect(store.items.every((a) => a.read)).toBe(true);
    expect(useSubscriptionsStore().folderById(10)?.unreadCount).toBe(0);
  });

  it('aktualisiert Speicherordner und deren Zähler', async () => {
    const store = useArticlesStore();
    await store.loadView({ kind: 'all' }, { unreadOnly: true, sort: 'newest' });
    apiMock.setSaveFolders.mockResolvedValue([50]);

    await store.setSaveFolders(100, [50]);

    expect(store.find(100)?.saveFolderIds).toEqual([50]);
    expect(useSubscriptionsStore().saveFolderById(50)?.articleCount).toBe(1);
  });

  it('entfernt einen Artikel aus dem angezeigten Speicherordner', async () => {
    const store = useArticlesStore();
    const saved = { ...item(100, 1), saveFolderIds: [50] };
    apiMock.articles.mockResolvedValue({ items: [saved, item(101, 1)], nextCursor: null });
    useSubscriptionsStore().saveFolderById(50)!.articleCount = 2;
    await store.loadView({ kind: 'saved', id: 50 }, { unreadOnly: true, sort: 'newest' });
    apiMock.removeFromSaveFolder.mockResolvedValue(undefined);

    await store.removeFromSaveFolder(100, 50);

    expect(apiMock.removeFromSaveFolder).toHaveBeenCalledWith(50, 100);
    expect(store.items.map((a) => a.id)).toEqual([101]);
    expect(useSubscriptionsStore().saveFolderById(50)?.articleCount).toBe(1);
  });

  it('sucht mit Seitenzählung', async () => {
    const store = useArticlesStore();
    apiMock.search.mockResolvedValue({
      items: [item(100, 1)],
      total: 60,
      page: 0,
      size: 50,
      hasMore: true,
    });

    await store.loadView(
      { kind: 'search', q: 'linux', sort: 'relevance' },
      { unreadOnly: true, sort: 'newest' },
    );
    expect(store.isSearch).toBe(true);
    expect(store.searchTotal).toBe(60);
    expect(apiMock.search).toHaveBeenCalledWith(
      expect.objectContaining({ q: 'linux', page: 0, size: 50 }),
    );

    apiMock.search.mockResolvedValue({
      items: [item(101, 1)],
      total: 60,
      page: 1,
      size: 50,
      hasMore: false,
    });
    await store.loadMore();
    expect(apiMock.search).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1 }));
    expect(store.hasMore).toBe(false);
  });

  it('liefert die Reihenfolge der Seitenleiste für Shift+J/K', () => {
    const subs = useSubscriptionsStore();
    expect(subs.navOrder.map((e) => e.path)).toEqual([
      '/',
      '/starred',
      '/pages',
      '/saved/50',
      '/folder/10',
      '/feed/1',
      '/feed/2',
    ]);
  });

  it('speichert Einstellungen und setzt sie bei Fehlern zurück', async () => {
    const settings = useSettingsStore();
    apiMock.updateSettings.mockResolvedValue({ ...DEFAULT_SETTINGS, viewMode: 'compact' });
    await settings.update({ viewMode: 'compact' });
    expect(settings.settings.viewMode).toBe('compact');
    expect(apiMock.updateSettings).toHaveBeenCalledWith({ viewMode: 'compact' });

    apiMock.updateSettings.mockRejectedValue(new Error('Ungültig'));
    await expect(settings.update({ viewMode: 'expanded' })).rejects.toThrow('Ungültig');
    expect(settings.settings.viewMode).toBe('compact');
  });
});
