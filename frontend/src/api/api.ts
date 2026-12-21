import { http } from './client';
import type {
  AiSettings,
  AiSettingsUpdate,
  AiStatus,
  AiSummary,
  AiTestResult,
  Article,
  ArticlePage,
  Counts,
  DailyCount,
  Digest,
  DigestSince,
  Feed,
  FeedFolder,
  FeedSettings,
  FeedSettingsPreview,
  FeedStat,
  FolderSuggestion,
  NotificationSettings,
  NotificationSettingsUpdate,
  NotificationTestResult,
  OpmlImportReport,
  RefreshResult,
  Rule,
  RuleDraft,
  RuleTestResult,
  SaveFolder,
  SavedPage,
  ScraperConfig,
  SearchMode,
  SearchResult,
  Settings,
  SimilarArticle,
  SortOrder,
  Subscriptions,
  WebPreview,
} from './types';

export interface ArticleListParams {
  feedId?: number;
  feedFolderId?: number;
  saveFolderId?: number;
  starred?: boolean;
  origin?: 'PAGE';
  unreadOnly?: boolean;
  includeHidden?: boolean;
  sort?: SortOrder;
  cursor?: string | null;
  size?: number;
}

export interface SearchParams {
  q: string;
  feedId?: number;
  feedFolderId?: number;
  unreadOnly?: boolean;
  starred?: boolean;
  sort?: 'relevance' | 'newest';
  page?: number;
  size?: number;
  mode?: SearchMode;
}

/** Digest und Verbindungstest können länger dauern als normale Aufrufe. */
const AI_TIMEOUT = 180_000;

export const api = {
  subscriptions: () => http.get<Subscriptions>('/subscriptions').then((r) => r.data),
  counts: () => http.get<Counts>('/counts').then((r) => r.data),

  createFeed: (url: string, folderId: number | null, scraper?: ScraperConfig) =>
    http.post<Feed>('/feeds', { url, folderId, scraper }).then((r) => r.data),
  webPreview: (url: string, scraper: ScraperConfig) =>
    http.post<WebPreview>('/feeds/web-preview', { url, scraper }).then((r) => r.data),
  feedSettings: (id: number) => http.get<FeedSettings>(`/feeds/${id}/settings`).then((r) => r.data),
  saveFeedSettings: (id: number, settings: FeedSettings) =>
    http.put<FeedSettings>(`/feeds/${id}/settings`, settings).then((r) => r.data),
  previewFeedSettings: (id: number, settings: FeedSettings) =>
    http.post<FeedSettingsPreview>(`/feeds/${id}/settings/preview`, settings).then((r) => r.data),
  reprocessFeed: (id: number) =>
    http.post<{ processed: number }>(`/feeds/${id}/reprocess`).then((r) => r.data),
  updateFeed: (id: number, changes: { customTitle?: string | null; folderId?: number | null }) =>
    http.patch<Feed>(`/feeds/${id}`, changes).then((r) => r.data),
  deleteFeed: (id: number) => http.delete(`/feeds/${id}`).then(() => undefined),
  refreshFeed: (id: number) => http.post<RefreshResult>(`/feeds/${id}/refresh`).then((r) => r.data),
  refreshAll: () => http.post('/feeds/refresh').then(() => undefined),
  reorderFeeds: (ids: number[]) => http.put('/feeds/order', { ids }).then(() => undefined),
  setFeedNotify: (id: number, enabled: boolean) =>
    (enabled
      ? http.put<Feed>(`/feeds/${id}/notify`)
      : http.delete<Feed>(`/feeds/${id}/notify`)
    ).then((r) => r.data),

  createFeedFolder: (name: string) =>
    http.post<FeedFolder>('/feed-folders', { name }).then((r) => r.data),
  renameFeedFolder: (id: number, name: string) =>
    http.patch<FeedFolder>(`/feed-folders/${id}`, { name }).then((r) => r.data),
  deleteFeedFolder: (id: number) => http.delete(`/feed-folders/${id}`).then(() => undefined),
  reorderFeedFolders: (ids: number[]) =>
    http.put('/feed-folders/order', { ids }).then(() => undefined),

  articles: (params: ArticleListParams) =>
    http.get<ArticlePage>('/articles', { params }).then((r) => r.data),
  article: (id: number) => http.get<Article>(`/articles/${id}`).then((r) => r.data),
  markRead: (ids: number[], read = true) =>
    http.post<{ updated: number }>('/articles/mark-read', { ids, read }).then((r) => r.data),
  markAllRead: (body: { feedId?: number; feedFolderId?: number; before: string }) =>
    http.post<{ updated: number }>('/articles/mark-all-read', body).then((r) => r.data),
  star: (id: number, starred: boolean) =>
    (starred ? http.put(`/articles/${id}/star`) : http.delete(`/articles/${id}/star`)).then(
      (r) => r.data as { id: number; starred: boolean },
    ),
  reportOpened: (ids: number[]) =>
    http.post<{ updated: number }>('/articles/opened', { ids }).then((r) => r.data),
  setSaveFolders: (id: number, folderIds: number[]) =>
    http
      .put<{ saveFolderIds: number[] }>(`/articles/${id}/save-folders`, { folderIds })
      .then((r) => r.data.saveFolderIds),

  saveFolders: () => http.get<SaveFolder[]>('/save-folders').then((r) => r.data),
  createSaveFolder: (name: string) =>
    http.post<SaveFolder>('/save-folders', { name }).then((r) => r.data),
  renameSaveFolder: (id: number, name: string) =>
    http.patch<SaveFolder>(`/save-folders/${id}`, { name }).then((r) => r.data),
  deleteSaveFolder: (id: number) => http.delete(`/save-folders/${id}`).then(() => undefined),
  removeFromSaveFolder: (folderId: number, articleId: number) =>
    http.delete(`/save-folders/${folderId}/articles/${articleId}`).then(() => undefined),

  search: (params: SearchParams) =>
    http.get<SearchResult>('/search', { params }).then((r) => r.data),

  importOpml: (file: File) => {
    const form = new FormData();
    form.append('file', file);
    return http.post<OpmlImportReport>('/opml/import', form).then((r) => r.data);
  },
  exportOpmlUrl: '/api/opml/export',

  settings: () => http.get<Settings>('/settings').then((r) => r.data),
  updateSettings: (changes: Partial<Settings>) =>
    http.put<Settings>('/settings', changes).then((r) => r.data),

  rules: () => http.get<Rule[]>('/rules').then((r) => r.data),
  createRule: (draft: RuleDraft) => http.post<Rule>('/rules', draft).then((r) => r.data),
  updateRule: (id: number, changes: Partial<RuleDraft>) =>
    http.patch<Rule>(`/rules/${id}`, changes).then((r) => r.data),
  deleteRule: (id: number) => http.delete(`/rules/${id}`).then(() => undefined),
  reorderRules: (ids: number[]) => http.put('/rules/order', { ids }).then(() => undefined),
  testRule: (draft: RuleDraft) =>
    http.post<RuleTestResult>('/rules/test', draft).then((r) => r.data),
  applyRule: (id: number, dryRun: boolean) =>
    http
      .post<{ updated: number }>(`/rules/${id}/apply`, null, { params: { dryRun } })
      .then((r) => r.data.updated),

  savePage: (url: string, title: string | null, saveFolderIds: number[]) =>
    http.post<SavedPage>('/pages', { url, title, saveFolderIds }).then((r) => r.data),
  refetchPage: (id: number) => http.post<Article>(`/pages/${id}/refetch`).then((r) => r.data),
  deletePage: (id: number) => http.delete(`/pages/${id}`).then(() => undefined),

  feedStats: () => http.get<FeedStat[]>('/stats/feeds').then((r) => r.data),
  dailyStats: (days: number, feedFolderId: number | null) =>
    http
      .get<DailyCount[]>('/stats/daily', {
        params: { days, ...(feedFolderId !== null ? { feedFolderId } : {}) },
      })
      .then((r) => r.data),

  notificationSettings: () =>
    http.get<NotificationSettings>('/notifications/settings').then((r) => r.data),
  updateNotificationSettings: (update: NotificationSettingsUpdate) =>
    http.put<NotificationSettings>('/notifications/settings', update).then((r) => r.data),
  testNotification: () =>
    http.post<NotificationTestResult>('/notifications/test').then((r) => r.data),

  aiSettings: () => http.get<AiSettings>('/ai/settings').then((r) => r.data),
  updateAiSettings: (update: AiSettingsUpdate) =>
    http.put<AiSettings>('/ai/settings', update).then((r) => r.data),
  aiStatus: () => http.get<AiStatus>('/ai/status').then((r) => r.data),
  aiTest: () =>
    http.post<AiTestResult>('/ai/test', null, { timeout: AI_TIMEOUT }).then((r) => r.data),
  aiModels: (endpoint: 'chat' | 'embedding') =>
    http.get<string[]>('/ai/models', { params: { endpoint } }).then((r) => r.data),
  /** Gespeicherte Zusammenfassung ohne neuen Aufruf; null, wenn es keine gibt */
  cachedSummary: (id: number) =>
    http
      .get<AiSummary | ''>(`/ai/articles/${id}/summary`)
      .then((r) => (r.status === 204 || !r.data ? null : r.data)),
  similarArticles: (id: number) =>
    http.get<SimilarArticle[]>(`/ai/articles/${id}/similar`).then((r) => r.data),
  folderSuggestions: (id: number) =>
    http.get<FolderSuggestion[]>(`/ai/articles/${id}/folder-suggestions`).then((r) => r.data),
  digest: (since: DigestSince, feedId: number | null, feedFolderId: number | null) =>
    http
      .post<Digest>('/ai/digest', { since, feedId, feedFolderId }, { timeout: AI_TIMEOUT })
      .then((r) => r.data),
};

export interface SummaryStreamHandlers {
  onDelta: (text: string) => void;
  onDone: (summary: AiSummary) => void;
  onFailure: (message: string) => void;
}

/**
 * Zusammenfassung als Server-Sent Events (FA-K.3). Liefert eine Funktion zum Abbrechen. Der Stream wird
 * nach dem Ende geschlossen, sonst würde der Browser ihn neu verbinden.
 */
export function streamSummary(id: number, handlers: SummaryStreamHandlers): () => void {
  const source = new EventSource(`/api/ai/articles/${id}/summary`);
  let finished = false;
  const finish = () => {
    finished = true;
    source.close();
  };
  source.addEventListener('delta', (event) => {
    handlers.onDelta((JSON.parse((event as MessageEvent<string>).data) as { text: string }).text);
  });
  source.addEventListener('done', (event) => {
    finish();
    handlers.onDone(JSON.parse((event as MessageEvent<string>).data) as AiSummary);
  });
  source.addEventListener('failure', (event) => {
    finish();
    handlers.onFailure(
      (JSON.parse((event as MessageEvent<string>).data) as { message: string }).message,
    );
  });
  source.onerror = () => {
    if (!finished) {
      finish();
      handlers.onFailure('Die Verbindung zum Server ist abgebrochen.');
    }
  };
  return finish;
}

/** Sendet IDs beim Verlassen der Seite per sendBeacon (FA-4.4). */
export function beaconMarkRead(ids: number[]): boolean {
  if (typeof navigator === 'undefined' || typeof navigator.sendBeacon !== 'function') {
    return false;
  }
  // Text statt JSON-Blob: sendBeacon erlaubt nur CORS-sichere Inhaltstypen ohne Preflight
  return navigator.sendBeacon('/api/articles/mark-read', JSON.stringify({ ids, read: true }));
}

/** Geöffnete Artikel beim Verlassen der Seite per sendBeacon melden (FA-E.8.3). */
export function beaconOpened(ids: number[]): boolean {
  if (typeof navigator === 'undefined' || typeof navigator.sendBeacon !== 'function') {
    return false;
  }
  return navigator.sendBeacon('/api/articles/opened', JSON.stringify({ ids }));
}
