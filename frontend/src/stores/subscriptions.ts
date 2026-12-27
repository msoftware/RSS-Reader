import { defineStore, acceptHMRUpdate } from 'pinia';
import { computed, ref } from 'vue';
import { api } from '@/api/api';
import type { Feed, FeedFolder, SaveFolder, Subscriptions } from '@/api/types';

/** Eintrag der Seitenleiste in Anzeigereihenfolge (für Shift+J / Shift+K). */
export interface NavEntry {
  key: string;
  path: string;
}

/** Abos, Ordner und Ungelesen-Zähler für die Seitenleiste. */
export const useSubscriptionsStore = defineStore('subscriptions', () => {
  const data = ref<Subscriptions | null>(null);
  const loading = ref(false);

  const folders = computed<FeedFolder[]>(() => data.value?.folders ?? []);
  const ungroupedFeeds = computed<Feed[]>(() => data.value?.feeds ?? []);
  const saveFolders = computed<SaveFolder[]>(() => data.value?.saveFolders ?? []);
  const allFeeds = computed<Feed[]>(() => [
    ...folders.value.flatMap((f) => f.feeds),
    ...ungroupedFeeds.value,
  ]);
  const totalUnread = computed(() => data.value?.totalUnread ?? 0);
  const starredCount = computed(() => data.value?.starredCount ?? 0);
  const pagesUnread = computed(() => data.value?.pagesUnread ?? 0);
  const hasFeeds = computed(() => allFeeds.value.length > 0);

  const navOrder = computed<NavEntry[]>(() => {
    const entries: NavEntry[] = [
      { key: 'all', path: '/' },
      { key: 'starred', path: '/starred' },
      { key: 'pages', path: '/pages' },
    ];
    saveFolders.value.forEach((f) =>
      entries.push({ key: `saved-${f.id}`, path: `/saved/${f.id}` }),
    );
    folders.value.forEach((folder) => {
      entries.push({ key: `folder-${folder.id}`, path: `/folder/${folder.id}` });
      folder.feeds.forEach((feed) =>
        entries.push({ key: `feed-${feed.id}`, path: `/feed/${feed.id}` }),
      );
    });
    ungroupedFeeds.value.forEach((feed) =>
      entries.push({ key: `feed-${feed.id}`, path: `/feed/${feed.id}` }),
    );
    return entries;
  });

  async function load() {
    loading.value = true;
    try {
      data.value = await api.subscriptions();
    } finally {
      loading.value = false;
    }
  }

  /** Lädt nur die Zähler neu und überträgt sie in den Baum. */
  async function refreshCounts() {
    const counts = await api.counts();
    if (!data.value) {
      return;
    }
    data.value.totalUnread = counts.total;
    data.value.starredCount = counts.starred;
    data.value.pagesUnread = counts.pagesUnread;
    allFeeds.value.forEach((feed) => {
      feed.unreadCount = counts.feeds[String(feed.id)] ?? 0;
    });
    folders.value.forEach((folder) => {
      folder.unreadCount = counts.folders[String(folder.id)] ?? 0;
    });
  }

  /** Für Listen mit vielen Artikeln: Abo je ID ohne lineare Suche */
  const feedsById = computed(() => new Map(allFeeds.value.map((f) => [f.id, f])));

  function feedById(id: number | null | undefined): Feed | undefined {
    return id == null ? undefined : feedsById.value.get(id);
  }

  function folderById(id: number | null | undefined): FeedFolder | undefined {
    return id == null ? undefined : folders.value.find((f) => f.id === id);
  }

  function saveFolderById(id: number | null | undefined): SaveFolder | undefined {
    return id == null ? undefined : saveFolders.value.find((f) => f.id === id);
  }

  /** Passt die Zähler sofort an, wenn Artikel gelesen oder ungelesen werden (FA-4.4). */
  function applyReadDelta(feedId: number | null, delta: number) {
    if (!data.value || feedId == null) {
      return;
    }
    const feed = feedById(feedId);
    if (!feed) {
      return;
    }
    feed.unreadCount = Math.max(0, feed.unreadCount + delta);
    data.value.totalUnread = Math.max(0, data.value.totalUnread + delta);
    const folder = folderById(feed.folderId);
    if (folder) {
      folder.unreadCount = Math.max(0, folder.unreadCount + delta);
    }
  }

  /** Ungelesene gespeicherte Seiten (FA-E.4.3) */
  function applyPagesDelta(delta: number) {
    if (data.value) {
      data.value.pagesUnread = Math.max(0, data.value.pagesUnread + delta);
    }
  }

  function applyStarDelta(delta: number) {
    if (data.value) {
      data.value.starredCount = Math.max(0, data.value.starredCount + delta);
    }
  }

  function applySaveFolderDelta(folderId: number, delta: number) {
    const folder = saveFolderById(folderId);
    if (folder) {
      folder.articleCount = Math.max(0, folder.articleCount + delta);
    }
  }

  return {
    data,
    loading,
    folders,
    ungroupedFeeds,
    saveFolders,
    allFeeds,
    totalUnread,
    starredCount,
    pagesUnread,
    hasFeeds,
    navOrder,
    load,
    refreshCounts,
    feedById,
    folderById,
    saveFolderById,
    applyReadDelta,
    applyStarDelta,
    applyPagesDelta,
    applySaveFolderDelta,
  };
});

if (import.meta.hot) {
  import.meta.hot.accept(acceptHMRUpdate(useSubscriptionsStore, import.meta.hot));
}
