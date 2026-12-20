// Typen der REST-API (siehe Abschnitt 5 des Anforderungsdokuments)

export interface Feed {
  id: number;
  title: string;
  customTitle: string | null;
  feedUrl: string;
  siteUrl: string | null;
  faviconUrl: string | null;
  folderId: number | null;
  position: number;
  unreadCount: number;
  lastError: string | null;
  errorCount: number;
  lastFetchedAt: string | null;
  lastSuccessAt: string | null;
}

export interface FeedFolder {
  id: number;
  name: string;
  position: number;
  unreadCount: number;
  feeds: Feed[];
}

export interface SaveFolder {
  id: number;
  name: string;
  position: number;
  articleCount: number;
}

export interface Subscriptions {
  totalUnread: number;
  starredCount: number;
  saveFolders: SaveFolder[];
  folders: FeedFolder[];
  feeds: Feed[];
}

export interface Counts {
  total: number;
  starred: number;
  feeds: Record<string, number>;
  folders: Record<string, number>;
}

export interface ArticleListItem {
  id: number;
  feedId: number | null;
  feedTitle: string | null;
  title: string | null;
  link: string | null;
  author: string | null;
  summary: string | null;
  imageUrl: string | null;
  publishedAt: string;
  read: boolean;
  starred: boolean;
  saveFolderIds: number[];
  /** Nur bei Suchtreffern: HTML-kodiert, Fundstellen in <mark> */
  titleHighlight?: string | null;
  summaryHighlight?: string | null;
}

export interface Article extends ArticleListItem {
  content: string | null;
  starredAt: string | null;
}

export interface ArticlePage {
  items: ArticleListItem[];
  nextCursor: string | null;
}

export interface SearchResult {
  items: ArticleListItem[];
  total: number;
  page: number;
  size: number;
  hasMore: boolean;
}

export type ViewMode = 'expanded' | 'compact';
export type SortOrder = 'newest' | 'oldest';

export interface Settings {
  viewMode: ViewMode;
  autoMarkRead: boolean;
  unreadOnly: boolean;
  sortOrder: SortOrder;
  refreshIntervalMinutes: number;
  retentionDays: number;
  darkMode: boolean;
}

export interface FeedCandidate {
  url: string;
  title: string;
  type: string;
}

export interface OpmlImportItem {
  title: string | null;
  url: string;
  reason: string;
}

export interface OpmlImportReport {
  created: number;
  createdFolders: string[];
  skipped: OpmlImportItem[];
  failed: OpmlImportItem[];
}

export interface RefreshResult {
  feedId: number;
  status: 'OK' | 'NOT_MODIFIED' | 'ERROR' | 'SKIPPED';
  newArticles: number;
  error: string | null;
  feed: Feed;
}

export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  candidates?: FeedCandidate[];
}
