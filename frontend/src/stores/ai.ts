import { defineStore, acceptHMRUpdate } from 'pinia';
import { computed, ref } from 'vue';
import { api, streamSummary } from '@/api/api';
import type { AiFeatureKey, AiStatus } from '@/api/types';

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

const HIDDEN: AiFeatureState = { shown: false, available: false, reason: null };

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
    if (!s || !s.enabled) {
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

  return { status, enabled, load, feature, summaries, loadCachedSummary, summarize };
});

if (import.meta.hot) {
  import.meta.hot.accept(acceptHMRUpdate(useAiStore, import.meta.hot));
}
