import { defineStore, acceptHMRUpdate } from 'pinia';
import { computed, ref } from 'vue';
import { api, beaconMarkRead, beaconOpened } from '@/api/api';
import type { Article, ArticleListItem, SortOrder } from '@/api/types';
import { createMarkReadQueue, type MarkReadQueue } from '@/composables/useMarkReadOnScroll';
import { useSubscriptionsStore } from './subscriptions';
import { useAiStore } from './ai';
import { useSettingsStore } from './settings';

export const PAGE_SIZE = 50;

/** Die aktuell angezeigte Liste, abgeleitet aus der Route (FA-3.3). */
export type ArticleView =
  | { kind: 'all' }
  | { kind: 'starred' }
  | { kind: 'pages' }
  | { kind: 'feed'; id: number }
  | { kind: 'folder'; id: number }
  | { kind: 'saved'; id: number }
  | {
      kind: 'search';
      q: string;
      sort: 'relevance' | 'newest';
      feedId?: number;
      feedFolderId?: number;
      unreadOnly?: boolean;
      starred?: boolean;
      /** Auch nach Bedeutung suchen (FA-K.5) */
      semantic?: boolean;
    };

export interface ListOptions {
  unreadOnly: boolean;
  sort: SortOrder;
  /** Auch von Regeln ausgeblendete Artikel zeigen (FA-E.2.3) */
  includeHidden?: boolean;
}

export function viewKey(view: ArticleView, options: ListOptions): string {
  return JSON.stringify({ view, options: view.kind === 'search' ? null : options });
}

let queue: MarkReadQueue | null = null;
/** Geöffnete Artikel für die Statistik (FA-E.8.3), gebündelt wie der Lesestatus */
let openedQueue: MarkReadQueue | null = null;
const reportedOpened = new Set<number>();

function flushOnLeave(flush: () => void) {
  if (typeof window !== 'undefined') {
    window.addEventListener('pagehide', flush);
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'hidden') {
        flush();
      }
    });
  }
}

export const useArticlesStore = defineStore('articles', () => {
  const subscriptions = useSubscriptionsStore();

  const view = ref<ArticleView | null>(null);
  const options = ref<ListOptions>({ unreadOnly: true, sort: 'newest' });
  const items = ref<ArticleListItem[]>([]);
  const nextCursor = ref<string | null>(null);
  const searchPage = ref(0);
  const searchTotal = ref(0);
  const hasMore = ref(false);
  const loading = ref(false);
  const loadingMore = ref(false);
  const loadError = ref<string | null>(null);
  /** Zeitpunkt des Ladens der Liste, für „Alle als gelesen markieren“ (FA-4.7) */
  const loadedAt = ref<string>(new Date().toISOString());
  const selectedId = ref<number | null>(null);
  const openId = ref<number | null>(null);
  const details = ref<Record<number, Article>>({});
  const errorMessage = ref<string | null>(null);
  let generation = 0;

  const isSearch = computed(() => view.value?.kind === 'search');
  const selected = computed(() => items.value.find((a) => a.id === selectedId.value) ?? null);

  function reportError(error: unknown) {
    errorMessage.value = error instanceof Error ? error.message : 'Unbekannter Fehler';
  }

  function markReadQueue(): MarkReadQueue {
    if (!queue) {
      queue = createMarkReadQueue({
        send: (ids) => api.markRead(ids, true),
        beacon: beaconMarkRead,
        onError: () => reportError(new Error('Der Lesestatus konnte nicht gespeichert werden.')),
      });
      flushOnLeave(() => queue?.flushWithBeacon());
    }
    return queue;
  }

  /** Meldet einen aufgeklappten oder im Original geöffneten Artikel, je Artikel einmal. */
  function reportOpened(id: number) {
    if (reportedOpened.has(id)) {
      return;
    }
    reportedOpened.add(id);
    if (!openedQueue) {
      // Fehler hier sind unkritisch: es fehlt nur ein Zähler in der Statistik
      openedQueue = createMarkReadQueue({ send: api.reportOpened, beacon: beaconOpened });
      flushOnLeave(() => openedQueue?.flushWithBeacon());
    }
    openedQueue.add(id);
  }

  /** „Original öffnen“: gilt als gelesen und als geöffnet. */
  function openedOriginal(id: number) {
    markRead(id);
    reportOpened(id);
    useAiStore().signal(id, 'OPEN_ORIGINAL');
  }

  /**
   * Nur überscrollt (FA-K.9): zählt als negatives Signal, aber nur in der kompakten Ansicht. In der
   * ausführlichen Ansicht liest man beim Scrollen mit.
   */
  function scrolledPast(id: number) {
    markRead(id);
    if (useSettingsStore().settings.viewMode === 'compact') {
      useAiStore().signal(id, 'SKIPPED');
    }
  }

  async function fetchPage(currentView: ArticleView, cursor: string | null, page: number) {
    if (currentView.kind === 'search') {
      const result = await api.search({
        q: currentView.q,
        sort: currentView.sort,
        page,
        size: PAGE_SIZE,
        ...(currentView.feedId ? { feedId: currentView.feedId } : {}),
        ...(currentView.feedFolderId ? { feedFolderId: currentView.feedFolderId } : {}),
        ...(currentView.unreadOnly ? { unreadOnly: true } : {}),
        ...(currentView.starred ? { starred: true } : {}),
        ...(currentView.semantic ? { mode: 'hybrid' as const } : {}),
      });
      return {
        items: result.items,
        nextCursor: null,
        hasMore: result.hasMore,
        total: result.total,
      };
    }
    const result = await api.articles({
      ...(currentView.kind === 'feed' ? { feedId: currentView.id } : {}),
      ...(currentView.kind === 'folder' ? { feedFolderId: currentView.id } : {}),
      ...(currentView.kind === 'saved' ? { saveFolderId: currentView.id } : {}),
      ...(currentView.kind === 'starred' ? { starred: true } : {}),
      ...(currentView.kind === 'pages' ? { origin: 'PAGE' as const } : {}),
      unreadOnly: options.value.unreadOnly,
      ...(options.value.includeHidden ? { includeHidden: true } : {}),
      sort: options.value.sort,
      cursor,
      size: PAGE_SIZE,
    });
    return {
      items: result.items,
      nextCursor: result.nextCursor,
      hasMore: result.nextCursor !== null,
      total: 0,
    };
  }

  /** Lädt eine Ansicht neu: gelesene Artikel verschwinden erst jetzt aus „Nur ungelesene“ (FA-4.8). */
  async function loadView(newView: ArticleView, newOptions: ListOptions) {
    const current = ++generation;
    view.value = newView;
    options.value = { ...newOptions };
    items.value = [];
    nextCursor.value = null;
    hasMore.value = false;
    searchPage.value = 0;
    searchTotal.value = 0;
    selectedId.value = null;
    openId.value = null;
    loadError.value = null;
    loading.value = true;
    loadedAt.value = new Date().toISOString();
    try {
      const page = await fetchPage(newView, null, 0);
      if (current !== generation) {
        return;
      }
      items.value = page.items;
      nextCursor.value = page.nextCursor;
      hasMore.value = page.hasMore;
      searchTotal.value = page.total;
    } catch (error) {
      if (current === generation) {
        loadError.value = error instanceof Error ? error.message : 'Laden fehlgeschlagen';
      }
    } finally {
      if (current === generation) {
        loading.value = false;
      }
    }
  }

  async function reload() {
    if (view.value) {
      await loadView(view.value, options.value);
    }
  }

  /** Nächste Seite (FA-3.5, je 50 Artikel). */
  async function loadMore() {
    if (!view.value || !hasMore.value || loadingMore.value || loading.value) {
      return;
    }
    const current = generation;
    loadingMore.value = true;
    try {
      const nextPage = searchPage.value + 1;
      const page = await fetchPage(view.value, nextCursor.value, nextPage);
      if (current !== generation) {
        return;
      }
      const known = new Set(items.value.map((a) => a.id));
      items.value.push(...page.items.filter((a) => !known.has(a.id)));
      nextCursor.value = page.nextCursor;
      hasMore.value = page.hasMore;
      searchPage.value = nextPage;
    } catch (error) {
      reportError(error);
    } finally {
      if (current === generation) {
        loadingMore.value = false;
      }
    }
  }

  function find(id: number): ArticleListItem | undefined {
    return items.value.find((a) => a.id === id);
  }

  function updateLocal(id: number, change: Partial<ArticleListItem>) {
    const item = find(id);
    if (item) {
      Object.assign(item, change);
    }
    const detail = details.value[id];
    if (detail) {
      Object.assign(detail, change);
    }
  }

  /** Als gelesen markieren: sofort in der Oberfläche, gebündelt an das Backend (FA-4.4). */
  function markRead(id: number) {
    const item = find(id);
    if (!item || item.read) {
      return;
    }
    updateLocal(id, { read: true });
    // Ausgeblendete zählen nicht als ungelesen
    if (!item.hidden) {
      subscriptions.applyReadDelta(item.feedId, -1);
    }
    if (item.origin === 'PAGE') {
      subscriptions.applyPagesDelta(-1);
    }
    markReadQueue().add(id);
    markClusterRead(item);
  }

  /** Wird eine gebündelte Meldung gelesen, gelten alle ihre Artikel als gelesen (FA-K.4). */
  function markClusterRead(item: ArticleListItem) {
    for (const source of item.cluster?.sources ?? []) {
      if (source.read) {
        continue;
      }
      source.read = true;
      const listed = find(source.id);
      if (listed?.read) {
        continue;
      }
      if (listed) {
        updateLocal(source.id, { read: true });
      }
      if (!listed?.hidden) {
        subscriptions.applyReadDelta(source.feedId, -1);
      }
      markReadQueue().add(source.id);
    }
  }

  /** Automatisches Markieren beim Scrollen; nicht für ausgenommene Artikel (FA-4.5). */
  function shouldSkipAutoRead(id: number): boolean {
    const item = find(id);
    return !item || item.read || markReadQueue().isExcluded(id);
  }

  async function markUnread(id: number) {
    const item = find(id);
    if (!item) {
      return;
    }
    const q = markReadQueue();
    q.exclude(id);
    if (!item.read) {
      return;
    }
    updateLocal(id, { read: false });
    if (!item.hidden) {
      subscriptions.applyReadDelta(item.feedId, 1);
    }
    if (item.origin === 'PAGE') {
      subscriptions.applyPagesDelta(1);
    }
    try {
      await q.flush();
      await api.markRead([id], false);
    } catch (error) {
      reportError(error);
    }
  }

  async function toggleRead(id: number) {
    const item = find(id);
    if (!item) {
      return;
    }
    if (item.read) {
      await markUnread(id);
    } else {
      markRead(id);
    }
  }

  async function loadDetail(id: number): Promise<Article | null> {
    const cached = details.value[id];
    if (cached) {
      return cached;
    }
    try {
      const article = await api.article(id);
      const item = find(id);
      // Lokaler Zustand hat Vorrang, z. B. wenn der Artikel gerade gelesen wurde
      details.value[id] = item
        ? { ...article, read: item.read, starred: item.starred, saveFolderIds: item.saveFolderIds }
        : article;
      return details.value[id];
    } catch (error) {
      reportError(error);
      return null;
    }
  }

  /** Einzelner Artikel unter /article/:id, z. B. aus einer Benachrichtigung (FA-E.3.2). */
  async function showSingle(id: number): Promise<Article | null> {
    ++generation;
    view.value = null;
    items.value = [];
    nextCursor.value = null;
    hasMore.value = false;
    loadError.value = null;
    delete details.value[id];
    const article = await loadDetail(id);
    if (article) {
      items.value = [{ ...article }];
      selectedId.value = id;
      openId.value = id;
    }
    return article;
  }

  function select(id: number | null) {
    selectedId.value = id;
  }

  /** Öffnen markiert als gelesen (FA-4.3, FA-7.7). Es ist immer nur ein Artikel offen. */
  async function open(id: number) {
    selectedId.value = id;
    openId.value = id;
    markRead(id);
    reportOpened(id);
    if (useSettingsStore().settings.viewMode === 'compact') {
      useAiStore().signal(id, 'EXPAND');
    }
    await loadDetail(id);
  }

  /** Gespeicherte Seite erneut laden (FA-E.4.4); Lesestatus, Stern und Ordner bleiben. */
  async function refetchPage(id: number): Promise<Article> {
    const article = await api.refetchPage(id);
    const item = find(id);
    const local = item
      ? { read: item.read, starred: item.starred, saveFolderIds: item.saveFolderIds }
      : {};
    const merged = { ...article, ...local };
    if (item) {
      Object.assign(item, merged);
    }
    details.value[id] = merged;
    return merged;
  }

  /** Gespeicherte Seite endgültig löschen. */
  async function deletePage(id: number) {
    await api.deletePage(id);
    const item = find(id);
    if (item) {
      if (!item.read) subscriptions.applyPagesDelta(-1);
      if (item.starred) subscriptions.applyStarDelta(-1);
      item.saveFolderIds.forEach((f) => subscriptions.applySaveFolderDelta(f, -1));
    }
    items.value = items.value.filter((a) => a.id !== id);
    delete details.value[id];
    if (openId.value === id) openId.value = null;
    if (selectedId.value === id) selectedId.value = null;
  }

  function close() {
    openId.value = null;
  }

  async function toggleOpen(id: number) {
    if (openId.value === id) {
      close();
    } else {
      await open(id);
    }
  }

  async function toggleStar(id: number) {
    const item = find(id);
    if (!item) {
      return;
    }
    const starred = !item.starred;
    updateLocal(id, { starred });
    subscriptions.applyStarDelta(starred ? 1 : -1);
    try {
      await api.star(id, starred);
    } catch (error) {
      updateLocal(id, { starred: !starred });
      subscriptions.applyStarDelta(starred ? -1 : 1);
      reportError(error);
    }
  }

  async function setSaveFolders(id: number, folderIds: number[]) {
    const item = find(id);
    const before = item ? [...item.saveFolderIds] : [];
    const saved = await api.setSaveFolders(id, folderIds);
    updateLocal(id, { saveFolderIds: saved });
    before
      .filter((f) => !saved.includes(f))
      .forEach((f) => subscriptions.applySaveFolderDelta(f, -1));
    saved
      .filter((f) => !before.includes(f))
      .forEach((f) => subscriptions.applySaveFolderDelta(f, 1));
  }

  /** FA-6.4: Artikel aus einem Speicherordner entfernen; in dessen Ansicht verschwindet er sofort. */
  async function removeFromSaveFolder(id: number, folderId: number) {
    await api.removeFromSaveFolder(folderId, id);
    const item = find(id);
    if (item) {
      updateLocal(id, { saveFolderIds: item.saveFolderIds.filter((f) => f !== folderId) });
    }
    subscriptions.applySaveFolderDelta(folderId, -1);
    if (view.value?.kind === 'saved' && view.value.id === folderId) {
      items.value = items.value.filter((a) => a.id !== id);
      if (openId.value === id) openId.value = null;
      if (selectedId.value === id) selectedId.value = null;
    }
  }

  /** Ungelesene Artikel der aktuellen Ansicht laut Zähler, für die Rückfrage ab 100 (FA-4.7). */
  const unreadInView = computed(() => {
    const v = view.value;
    if (!v) {
      return 0;
    }
    switch (v.kind) {
      case 'all':
        return subscriptions.totalUnread;
      case 'feed':
        return subscriptions.feedById(v.id)?.unreadCount ?? 0;
      case 'folder':
        return subscriptions.folderById(v.id)?.unreadCount ?? 0;
      default:
        return items.value.filter((a) => !a.read).length;
    }
  });

  const canMarkAllRead = computed(() => {
    const kind = view.value?.kind;
    return kind === 'all' || kind === 'feed' || kind === 'folder';
  });

  /** „Alle als gelesen markieren“ für die aktuelle Ansicht (FA-4.7). */
  async function markAllRead(): Promise<number> {
    const v = view.value;
    if (!v || !canMarkAllRead.value) {
      return 0;
    }
    await markReadQueue().flush();
    const result = await api.markAllRead({
      ...(v.kind === 'feed' ? { feedId: v.id } : {}),
      ...(v.kind === 'folder' ? { feedFolderId: v.id } : {}),
      before: loadedAt.value,
    });
    items.value.forEach((item) => {
      item.read = true;
    });
    Object.values(details.value).forEach((d) => {
      d.read = true;
    });
    await subscriptions.refreshCounts();
    return result.updated;
  }

  function clearError() {
    errorMessage.value = null;
  }

  return {
    view,
    options,
    items,
    hasMore,
    loading,
    loadingMore,
    loadError,
    loadedAt,
    selectedId,
    openId,
    details,
    errorMessage,
    isSearch,
    selected,
    searchTotal,
    unreadInView,
    canMarkAllRead,
    loadView,
    showSingle,
    reload,
    loadMore,
    find,
    markRead,
    reportOpened,
    scrolledPast,
    openedOriginal,
    refetchPage,
    deletePage,
    markUnread,
    toggleRead,
    shouldSkipAutoRead,
    loadDetail,
    select,
    open,
    close,
    toggleOpen,
    toggleStar,
    setSaveFolders,
    removeFromSaveFolder,
    markAllRead,
    clearError,
  };
});

/** Nur für Tests: setzt die Warteschlange zurück. */
export function resetMarkReadQueue() {
  queue?.dispose();
  queue = null;
  openedQueue?.dispose();
  openedQueue = null;
  reportedOpened.clear();
}

if (import.meta.hot) {
  import.meta.hot.accept(acceptHMRUpdate(useArticlesStore, import.meta.hot));
}
