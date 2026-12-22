import { http } from './client';
import type {
  AiSettings,
  AiSettingsUpdate,
  AiStatus,
  AiAnswer,
  AiSummary,
  AiTranslation,
  AskSource,
  AuthorshipAssessment,
  RankingStatus,
  ReadingSignalType,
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
  VideoInfo,
  VideoTranscript,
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

  createFeed: (
    url: string,
    folderId: number | null,
    scraper?: ScraperConfig,
    excludeShorts?: boolean,
  ) => http.post<Feed>('/feeds', { url, folderId, scraper, excludeShorts }).then((r) => r.data),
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
    // Mit KI-Bedingung fragt das Backend das Modell (FA-E.2.8)
    http.post<RuleTestResult>('/rules/test', draft, { timeout: AI_TIMEOUT }).then((r) => r.data),
  applyRule: (id: number, dryRun: boolean) =>
    http
      .post<{
        updated: number;
      }>(`/rules/${id}/apply`, null, { params: { dryRun }, timeout: AI_TIMEOUT })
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
  /** Gespeicherte Übersetzung ohne neuen Aufruf; null, wenn es keine gibt (FA-K.12) */
  cachedTranslation: (id: number) =>
    http
      .get<AiTranslation | ''>(`/ai/articles/${id}/translation`)
      .then((r) => (r.status === 204 || !r.data ? null : r.data)),
  /** Gespeicherte KI-Einschätzung ohne neuen Aufruf; null, wenn es keine gibt */
  cachedAuthorship: (id: number) =>
    http
      .get<AuthorshipAssessment | ''>(`/ai/articles/${id}/authorship`)
      .then((r) => (r.status === 204 || !r.data ? null : r.data)),
  /** Schätzt ein, wie wahrscheinlich der Artikel von einer KI geschrieben wurde */
  assessAuthorship: (id: number) =>
    http
      .post<AuthorshipAssessment>(`/ai/articles/${id}/authorship`, null, { timeout: AI_TIMEOUT })
      .then((r) => r.data),
  /** Lesesignale für „Wichtig für dich“ (FA-K.9) */
  sendSignals: (signals: { articleId: number; type: ReadingSignalType }[]) =>
    http.post<{ recorded: number }>('/ai/signals', { signals }).then((r) => r.data),
  trainRanking: () =>
    http
      .post<RankingStatus>('/ai/ranking/train', null, { timeout: AI_TIMEOUT })
      .then((r) => r.data),
  /** Video-Zusammenfassung jetzt erzeugen; holt bei Bedarf das Transkript */
  summarizeVideo: (id: number, again = false) =>
    http
      .post<VideoInfo>(`/articles/${id}/video/summary`, null, {
        params: { again },
        timeout: AI_TIMEOUT,
      })
      .then((r) => r.data),
  videoTranscript: (id: number) =>
    http.get<VideoTranscript>(`/articles/${id}/video/transcript`).then((r) => r.data),
  digest: (since: DigestSince, feedId: number | null, feedFolderId: number | null) =>
    http
      .post<Digest>('/ai/digest', { since, feedId, feedFolderId }, { timeout: AI_TIMEOUT })
      .then((r) => r.data),
};

export interface StreamHandlers<T> {
  onDelta: (text: string) => void;
  onDone: (result: T) => void;
  onFailure: (message: string) => void;
}

export type SummaryStreamHandlers = StreamHandlers<AiSummary>;

/** Zusammenfassung als Server-Sent Events (FA-K.3). Liefert eine Funktion zum Abbrechen. */
export function streamSummary(id: number, handlers: SummaryStreamHandlers): () => void {
  return streamEvents(`/api/ai/articles/${id}/summary`, handlers);
}

/** Übersetzung als Server-Sent Events (FA-K.12). */
export function streamTranslation(id: number, handlers: StreamHandlers<AiTranslation>): () => void {
  return streamEvents(`/api/ai/articles/${id}/translation`, handlers);
}

/**
 * Liest Server-Sent Events per GET. Der Stream wird nach dem Ende geschlossen, sonst würde der Browser
 * ihn neu verbinden.
 */
function streamEvents<T>(url: string, handlers: StreamHandlers<T>): () => void {
  const source = new EventSource(url);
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
    handlers.onDone(JSON.parse((event as MessageEvent<string>).data) as T);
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

export interface AskStreamHandlers extends StreamHandlers<AiAnswer> {
  onSources: (sources: AskSource[]) => void;
}

/** Zerlegt einen SSE-Puffer in vollständige Ereignisse; der unvollständige Rest bleibt im Puffer. */
export function parseSseEvents(buffer: string): {
  events: { event: string; data: string }[];
  rest: string;
} {
  const normalized = buffer.replace(/\r\n?/g, '\n');
  const blocks = normalized.split('\n\n');
  const rest = blocks.pop() ?? '';
  const events = blocks
    .map((block) => {
      let event = 'message';
      const data: string[] = [];
      for (const line of block.split('\n')) {
        if (line.startsWith('event:')) {
          event = line.slice(6).trim();
        } else if (line.startsWith('data:')) {
          data.push(line.slice(5).replace(/^ /, ''));
        }
      }
      return { event, data: data.join('\n') };
    })
    .filter((e) => e.data !== '');
  return { events, rest };
}

/**
 * Frage an die eigenen Artikel (FA-K.10). Server-Sent Events per POST, deshalb fetch statt EventSource.
 * Liefert eine Funktion zum Abbrechen.
 */
export function streamAsk(question: string, handlers: AskStreamHandlers): () => void {
  const controller = new AbortController();
  let finished = false;
  const fail = (message: string) => {
    if (!finished) {
      finished = true;
      handlers.onFailure(message);
    }
  };
  const dispatch = (event: string, data: string) => {
    if (finished) {
      return;
    }
    if (event === 'sources') {
      handlers.onSources(JSON.parse(data) as AskSource[]);
    } else if (event === 'delta') {
      handlers.onDelta((JSON.parse(data) as { text: string }).text);
    } else if (event === 'done') {
      finished = true;
      handlers.onDone(JSON.parse(data) as AiAnswer);
    } else if (event === 'failure') {
      fail((JSON.parse(data) as { message: string }).message);
    }
  };
  void (async () => {
    try {
      const response = await fetch('/api/ai/ask', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Accept: 'text/event-stream' },
        body: JSON.stringify({ question }),
        signal: controller.signal,
      });
      if (!response.ok || !response.body) {
        fail(`Die Frage konnte nicht gestellt werden (HTTP ${response.status}).`);
        return;
      }
      const reader = response.body.getReader();
      const decoder = new TextDecoder();
      let buffer = '';
      for (;;) {
        const { value, done } = await reader.read();
        if (done) {
          break;
        }
        buffer += decoder.decode(value, { stream: true });
        const parsed = parseSseEvents(buffer);
        buffer = parsed.rest;
        parsed.events.forEach((e) => dispatch(e.event, e.data));
      }
      parseSseEvents(buffer + '\n\n').events.forEach((e) => dispatch(e.event, e.data));
      fail('Die Verbindung zum Server ist abgebrochen.');
    } catch {
      if (!controller.signal.aborted) {
        fail('Die Verbindung zum Server ist abgebrochen.');
      }
    }
  })();
  return () => {
    finished = true;
    controller.abort();
  };
}

/** Lesesignale beim Verlassen der Seite per sendBeacon melden (FA-K.9). */
export function beaconSignals(signals: { articleId: number; type: ReadingSignalType }[]): boolean {
  if (typeof navigator === 'undefined' || typeof navigator.sendBeacon !== 'function') {
    return false;
  }
  return navigator.sendBeacon('/api/ai/signals', JSON.stringify({ signals }));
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
