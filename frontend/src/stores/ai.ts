import { defineStore, acceptHMRUpdate } from 'pinia';
import { computed, ref } from 'vue';
import { api, beaconSignals, streamSummary, streamTranslation } from '@/api/api';
import type { AiFeatureKey, AiStatus, AuthorshipAssessment, ReadingSignalType } from '@/api/types';
import { createMarkReadQueue, type MarkReadQueue } from '@/composables/useMarkReadOnScroll';

/** Zusammenfassung eines Artikels (FA-K.3), während des Streamens wachsend. */
export interface SummaryState {
  text: string;
  loading: boolean;
  error: string | null;
  cached: boolean;
}

/** Zustand einer KI-Funktion für Knöpfe: anzeigen, nutzbar, Grund als Tooltip. */
export interface AiFeatureState {
  /** Eingeschaltet: der Knopf erscheint */
  shown: boolean;
  /** Gerade nutzbar; sonst ist der Knopf ausgegraut */
  available: boolean;
  reason: string | null;
}

/** Übersetzung eines Artikels (FA-K.12), während des Streamens wachsend. */
export interface TranslationState {
  text: string;
  loading: boolean;
  error: string | null;
  cached: boolean;
  truncated: boolean;
  /** Übersetzung statt Original anzeigen */
  shown: boolean;
}

/** KI-Einschätzung eines Artikels */
export interface AuthorshipState {
  result: AuthorshipAssessment | null;
  loading: boolean;
  error: string | null;
}

const HIDDEN: AiFeatureState = { shown: false, available: false, reason: null };

/** Höchstzahl der Signale je Anfrage, wie im Backend */
const MAX_SIGNALS = 500;

/** Zustand der KI-Erweiterungen (Abschnitt 9). Ohne Endpunkt bleibt alles ausgeblendet. */
export const useAiStore = defineStore('ai', () => {
  const status = ref<AiStatus | null>(null);

  async function load() {
    try {
      status.value = await api.aiStatus();
    } catch {
      // Ohne Status bleiben die KI-Knöpfe ausgeblendet; alle anderen Funktionen laufen weiter
      status.value = null;
    }
  }

  function feature(key: AiFeatureKey): AiFeatureState {
    const s = status.value;
    // Vorlesen läuft im Browser und braucht weder Anbieter noch Hauptschalter (FA-K.13)
    if (!s || (!s.enabled && key !== 'readAloud')) {
      return HIDDEN;
    }
    const f = s.features[key];
    if (!f.enabled) {
      return HIDDEN;
    }
    return { shown: true, available: f.reason === null, reason: f.reason };
  }

  const enabled = computed(() => status.value?.enabled ?? false);

  const summaries = ref<Record<number, SummaryState>>({});
  const cacheChecked = new Set<number>();

  /** Zeigt eine gespeicherte Zusammenfassung sofort, ohne neuen Aufruf beim Anbieter. */
  async function loadCachedSummary(id: number) {
    if (!feature('summary').shown || cacheChecked.has(id) || summaries.value[id]) {
      return;
    }
    cacheChecked.add(id);
    try {
      const cached = await api.cachedSummary(id);
      if (cached && !summaries.value[id]) {
        summaries.value[id] = { text: cached.summary, loading: false, error: null, cached: true };
      }
    } catch {
      // Ohne gespeicherte Zusammenfassung bleibt der Knopf
    }
  }

  /** Erzeugt die Zusammenfassung gestreamt; läuft je Artikel höchstens einmal gleichzeitig. */
  function summarize(id: number) {
    if (!feature('summary').available) {
      return;
    }
    const current = summaries.value[id];
    if (current && (current.loading || (current.text && !current.error))) {
      return;
    }
    summaries.value[id] = { text: '', loading: true, error: null, cached: false };
    const state = summaries.value[id];
    streamSummary(id, {
      onDelta: (text) => {
        state.text += text;
      },
      onDone: (summary) => {
        state.text = summary.summary;
        state.cached = summary.cached;
        state.loading = false;
        void load();
      },
      onFailure: (message) => {
        state.loading = false;
        state.error = message;
        void load();
      },
    });
  }

  const translations = ref<Record<number, TranslationState>>({});
  const translationChecked = new Set<number>();

  /** Zeigt eine gespeicherte Übersetzung, ohne sie gleich einzublenden. */
  async function loadCachedTranslation(id: number) {
    if (!feature('translation').shown || translationChecked.has(id) || translations.value[id]) {
      return;
    }
    translationChecked.add(id);
    try {
      const cached = await api.cachedTranslation(id);
      if (cached && !translations.value[id]) {
        translations.value[id] = {
          text: cached.translation,
          loading: false,
          error: null,
          cached: true,
          truncated: cached.truncated,
          shown: false,
        };
      }
    } catch {
      // Ohne gespeicherte Übersetzung bleibt der Knopf
    }
  }

  /** Übersetzung zeigen; ist keine da, wird sie gestreamt erzeugt. */
  function translate(id: number) {
    const current = translations.value[id];
    if (current && (current.loading || (current.text && !current.error))) {
      current.shown = true;
      return;
    }
    if (!feature('translation').available) {
      return;
    }
    translations.value[id] = {
      text: '',
      loading: true,
      error: null,
      cached: false,
      truncated: false,
      shown: true,
    };
    const state = translations.value[id];
    streamTranslation(id, {
      onDelta: (text) => {
        state.text += text;
      },
      onDone: (result) => {
        state.text = result.translation;
        state.cached = result.cached;
        state.truncated = result.truncated;
        state.loading = false;
        void load();
      },
      onFailure: (message) => {
        state.loading = false;
        state.error = message;
        void load();
      },
    });
  }

  function showOriginal(id: number) {
    const state = translations.value[id];
    if (state) {
      state.shown = false;
    }
  }

  // Lesesignale für „Wichtig für dich“ (FA-K.9): gebündelt wie der Lesestatus, je Art eine Warteschlange
  const signalQueues = new Map<ReadingSignalType, MarkReadQueue>();
  const sentSignals = new Set<string>();

  function signalQueue(type: ReadingSignalType): MarkReadQueue {
    let queue = signalQueues.get(type);
    if (!queue) {
      const toSignals = (ids: number[]) => ids.map((articleId) => ({ articleId, type }));
      queue = createMarkReadQueue({
        send: async (ids) => {
          for (let i = 0; i < ids.length; i += MAX_SIGNALS) {
            await api.sendSignals(toSignals(ids.slice(i, i + MAX_SIGNALS)));
          }
        },
        beacon: (ids) => beaconSignals(toSignals(ids.slice(0, MAX_SIGNALS))),
        // Signale sind nicht wichtig genug für eine Fehlermeldung
        onError: () => undefined,
        intervalMs: 5000,
      });
      signalQueues.set(type, queue);
      if (typeof window !== 'undefined') {
        const created = queue;
        window.addEventListener('pagehide', () => created.flushWithBeacon());
      }
    }
    return queue;
  }

  /** Meldet ein Lesesignal, je Artikel und Art einmal; nur wenn „Wichtig für dich“ eingeschaltet ist. */
  function signal(id: number, type: ReadingSignalType) {
    if (!feature('ranking').shown) {
      return;
    }
    const key = `${type}:${id}`;
    if (sentSignals.has(key)) {
      return;
    }
    sentSignals.add(key);
    signalQueue(type).add(id);
  }

  /** KI-Einschätzung je Artikel; nur auf Knopfdruck, gespeicherte erscheinen sofort */
  const authorships = ref<Record<number, AuthorshipState>>({});
  const authorshipChecked = new Set<number>();

  async function loadCachedAuthorship(id: number) {
    if (!feature('authorship').shown || authorshipChecked.has(id) || authorships.value[id]) {
      return;
    }
    authorshipChecked.add(id);
    try {
      const cached = await api.cachedAuthorship(id);
      if (cached && !authorships.value[id]) {
        authorships.value[id] = { result: cached, loading: false, error: null };
      }
    } catch {
      // Ohne gespeicherte Einschätzung bleibt der Knopf
    }
  }

  async function assessAuthorship(id: number) {
    const current = authorships.value[id];
    if (!feature('authorship').available || current?.loading || current?.result) {
      return;
    }
    authorships.value[id] = { result: null, loading: true, error: null };
    const state = authorships.value[id];
    try {
      state.result = await api.assessAuthorship(id);
    } catch (error) {
      state.error = (error as Error).message;
    } finally {
      state.loading = false;
      void load();
    }
  }

  return {
    status,
    enabled,
    load,
    feature,
    summaries,
    loadCachedSummary,
    summarize,
    translations,
    loadCachedTranslation,
    translate,
    showOriginal,
    authorships,
    loadCachedAuthorship,
    assessAuthorship,
    signal,
  };
});

if (import.meta.hot) {
  import.meta.hot.accept(acceptHMRUpdate(useAiStore, import.meta.hot));
}
