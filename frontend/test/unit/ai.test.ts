import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import type { AiStatus } from '@/api/types';
import type { SummaryStreamHandlers } from '@/api/api';

const apiMock = vi.hoisted(() => ({
  aiStatus: vi.fn(),
  cachedSummary: vi.fn(),
  cachedTranslation: vi.fn(),
  sendSignals: vi.fn(),
}));
const streamMock = vi.hoisted(() => vi.fn());
const translationMock = vi.hoisted(() => vi.fn());

vi.mock('@/api/api', () => ({
  api: apiMock,
  streamSummary: streamMock,
  streamTranslation: translationMock,
  beaconSignals: vi.fn(() => true),
}));

import { useAiStore } from '@/stores/ai';

function status(overrides: Partial<AiStatus> = {}): AiStatus {
  const off = { enabled: false, reason: 'Funktion: in den KI-Einstellungen ausgeschaltet.' };
  return {
    enabled: true,
    features: {
      embeddings: { enabled: true, reason: null },
      summary: { enabled: true, reason: null },
      duplicates: off,
      semanticSearch: { enabled: true, reason: 'Kein Embedding-Modell eingestellt.' },
      similar: off,
      folderSuggestions: off,
      digest: off,
      ranking: off,
      ask: off,
      filterRules: off,
      translation: { enabled: true, reason: null },
      readAloud: { enabled: true, reason: null },
      videoSummaries: off,
      authorship: off,
    },
    restartRequired: false,
    embeddings: { done: 0, total: 0, running: false, error: null },
    usage: {
      chatRequests: 0,
      dailyChatLimit: 200,
      embeddingRequests: 0,
      tokensIn: 0,
      tokensOut: 0,
    },
    outputLanguage: 'de',
    ranking: { positives: 0, negatives: 0, minPositives: 50, trainedAt: null },
    ...overrides,
  };
}

describe('KI-Store', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    apiMock.aiStatus.mockReset();
    apiMock.cachedSummary.mockReset();
    apiMock.cachedTranslation.mockReset();
    apiMock.sendSignals.mockReset();
    streamMock.mockReset();
    translationMock.mockReset();
  });

  it('zeigt Vorlesen auch ohne Hauptschalter', async () => {
    const ai = useAiStore();
    apiMock.aiStatus.mockResolvedValue(status({ enabled: false }));
    await ai.load();
    expect(ai.feature('translation').shown).toBe(false);
    expect(ai.feature('readAloud')).toEqual({ shown: true, available: true, reason: null });
  });

  it('übersetzt gestreamt, zeigt gespeicherte erst auf Knopfdruck und wechselt zum Original', async () => {
    const ai = useAiStore();
    apiMock.aiStatus.mockResolvedValue(status());
    await ai.load();
    apiMock.cachedTranslation.mockResolvedValue({
      translation: 'Titel\n\nText',
      model: 'm',
      createdAt: '',
      cached: true,
      truncated: false,
    });
    await ai.loadCachedTranslation(1);
    expect(ai.translations[1]).toMatchObject({ text: 'Titel\n\nText', shown: false });
    ai.translate(1);
    expect(translationMock).not.toHaveBeenCalled();
    expect(ai.translations[1]?.shown).toBe(true);
    ai.showOriginal(1);
    expect(ai.translations[1]?.shown).toBe(false);

    translationMock.mockImplementation(
      (_id: number, h: { onDelta: (t: string) => void; onDone: (r: unknown) => void }) => {
        h.onDelta('Neu');
        h.onDone({ translation: 'Neu', model: 'm', createdAt: '', cached: false, truncated: true });
        return () => undefined;
      },
    );
    ai.translate(2);
    expect(ai.translations[2]).toMatchObject({
      text: 'Neu',
      loading: false,
      truncated: true,
      shown: true,
    });
  });

  it('sammelt Lesesignale nur bei eingeschalteter Funktion, je Artikel und Art einmal', async () => {
    vi.useFakeTimers();
    try {
      const ai = useAiStore();
      apiMock.aiStatus.mockResolvedValue(status());
      apiMock.sendSignals.mockResolvedValue({ recorded: 1 });
      await ai.load();
      ai.signal(1, 'EXPAND');
      await vi.advanceTimersByTimeAsync(6000);
      expect(apiMock.sendSignals).not.toHaveBeenCalled();

      apiMock.aiStatus.mockResolvedValue(
        status({
          features: {
            ...status().features,
            ranking: { enabled: true, reason: 'Noch zu wenige Signale' },
          },
        }),
      );
      await ai.load();
      ai.signal(1, 'EXPAND');
      ai.signal(1, 'EXPAND');
      ai.signal(2, 'EXPAND');
      ai.signal(1, 'SKIPPED');
      await vi.advanceTimersByTimeAsync(6000);
      const sent = apiMock.sendSignals.mock.calls.flatMap((c) => c[0] as unknown[]);
      expect(sent).toEqual(
        expect.arrayContaining([
          { articleId: 1, type: 'EXPAND' },
          { articleId: 2, type: 'EXPAND' },
          { articleId: 1, type: 'SKIPPED' },
        ]),
      );
      expect(sent).toHaveLength(3);
    } finally {
      vi.useRealTimers();
    }
  });

  it('blendet ohne Endpunkt alles aus und graut Knöpfe mit Grund aus', async () => {
    const ai = useAiStore();
    apiMock.aiStatus.mockResolvedValue(status({ enabled: false }));
    await ai.load();
    expect(ai.feature('summary')).toEqual({ shown: false, available: false, reason: null });

    apiMock.aiStatus.mockResolvedValue(status());
    await ai.load();
    expect(ai.feature('summary')).toEqual({ shown: true, available: true, reason: null });
    expect(ai.feature('semanticSearch')).toEqual({
      shown: true,
      available: false,
      reason: 'Kein Embedding-Modell eingestellt.',
    });
    expect(ai.feature('digest').shown).toBe(false);

    apiMock.aiStatus.mockRejectedValue(new Error('offline'));
    await ai.load();
    expect(ai.feature('summary').shown).toBe(false);
  });

  it('streamt die Zusammenfassung einmal und zeigt gespeicherte sofort', async () => {
    const ai = useAiStore();
    apiMock.aiStatus.mockResolvedValue(status());
    await ai.load();

    apiMock.cachedSummary.mockResolvedValue({
      summary: '- Gespeichert',
      model: 'm',
      createdAt: '2026-12-01T10:00:00Z',
      cached: true,
    });
    await ai.loadCachedSummary(1);
    await ai.loadCachedSummary(1);
    expect(apiMock.cachedSummary).toHaveBeenCalledTimes(1);
    expect(ai.summaries[1]?.text).toBe('- Gespeichert');
    ai.summarize(1);
    expect(streamMock).not.toHaveBeenCalled();

    let handlers: SummaryStreamHandlers | undefined;
    streamMock.mockImplementation((_id: number, h: SummaryStreamHandlers) => {
      handlers = h;
      return () => undefined;
    });
    ai.summarize(2);
    ai.summarize(2);
    expect(streamMock).toHaveBeenCalledTimes(1);
    handlers?.onDelta('- Erster');
    handlers?.onDelta(' Punkt');
    expect(ai.summaries[2]).toMatchObject({ text: '- Erster Punkt', loading: true });
    handlers?.onDone({ summary: '- Erster Punkt', model: 'm', createdAt: '', cached: false });
    expect(ai.summaries[2]).toMatchObject({ loading: false, error: null });

    streamMock.mockImplementation((_id: number, h: SummaryStreamHandlers) => {
      h.onFailure('Tageslimit erreicht');
      return () => undefined;
    });
    ai.summarize(3);
    expect(ai.summaries[3]).toMatchObject({ loading: false, error: 'Tageslimit erreicht' });
    // Nach einem Fehler geht ein neuer Versuch
    ai.summarize(3);
    expect(streamMock).toHaveBeenCalledTimes(3);
  });
});
