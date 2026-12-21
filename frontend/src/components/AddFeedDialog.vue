<template>
  <q-dialog ref="dialogRef" :maximized="$q.screen.lt.sm && source === 'web'" @hide="onDialogHide">
    <q-card
      :style="
        $q.screen.lt.sm && source === 'web'
          ? { width: '100%', maxWidth: '100%' }
          : { width: source === 'web' ? '760px' : '520px', maxWidth: '95vw' }
      "
    >
      <q-form @submit="submit">
        <q-card-section>
          <div class="text-h6">Abo hinzufügen</div>
          <q-btn-toggle
            v-model="source"
            class="q-mt-sm"
            no-caps
            unelevated
            dense
            toggle-color="primary"
            color="grey-3"
            text-color="grey-9"
            padding="4px 12px"
            :disable="busy"
            :options="[
              { label: 'Feed oder Website', value: 'feed' },
              { label: 'Webseite ohne Feed', value: 'web' },
            ]"
            data-test="add-feed-source"
          />
          <div class="text-caption text-grey-8 q-mt-sm">
            <template v-if="source === 'feed'">
              Adresse eines RSS- oder Atom-Feeds oder einer Website, die einen Feed anbietet.
            </template>
            <template v-else>
              Die App liest die Artikel mit CSS-Selektoren aus dem HTML der Seite. JavaScript auf
              der Seite wird nicht ausgeführt: Was erst per Skript erscheint, ist nicht sichtbar.
            </template>
          </div>
        </q-card-section>
        <q-card-section class="q-pt-none q-gutter-md">
          <q-input
            v-model="url"
            autofocus
            outlined
            :label="source === 'web' ? 'Seiten-URL' : 'Adresse'"
            :placeholder="source === 'web' ? 'https://example.org/news' : 'https://example.org'"
            :error="!!error"
            :error-message="error ?? undefined"
            :disable="busy"
            data-test="add-feed-url"
          />
          <q-select
            v-model="folderId"
            outlined
            emit-value
            map-options
            label="Feed-Ordner"
            :options="folderOptions"
            :disable="busy"
          />
          <div v-if="isYouTube" class="q-mt-none">
            <q-checkbox
              v-model="excludeShorts"
              :disable="busy"
              label="Shorts weglassen"
              data-test="add-feed-no-shorts"
            />
            <div class="text-caption text-grey-8 q-pl-sm">
              YouTube-Kanal, Playlist oder Video: Die App abonniert den Feed des Kanals bzw. der
              Playlist. Er enthält die 15 neuesten Videos.
            </div>
          </div>
          <div v-if="source === 'feed' && candidates.length">
            <div class="text-subtitle2 q-mb-xs">Auf dieser Seite gibt es mehrere Feeds:</div>
            <q-option-group v-model="candidate" :options="candidateOptions" type="radio" />
          </div>
          <template v-if="source === 'web'">
            <ScraperFields v-model="scraper" :disable="busy" />
            <WebPreviewTable v-if="preview" :preview="preview" />
          </template>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn
            v-if="source === 'web'"
            flat
            no-caps
            icon="visibility"
            label="Vorschau"
            :loading="previewing"
            :disable="busy"
            data-test="add-feed-preview"
            @click="runPreview"
          />
          <q-space />
          <q-btn flat no-caps label="Abbrechen" :disable="busy" @click="onDialogCancel" />
          <q-btn
            unelevated
            no-caps
            color="primary"
            type="submit"
            :loading="busy && !previewing"
            :disable="busy"
            :label="
              candidates.length && source === 'feed' ? 'Ausgewählten Feed abonnieren' : 'Abonnieren'
            "
            data-test="add-feed-submit"
          />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useDialogPluginComponent, useQuasar } from 'quasar';
import { api } from '@/api/api';
import type { ApiError } from '@/api/client';
import type { Feed, FeedCandidate, ScraperConfig, WebPreview } from '@/api/types';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import ScraperFields from './ScraperFields.vue';
import WebPreviewTable from './WebPreviewTable.vue';

const props = defineProps<{ folderId?: number | null; initialUrl?: string }>();
defineEmits([...useDialogPluginComponent.emits]);
const { dialogRef, onDialogHide, onDialogOK, onDialogCancel } = useDialogPluginComponent<Feed>();

const $q = useQuasar();
const subscriptions = useSubscriptionsStore();
const source = ref<'feed' | 'web'>('feed');
const url = ref(props.initialUrl ?? '');
const folderId = ref<number | null>(props.folderId ?? null);
const error = ref<string | null>(null);
const busy = ref(false);
const previewing = ref(false);
const candidates = ref<FeedCandidate[]>([]);
const candidate = ref<string | null>(null);
const scraper = ref<ScraperConfig>({
  itemSelector: '',
  titleSelector: '',
  linkSelector: '',
  dateSelector: '',
  dateFormat: '',
  summarySelector: '',
  imageSelector: '',
});
const preview = ref<WebPreview | null>(null);
const excludeShorts = ref(false);
/** YouTube-Adressen werden zum Feed des Kanals oder der Playlist */
const isYouTube = computed(
  () =>
    source.value === 'feed' &&
    /^\s*(https?:\/\/)?([a-z0-9-]+\.)*(youtube\.com|youtu\.be)(\/|$)/i.test(url.value),
);

watch(source, () => {
  error.value = null;
  candidates.value = [];
});

const folderOptions = computed(() => [
  { label: 'Ohne Ordner', value: null },
  ...subscriptions.folders.map((f) => ({ label: f.name, value: f.id })),
]);

const candidateOptions = computed(() =>
  candidates.value.map((c) => ({
    label: `${c.title} (${c.type.toUpperCase()}) – ${c.url}`,
    value: c.url,
  })),
);

/** Felder ohne Leerraum, leere als null */
function cleanScraper(): ScraperConfig {
  const clean = (v: string | null | undefined) => (v && v.trim() ? v.trim() : null);
  const s = scraper.value;
  return {
    itemSelector: s.itemSelector.trim(),
    titleSelector: s.titleSelector.trim(),
    linkSelector: s.linkSelector.trim(),
    dateSelector: clean(s.dateSelector),
    dateFormat: clean(s.dateFormat),
    summarySelector: clean(s.summarySelector),
    imageSelector: clean(s.imageSelector),
  };
}

/** FA-E.5.2: die ersten zehn erkannten Einträge vor dem Speichern */
async function runPreview() {
  if (!url.value.trim()) {
    error.value = 'Bitte eine Adresse angeben.';
    return;
  }
  error.value = null;
  busy.value = true;
  previewing.value = true;
  try {
    preview.value = await api.webPreview(url.value.trim(), cleanScraper());
  } catch (e) {
    preview.value = null;
    error.value = (e as ApiError).message;
  } finally {
    busy.value = false;
    previewing.value = false;
  }
}

async function submit() {
  const target =
    source.value === 'feed' && candidates.value.length && candidate.value
      ? candidate.value
      : url.value;
  if (!target.trim()) {
    error.value = 'Bitte eine Adresse angeben.';
    return;
  }
  error.value = null;
  busy.value = true;
  try {
    const feed =
      source.value === 'web'
        ? await api.createFeed(target.trim(), folderId.value, cleanScraper())
        : await api.createFeed(
            target.trim(),
            folderId.value,
            undefined,
            isYouTube.value && excludeShorts.value,
          );
    onDialogOK(feed);
  } catch (e) {
    const apiError = e as ApiError;
    if (
      source.value === 'feed' &&
      apiError.status === 409 &&
      apiError.problem?.candidates?.length
    ) {
      // FA-1.1: Bei mehreren Treffern wählt der Nutzer einen aus
      candidates.value = apiError.problem.candidates;
      candidate.value = candidates.value[0]?.url ?? null;
    } else {
      error.value = apiError.message;
    }
  } finally {
    busy.value = false;
  }
}
</script>
