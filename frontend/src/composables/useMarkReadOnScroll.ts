import { onBeforeUnmount, type Ref } from 'vue';

/**
 * Gebündeltes Senden von „gelesen“-Markierungen (FA-4.4): Die IDs werden gesammelt und höchstens
 * einmal pro Intervall gesendet. Fehlgeschlagene Aufrufe werden bis zu dreimal wiederholt. Beim
 * Verlassen der Seite geht der Rest per sendBeacon raus.
 */
export interface MarkReadQueueOptions {
  send: (ids: number[]) => Promise<unknown>;
  beacon?: (ids: number[]) => boolean;
  intervalMs?: number;
  maxRetries?: number;
  onError?: (error: unknown, ids: number[]) => void;
  now?: () => number;
}

export interface MarkReadQueue {
  add: (id: number) => void;
  flush: () => Promise<void>;
  flushWithBeacon: () => void;
  /** FA-4.5: nach „Als ungelesen markieren“ in dieser Sitzung nicht erneut automatisch markieren */
  exclude: (id: number) => void;
  isExcluded: (id: number) => boolean;
  /** Entfernt eine ID, die noch nicht gesendet wurde (z. B. wenn sie gleich wieder ungelesen wird) */
  remove: (id: number) => void;
  pendingIds: () => number[];
  dispose: () => void;
}

export function createMarkReadQueue(options: MarkReadQueueOptions): MarkReadQueue {
  const intervalMs = options.intervalMs ?? 1000;
  const maxRetries = options.maxRetries ?? 3;
  const now = options.now ?? (() => Date.now());
  const pending = new Set<number>();
  const retrying = new Set<number>();
  const excluded = new Set<number>();
  let timer: ReturnType<typeof setTimeout> | null = null;
  let lastSent = Number.NEGATIVE_INFINITY;
  let disposed = false;

  const wait = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms));

  function schedule() {
    if (timer !== null || disposed || pending.size === 0) {
      return;
    }
    const delay = Math.max(0, lastSent + intervalMs - now());
    timer = setTimeout(() => {
      timer = null;
      void flush();
    }, delay);
  }

  async function sendWithRetry(ids: number[]) {
    ids.forEach((id) => retrying.add(id));
    try {
      for (let attempt = 0; ; attempt++) {
        lastSent = now();
        try {
          await options.send(ids);
          return;
        } catch (error) {
          if (attempt >= maxRetries || disposed) {
            options.onError?.(error, ids);
            return;
          }
          // Wartezeit wächst mit jedem Versuch und hält das Intervall ein
          await wait(intervalMs * (attempt + 1));
        }
      }
    } finally {
      ids.forEach((id) => retrying.delete(id));
    }
  }

  async function flush() {
    if (timer !== null) {
      clearTimeout(timer);
      timer = null;
    }
    if (pending.size === 0) {
      return;
    }
    const ids = [...pending];
    pending.clear();
    await sendWithRetry(ids);
    schedule();
  }

  function flushWithBeacon() {
    const ids = [...new Set([...pending, ...retrying])];
    if (ids.length === 0) {
      return;
    }
    if (timer !== null) {
      clearTimeout(timer);
      timer = null;
    }
    pending.clear();
    const sent = options.beacon ? options.beacon(ids) : false;
    if (!sent) {
      void options.send(ids).catch((error: unknown) => options.onError?.(error, ids));
    }
  }

  return {
    add(id: number) {
      if (disposed) {
        return;
      }
      pending.add(id);
      schedule();
    },
    flush,
    flushWithBeacon,
    exclude(id: number) {
      excluded.add(id);
      pending.delete(id);
    },
    isExcluded: (id: number) => excluded.has(id),
    remove(id: number) {
      pending.delete(id);
    },
    pendingIds: () => [...pending],
    dispose() {
      disposed = true;
      if (timer !== null) {
        clearTimeout(timer);
        timer = null;
      }
    },
  };
}

export interface MarkReadOnScrollOptions {
  /** Automatisches Markieren aktiv? (Einstellung autoMarkRead, nicht in Suchergebnissen) */
  enabled: () => boolean;
  /** Ist der Artikel bereits gelesen oder vom automatischen Markieren ausgenommen? */
  shouldSkip: (id: number) => boolean;
  /** Wird aufgerufen, sobald die Oberkante eines Artikels über die Oberkante der Liste gescrollt wurde */
  onScrolledPast: (id: number) => void;
}

/**
 * FA-4.1: Ein Artikel gilt als gelesen, sobald seine Oberkante über die Oberkante des Listenbereichs
 * hinausgescrollt wurde. Umgesetzt mit einem IntersectionObserver am Listencontainer, der eine
 * 1-px-Markierung an der Oberkante jedes Artikels beobachtet.
 */
export function useMarkReadOnScroll(
  root: Ref<HTMLElement | null>,
  options: MarkReadOnScrollOptions,
) {
  let observer: IntersectionObserver | null = null;
  const waiting = new Set<Element>();

  function handle(entries: IntersectionObserverEntry[]) {
    if (!options.enabled()) {
      return;
    }
    for (const entry of entries) {
      if (entry.isIntersecting || !entry.rootBounds) {
        continue;
      }
      if (entry.boundingClientRect.top < entry.rootBounds.top) {
        const id = Number((entry.target as HTMLElement).dataset.articleId);
        if (Number.isFinite(id) && !options.shouldSkip(id)) {
          options.onScrolledPast(id);
        }
      }
    }
  }

  function ensureObserver(): IntersectionObserver | null {
    if (observer) {
      return observer;
    }
    if (!root.value || typeof IntersectionObserver === 'undefined') {
      return null;
    }
    observer = new IntersectionObserver(handle, { root: root.value, threshold: 0 });
    waiting.forEach((el) => observer!.observe(el));
    waiting.clear();
    return observer;
  }

  function observe(el: Element) {
    const obs = ensureObserver();
    if (obs) {
      obs.observe(el);
    } else {
      waiting.add(el);
    }
  }

  function unobserve(el: Element) {
    waiting.delete(el);
    observer?.unobserve(el);
  }

  function disconnect() {
    observer?.disconnect();
    observer = null;
    waiting.clear();
  }

  onBeforeUnmount(disconnect);

  return { observe, unobserve, disconnect, handle };
}
