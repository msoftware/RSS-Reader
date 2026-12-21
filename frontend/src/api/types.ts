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
  /** FEED = RSS/Atom, WEB = Seite ohne Feed (Abschnitt 10.5) */
  sourceType: SourceType;
  paused: boolean;
}

export type SourceType = 'FEED' | 'WEB';

/** Selektoren eines Web-Feeds (FA-E.5.1) */
export interface ScraperConfig {
  itemSelector: string;
  titleSelector: string;
  linkSelector: string;
  dateSelector?: string | null;
  dateFormat?: string | null;
  summarySelector?: string | null;
  imageSelector?: string | null;
}

export interface WebPreviewItem {
  title: string | null;
  link: string | null;
  publishedAt: string | null;
  dateFound: boolean;
  summary: string | null;
  imageUrl: string | null;
  missing: string[];
}

export interface WebPreview {
  pageTitle: string | null;
  pageUrl: string;
  total: number;
  valid: number;
  items: WebPreviewItem[];
}

export type RewriteRuleType = 'REMOVE' | 'REPLACE' | 'INSERT_IMAGE';

/** Umschreib-Regel (FA-E.6.3) */
export interface RewriteRule {
  type: RewriteRuleType;
  selector?: string | null;
  target?: 'TITLE' | 'CONTENT' | null;
  pattern?: string | null;
  replacement?: string | null;
}

/** Einstellungen je Feed (Abschnitt 10.6) */
export interface FeedSettings {
  title: string | null;
  customTitle: string | null;
  folderId: number | null;
  fetchIntervalMinutes: number | null;
  paused: boolean;
  userAgent: string | null;
  fullText: boolean;
  contentSelector: string | null;
  removeSelectors: string[];
  rewriteRules: RewriteRule[];
  sourceType: SourceType;
  feedUrl: string;
  scraper: ScraperConfig | null;
}

export interface ContentVersion {
  title: string | null;
  content: string | null;
  readingTimeMinutes: number | null;
}

export interface FeedSettingsPreview {
  articleId: number;
  link: string | null;
  before: ContentVersion;
  after: ContentVersion;
  fullTextRequested: boolean;
  fullTextLoaded: boolean;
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
  /** Ungelesene gespeicherte Seiten (FA-E.4.3) */
  pagesUnread: number;
  saveFolders: SaveFolder[];
  folders: FeedFolder[];
  feeds: Feed[];
}

export interface Counts {
  total: number;
  starred: number;
  pagesUnread: number;
  feeds: Record<string, number>;
  folders: Record<string, number>;
}

export type ArticleOrigin = 'FEED' | 'PAGE';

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
  /** Geschätzte Lesezeit (FA-E.7.1) */
  readingTimeMinutes: number | null;
  /** Laufzeit eines Videos: null = kein Video, 0 = unbekannt (FA-E.7.3) */
  videoDurationSeconds: number | null;
  /** FEED = aus einem Abo, PAGE = über „Seite speichern“ (FA-E.4.3) */
  origin: ArticleOrigin;
  /** Gespeicherte Seite ließ sich nicht laden (FA-E.4.4) */
  fetchFailed: boolean;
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
  /** Laufzeit statt Lesezeit bei Videos (FA-E.7.3) */
  showVideoDuration: boolean;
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
  'TITLE' | 'CONTENT' | 'SUMMARY' | 'AUTHOR' | 'LINK' | 'CATEGORY' | 'PUBLISHED' | 'READING_TIME';
export type ConditionOperator =
  | 'CONTAINS'
  | 'NOT_CONTAINS'
  | 'STARTS_WITH'
  | 'REGEX'
  | 'EQUALS'
  | 'OLDER_THAN_DAYS'
  | 'LONGER_THAN_MINUTES';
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

/** Antwort auf „Seite speichern“ (Abschnitt 10.4) */
export interface SavedPage {
  page: Article;
  /** War schon gespeichert, nur die Speicherordner kamen dazu */
  existing: boolean;
  /** Seite ließ sich nicht laden, ist aber trotzdem gespeichert */
  error: string | null;
  /** Feeds, die die Seite anbietet (FA-E.4.5) */
  feeds: FeedCandidate[];
}

export type FeedStatus = 'OK' | 'INACTIVE' | 'ERROR';

/** Eine Zeile der Statistik-Tabelle (FA-E.8.1) */
export interface FeedStat {
  feedId: number;
  title: string;
  folderId: number | null;
  folderName: string | null;
  paused: boolean;
  articlesPerWeek: number;
  lastArticleAt: string | null;
  unread: number;
  /** Anteil geöffneter Artikel der letzten 30 Tage, null ohne neue Artikel */
  openedPercent: number | null;
  starredOrSaved: number;
  status: FeedStatus;
  errorSince: string | null;
  lastError: string | null;
}

export interface DailyCount {
  /** yyyy-MM-dd */
  day: string;
  newArticles: number;
}
