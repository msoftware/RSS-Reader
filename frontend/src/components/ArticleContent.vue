<template>
  <div class="q-px-md q-pb-md">
    <div class="row items-center q-gutter-xs q-py-sm" role="toolbar" aria-label="Artikelaktionen">
      <q-btn
        flat
        dense
        no-caps
        :icon="article.starred ? 'star' : 'star_border'"
        :color="article.starred ? 'amber-9' : undefined"
        :label="article.starred ? 'Stern entfernen' : 'Stern'"
        @click.stop="articles.toggleStar(article.id)"
      />
      <q-btn
        flat
        dense
        no-caps
        :icon="article.saveFolderIds.length ? 'bookmark' : 'bookmark_border'"
        label="Speichern in …"
        @click.stop="actions.openSaveDialog(article.id)"
      />
      <q-btn
        flat
        dense
        no-caps
        :icon="article.read ? 'mark_email_unread' : 'drafts'"
        :label="article.read ? 'Als ungelesen markieren' : 'Als gelesen markieren'"
        @click.stop="articles.toggleRead(article.id)"
      />
      <div v-if="summaryFeature.shown && !summary && !videoMode">
        <q-btn
          flat
          dense
          no-caps
          icon="auto_awesome"
          label="Zusammenfassen"
          :disable="!summaryFeature.available"
          data-test="ai-summarize"
          @click.stop="ai.summarize(article.id)"
        />
        <q-tooltip>{{ summaryFeature.reason ?? 'Kernpunkte mit KI zusammenfassen (z)' }}</q-tooltip>
      </div>
      <div v-if="embedUrl">
        <q-btn
          flat
          dense
          no-caps
          :icon="playing ? 'stop_circle' : 'play_circle'"
          :label="playing ? 'Video schließen' : 'Abspielen'"
          data-test="video-play"
          @click.stop="togglePlayer()"
        />
        <q-tooltip>{{
          playing ? 'Player schließen' : 'Video hier abspielen (lädt den Player von YouTube)'
        }}</q-tooltip>
      </div>
      <div v-if="videoMode && !video?.summary">
        <q-btn
          flat
          dense
          no-caps
          icon="smart_display"
          label="Video zusammenfassen"
          :loading="videoBusy"
          :disable="!videoFeature.available"
          data-test="video-summarize"
          @click.stop="summarizeVideo()"
        />
        <q-tooltip>
          {{ videoFeature.reason ?? 'Transkript holen und mit KI zusammenfassen' }}
        </q-tooltip>
      </div>
      <q-btn
        v-if="videoMode && video?.status === 'OK'"
        flat
        dense
        no-caps
        icon="subtitles"
        :label="transcriptShown ? 'Transkript ausblenden' : 'Transkript'"
        data-test="video-transcript"
        @click.stop="toggleTranscript()"
      />
      <q-btn
        v-if="translation?.shown"
        flat
        dense
        no-caps
        icon="undo"
        label="Original zeigen"
        data-test="ai-show-original"
        @click.stop="ai.showOriginal(article.id)"
      />
      <div v-else-if="canTranslate">
        <q-btn
          flat
          dense
          no-caps
          icon="translate"
          label="Übersetzen"
          :disable="!translationFeature.available && !translation"
          data-test="ai-translate"
          @click.stop="ai.translate(article.id)"
        />
        <q-tooltip>{{
          translation
            ? 'Gespeicherte Übersetzung zeigen'
            : (translationFeature.reason ?? `Aus dem ${languageName} übersetzen`)
        }}</q-tooltip>
      </div>
      <div v-if="authorshipButtonShown">
        <q-btn
          flat
          dense
          no-caps
          icon="psychology_alt"
          label="KI-Text prüfen"
          :loading="authorship?.loading"
          :disable="!authorshipFeature.available"
          data-test="ai-authorship"
          @click.stop="ai.assessAuthorship(article.id)"
        />
        <q-tooltip>{{
          authorshipFeature.reason ??
          'Einschätzen, wie wahrscheinlich eine KI den Text geschrieben hat'
        }}</q-tooltip>
      </div>
      <q-btn
        v-if="readAloudShown"
        flat
        dense
        no-caps
        :icon="speaking ? 'stop' : 'volume_up'"
        :label="speaking ? 'Vorlesen beenden' : 'Vorlesen'"
        :disable="!speaking && !readText"
        data-test="read-aloud"
        @click.stop="toggleReadAloud"
      />
      <q-btn
        v-if="actions.currentSaveFolderId.value !== null"
        flat
        dense
        no-caps
        icon="bookmark_remove"
        label="Aus Ordner entfernen"
        @click.stop="actions.removeFromCurrentFolder(article.id)"
      />
      <template v-if="article.origin === 'PAGE'">
        <q-btn
          flat
          dense
          no-caps
          icon="refresh"
          label="Erneut laden"
          :loading="refetching"
          data-test="page-refetch"
          @click.stop="refetch"
        />
        <q-btn
          flat
          dense
          no-caps
          icon="delete"
          label="Seite löschen"
          data-test="page-delete"
          @click.stop="removePage"
        />
      </template>
      <q-btn
        v-else
        flat
        dense
        no-caps
        icon="rule"
        label="Regel erstellen"
        data-test="create-rule"
        @click.stop="actions.createRule(article)"
      />
      <q-btn
        v-if="article.link"
        flat
        dense
        no-caps
        icon="open_in_new"
        label="Original öffnen"
        :href="article.link"
        target="_blank"
        rel="noopener noreferrer"
        @click.stop="articles.openedOriginal(article.id)"
      />
    </div>
    <q-banner
      v-if="article.fetchFailed"
      dense
      rounded
      class="bg-orange-1 text-orange-10 q-mb-sm"
      data-test="page-fetch-failed"
    >
      <template #avatar><q-icon name="warning" color="orange-9" /></template>
      Die Seite ließ sich beim Speichern nicht laden. „Erneut laden“ versucht es noch einmal.
    </q-banner>
    <div v-if="playing && embedUrl" class="video-player q-mb-sm" data-test="video-player">
      <iframe
        :src="embedUrl"
        :title="`Video: ${article.title}`"
        allow="autoplay; encrypted-media; picture-in-picture; fullscreen"
        allowfullscreen
        referrerpolicy="strict-origin-when-cross-origin"
        sandbox="allow-scripts allow-same-origin allow-presentation allow-popups allow-popups-to-escape-sandbox"
      ></iframe>
    </div>
    <AiSummary
      v-if="videoState"
      :state="videoState"
      title="Video-Zusammenfassung"
      icon="smart_display"
      :hint="video?.summary && !videoBusy ? 'aus dem Transkript' : undefined"
      test-id="video-summary"
    />
    <div
      v-if="transcriptShown"
      class="video-transcript q-pa-sm q-mb-sm rounded-borders text-body2"
      data-test="video-transcript-text"
    >
      <div class="text-caption text-grey-8 q-mb-xs">
        Transkript{{ transcript?.language ? ` (${transcript.language})` : '' }}
      </div>
      <div v-if="transcriptError" class="text-negative">{{ transcriptError }}</div>
      <q-spinner-dots v-else-if="!transcript" size="18px" />
      <template v-else>{{ transcript.text }}</template>
    </div>
    <AiSummary v-if="summary" :state="summary" />
    <div
      v-if="translation?.shown"
      class="ai-translation q-pa-sm q-mb-sm rounded-borders"
      data-test="ai-translation"
      aria-live="polite"
    >
      <div class="row items-center text-caption text-grey-8 q-mb-xs">
        <q-icon name="translate" size="16px" class="q-mr-xs" />
        <span>Übersetzung</span>
        <q-spinner-dots v-if="translation.loading" size="18px" class="q-ml-sm" />
        <span v-else-if="translation.cached" class="q-ml-xs">(gespeichert)</span>
      </div>
      <div v-if="translation.error" class="text-negative" data-test="ai-translation-error">
        {{ translation.error }}
      </div>
      <template v-else>
        <div v-if="translated.title" class="text-subtitle1 text-weight-medium q-mb-xs">
          {{ translated.title }}
        </div>
        <!-- Allowlist-bereinigt in splitTranslation, fertige Übersetzungen auch im Backend -->
        <div
          v-if="translated.html"
          class="article-content"
          data-test="ai-translation-html"
          v-html="translated.html"
        ></div>
        <p v-for="(paragraph, i) in translated.paragraphs" :key="i" class="q-my-xs pre-line">
          {{ paragraph }}
        </p>
        <div v-if="translation.truncated" class="text-caption text-grey-8 q-mt-xs">
          Nur der Anfang des Artikels wurde übersetzt.
        </div>
      </template>
    </div>
    <div
      v-if="authorship?.result || authorship?.error"
      class="ai-authorship q-pa-sm q-mb-sm rounded-borders"
      data-test="ai-authorship-result"
    >
      <div v-if="authorship.error" class="text-negative">{{ authorship.error }}</div>
      <template v-else-if="authorship.result">
        <div class="row items-center q-gutter-sm">
          <q-chip
            dense
            square
            :color="AUTHORSHIP_LEVELS[authorship.result.level].color"
            text-color="white"
            icon="psychology_alt"
            class="q-ml-none"
            data-test="ai-authorship-level"
          >
            {{ AUTHORSHIP_LEVELS[authorship.result.level].label }} ·
            {{ authorship.result.probability }} %
          </q-chip>
          <span v-if="authorship.result.summary">{{ authorship.result.summary }}</span>
        </div>
        <div
          v-if="authorship.result.aiSignals.length || authorship.result.humanSignals.length"
          class="row q-col-gutter-md q-mt-xs text-body2"
        >
          <div v-if="authorship.result.aiSignals.length" class="col-12 col-sm-6">
            <div class="text-caption text-grey-8">Spricht für KI</div>
            <ul class="q-my-none q-pl-md">
              <li v-for="(s, i) in authorship.result.aiSignals" :key="i">{{ s }}</li>
            </ul>
          </div>
          <div v-if="authorship.result.humanSignals.length" class="col-12 col-sm-6">
            <div class="text-caption text-grey-8">Spricht für einen Menschen</div>
            <ul class="q-my-none q-pl-md">
              <li v-for="(s, i) in authorship.result.humanSignals" :key="i">{{ s }}</li>
            </ul>
          </div>
        </div>
        <div class="text-caption text-grey-8 q-mt-xs">
          Einschätzung von {{ authorship.result.model }} anhand von
          {{ authorship.result.words.toLocaleString('de-DE') }} Wörtern{{
            authorship.result.excerptOnly ? ' (nur der Anriss aus dem Feed)' : ''
          }}. Solche Einschätzungen sind unsicher: Auch Menschen schreiben formelhaft, und KI-Texte
          werden oft überarbeitet.
        </div>
      </template>
    </div>
    <div v-if="article.cluster?.sources.length" class="text-caption text-grey-8 q-mb-sm">
      Dieselbe Meldung auch bei:
      <template v-for="(source, i) in article.cluster.sources" :key="source.id">
        <span v-if="i > 0">, </span>
        <a
          v-if="source.link"
          :href="source.link"
          target="_blank"
          rel="noopener noreferrer"
          @click.stop
          >{{ source.feedTitle }}</a
        >
        <span v-else>{{ source.feedTitle }}</span>
      </template>
    </div>
    <div v-if="detail === undefined" class="q-py-sm">
      <q-skeleton type="text" width="90%" />
      <q-skeleton type="text" width="80%" />
      <q-skeleton type="text" width="85%" />
    </div>
    <!-- Inhalt ist im Backend mit jsoup bereinigt (FA-2.6) -->
    <template v-else-if="!translation?.shown || translation.error">
      <div v-if="detail?.content" class="article-content" v-html="detail.content"></div>
      <div v-else class="text-grey-8">Dieser Artikel hat keinen Inhalt.</div>
    </template>
    <SimilarArticles v-if="similarFeature.available" :article-id="article.id" />
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { useQuasar } from 'quasar';
import type { ArticleListItem, VideoTranscript } from '@/api/types';
import { api } from '@/api/api';
import { useArticlesStore } from '@/stores/articles';
import { useArticleActions } from '@/composables/useArticleActions';
import { useAiStore, type SummaryState } from '@/stores/ai';
import AiSummary from '@/components/AiSummary.vue';
import SimilarArticles from '@/components/SimilarArticles.vue';
import { useReadAloud } from '@/composables/useReadAloud';
import { htmlToSpeechText } from '@/utils/speech';
import { splitTranslation } from '@/utils/translation';
import { playingVideoArticleId, youtubeEmbedUrl } from '@/utils/youtube';

const props = defineProps<{ article: ArticleListItem }>();
const articles = useArticlesStore();
const actions = useArticleActions();

const detail = computed(() => articles.details[props.article.id]);
const $q = useQuasar();
const refetching = ref(false);
const ai = useAiStore();
const summaryFeature = computed(() => ai.feature('summary'));
const similarFeature = computed(() => ai.feature('similar'));
const summary = computed(() => ai.summaries[props.article.id]);

// YouTube: Zusammenfassung des Transkripts, im Hintergrund oder auf Knopfdruck
const videoFeature = computed(() => ai.feature('videoSummaries'));
const video = computed(() => detail.value?.video ?? null);
const videoMode = computed(() => !!video.value && videoFeature.value.shown);
const videoBusy = ref(false);

// Eingebetteter Player: erst auf Klick, damit beim Lesen keine Anfrage an YouTube geht
const embedUrl = computed(() => youtubeEmbedUrl(video.value?.videoId));
const playing = computed(() => playingVideoArticleId.value === props.article.id);

function togglePlayer() {
  if (playing.value) {
    playingVideoArticleId.value = null;
    return;
  }
  playingVideoArticleId.value = props.article.id;
  articles.openedOriginal(props.article.id);
}

onBeforeUnmount(() => {
  if (playing.value) {
    playingVideoArticleId.value = null;
  }
});
const videoError = ref<string | null>(null);
const videoState = computed<SummaryState | null>(() => {
  const v = video.value;
  if (!videoMode.value || !v) {
    return null;
  }
  if (videoBusy.value) {
    return { text: '', loading: true, error: null, cached: false };
  }
  if (videoError.value) {
    return { text: '', loading: false, error: videoError.value, cached: false };
  }
  if (v.summary) {
    return { text: v.summary, loading: false, error: null, cached: true };
  }
  if (v.status && v.error) {
    return { text: '', loading: false, error: v.error, cached: false };
  }
  return null;
});
const transcriptShown = ref(false);
const transcript = ref<VideoTranscript | null>(null);
const transcriptError = ref<string | null>(null);

async function summarizeVideo(again = false) {
  const id = props.article.id;
  videoBusy.value = true;
  videoError.value = null;
  try {
    const result = await api.summarizeVideo(id, again);
    const d = articles.details[id];
    if (d) {
      d.video = result;
    }
  } catch (error) {
    videoError.value = (error as Error).message;
  } finally {
    videoBusy.value = false;
  }
}

async function toggleTranscript() {
  transcriptShown.value = !transcriptShown.value;
  if (!transcriptShown.value || transcript.value) {
    return;
  }
  transcriptError.value = null;
  try {
    transcript.value = await api.videoTranscript(props.article.id);
  } catch (error) {
    transcriptError.value = (error as Error).message;
  }
}

// Übersetzung (FA-K.12): nur bei erkannter fremder Sprache
const translationFeature = computed(() => ai.feature('translation'));
const authorshipFeature = computed(() => ai.feature('authorship'));
const authorship = computed(() => ai.authorships[props.article.id]);
/** Videos haben nur eine Beschreibung; dafür gibt es keine sinnvolle Einschätzung */
const authorshipButtonShown = computed(
  () => authorshipFeature.value.shown && !videoMode.value && !authorship.value?.result,
);
const AUTHORSHIP_LEVELS = {
  low: { label: 'Eher von Menschen', color: 'positive' },
  unclear: { label: 'Unklar', color: 'grey-7' },
  high: { label: 'Eher KI', color: 'deep-orange-8' },
} as const;

watch(
  () => [props.article.id, authorshipFeature.value.shown] as const,
  ([id, shown]) => {
    if (shown) {
      void ai.loadCachedAuthorship(id);
    }
  },
  { immediate: true },
);
const translation = computed(() => ai.translations[props.article.id]);
const outputLanguage = computed(() => ai.status?.outputLanguage ?? null);
const canTranslate = computed(() => {
  const language = detail.value?.language;
  return (
    translationFeature.value.shown &&
    !!language &&
    !!outputLanguage.value &&
    language !== outputLanguage.value
  );
});
const LANGUAGE_NAMES: Record<string, string> = {
  de: 'Deutschen',
  en: 'Englischen',
  fr: 'Französischen',
  es: 'Spanischen',
  it: 'Italienischen',
  nl: 'Niederländischen',
  pt: 'Portugiesischen',
  pl: 'Polnischen',
  sv: 'Schwedischen',
  da: 'Dänischen',
};
const languageName = computed(() => LANGUAGE_NAMES[detail.value?.language ?? ''] ?? 'Original');
/** Erste Zeile ist der übersetzte Titel, danach HTML (ältere Übersetzungen: Absätze) */
const translated = computed(() => splitTranslation(translation.value?.text ?? ''));

watch(
  () => [props.article.id, translationFeature.value.shown] as const,
  ([id, shown]) => {
    if (shown) {
      void ai.loadCachedTranslation(id);
    }
  },
  { immediate: true },
);

// Vorlesen (FA-K.13): im Browser, die Übersetzung, wenn sie gezeigt wird
const readAloud = useReadAloud();
const readAloudShown = computed(() => readAloud.supported && ai.feature('readAloud').shown);
const speaking = computed(() => readAloud.speakingId.value === props.article.id);
const readText = computed(() => {
  const t = translation.value;
  if (t?.shown && !t.loading && !t.error && t.text) {
    const { title, html, paragraphs } = translated.value;
    const body = html ? htmlToSpeechText(html) : paragraphs.join('\n\n');
    return [title, body].filter((s) => s.trim()).join('\n');
  }
  const content = detail.value?.content;
  const body = content ? htmlToSpeechText(content) : (props.article.summary ?? '');
  return [props.article.title ?? '', body].filter((s) => s.trim()).join('\n');
});

function toggleReadAloud() {
  if (speaking.value) {
    readAloud.stop();
    return;
  }
  const t = translation.value;
  const lang = t?.shown && !t.error ? outputLanguage.value : (detail.value?.language ?? null);
  readAloud.speak(props.article.id, readText.value, lang);
}

onBeforeUnmount(() => {
  if (speaking.value) {
    readAloud.stop();
  }
});

// Gespeicherte Zusammenfassung erscheint beim Öffnen sofort (FA-K.3)
watch(
  () => [props.article.id, summaryFeature.value.shown] as const,
  ([id, shown]) => {
    if (shown) {
      void ai.loadCachedSummary(id);
    }
  },
  { immediate: true },
);

/** FA-E.4.4: gespeicherte Seite erneut laden */
async function refetch() {
  refetching.value = true;
  try {
    await articles.refetchPage(props.article.id);
    $q.notify({ type: 'positive', message: 'Seite neu geladen', timeout: 1500 });
  } catch (error) {
    $q.notify({ type: 'negative', message: (error as Error).message });
  } finally {
    refetching.value = false;
  }
}

function removePage() {
  $q.dialog({
    title: 'Seite löschen?',
    message: `„${props.article.title ?? props.article.link ?? ''}“ wird auch aus allen Speicherordnern entfernt.`,
    cancel: { label: 'Abbrechen', flat: true, noCaps: true },
    ok: { label: 'Löschen', color: 'negative', unelevated: true, noCaps: true },
  }).onOk(() => {
    articles.deletePage(props.article.id).then(
      () => $q.notify({ type: 'positive', message: 'Seite gelöscht', timeout: 1500 }),
      (error: unknown) => $q.notify({ type: 'negative', message: (error as Error).message }),
    );
  });
}
</script>

<style scoped>
.video-player {
  position: relative;
  width: 100%;
  max-width: 960px;
  aspect-ratio: 16 / 9;
  background: #000;
  border-radius: 4px;
  overflow: hidden;
}
.video-player iframe {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  border: 0;
}
.ai-authorship {
  background: rgba(127, 127, 127, 0.08);
  border-left: 3px solid #9a9996;
}
.ai-translation {
  background: rgba(38, 162, 105, 0.06);
  border-left: 3px solid #26a269;
}
.body--dark .ai-translation {
  background: rgba(87, 227, 137, 0.08);
  border-left-color: #57e389;
}
.pre-line {
  white-space: pre-line;
}
.video-transcript {
  max-height: 320px;
  overflow-y: auto;
  background: rgba(0, 0, 0, 0.03);
  border-left: 3px solid #9a9996;
}
.body--dark .video-transcript {
  background: rgba(255, 255, 255, 0.05);
}
</style>
