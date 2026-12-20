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
  /** „Bei neuen Artikeln benachrichtigen“ (FA-E.3.7) */
  notifyOnNew: boolean;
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
  /** Von einer Regel ausgeblendet (FA-E.2.3) */
  hidden: boolean;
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

// --- Regeln (Abschnitt 10.2) ------------------------------------------------------------------

export type RuleScope = 'ALL' | 'FOLDER' | 'FEED';
export type MatchMode = 'ALL' | 'ANY';
export type ConditionField =
  'TITLE' | 'CONTENT' | 'SUMMARY' | 'AUTHOR' | 'LINK' | 'CATEGORY' | 'PUBLISHED';
export type ConditionOperator =
  'CONTAINS' | 'NOT_CONTAINS' | 'STARTS_WITH' | 'REGEX' | 'EQUALS' | 'OLDER_THAN_DAYS';
export type ActionType = 'MARK_READ' | 'STAR' | 'SAVE' | 'HIDE' | 'NOTIFY';

export interface RuleCondition {
  field: ConditionField;
  operator: ConditionOperator;
  value: string;
}

export interface RuleAction {
  type: ActionType;
  saveFolderId: number | null;
  priority: number | null;
}

export interface RuleDraft {
  name: string;
  enabled: boolean;
  scopeType: RuleScope;
  scopeId: number | null;
  matchMode: MatchMode;
  stopProcessing: boolean;
  conditions: RuleCondition[];
  actions: RuleAction[];
}

export interface Rule extends RuleDraft {
  id: number;
  position: number;
}

export interface RuleTestResult {
  checked: number;
  matches: {
    id: number;
    feedTitle: string | null;
    title: string | null;
    link: string | null;
    publishedAt: string;
  }[];
}

// --- Benachrichtigungen (Abschnitt 10.3) ------------------------------------------------------

export interface NotificationSettings {
  serverUrl: string;
  topic: string | null;
  hasToken: boolean;
  username: string | null;
  hasPassword: boolean;
  defaultPriority: number;
  appUrl: string | null;
  clickTarget: 'original' | 'app';
  quietHoursEnabled: boolean;
  quietStart: string;
  quietEnd: string;
}

/** token/password: undefined = unverändert, '' = entfernen */
export interface NotificationSettingsUpdate {
  serverUrl: string;
  topic: string | null;
  token?: string;
  username: string | null;
  password?: string;
  defaultPriority: number;
  appUrl: string | null;
  clickTarget: 'original' | 'app';
  quietHoursEnabled: boolean;
  quietStart: string;
  quietEnd: string;
}

export interface NotificationTestResult {
  ok: boolean;
  status: number;
  response: string;
}

export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  candidates?: FeedCandidate[];
}
