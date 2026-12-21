<template>
  <q-dialog ref="dialogRef" :maximized="$q.screen.lt.sm" @hide="onDialogHide">
    <q-card
      class="column no-wrap"
      :style="$q.screen.lt.sm ? 'width: 100%; max-width: 100%' : 'width: 900px; max-width: 95vw'"
    >
      <q-card-section class="row items-center no-wrap q-pb-none">
        <div class="col">
          <div class="text-h6">Feed-Einstellungen</div>
          <div class="text-caption text-grey-8 ellipsis">{{ feed.title }}</div>
        </div>
        <q-btn flat round dense icon="close" aria-label="Schließen" @click="onDialogCancel" />
      </q-card-section>

      <div v-if="!draft" class="q-pa-xl flex flex-center">
        <q-spinner size="32px" />
      </div>

      <template v-else>
        <q-tabs
          v-model="tab"
          dense
          align="left"
          no-caps
          outside-arrows
          mobile-arrows
          class="text-grey-8"
          active-color="primary"
        >
          <q-tab name="general" label="Allgemein" />
          <q-tab name="content" label="Inhalt" data-test="feed-settings-tab-content" />
          <q-tab name="rewrite" label="Umschreib-Regeln" data-test="feed-settings-tab-rewrite" />
          <q-tab v-if="draft.sourceType === 'WEB'" name="web" label="Webseite" />
        </q-tabs>
        <q-separator />

        <q-card-section class="col scroll" style="max-height: 70vh">
          <q-tab-panels v-model="tab" animated keep-alive>
            <q-tab-panel name="general" class="q-pa-none">
              <div class="row q-col-gutter-md">
                <q-input
                  v-model="customTitle"
                  class="col-12 col-sm-6"
                  outlined
                  dense
                  label="Titel"
                  :placeholder="draft.title ?? feed.title"
                  hint="leer = Titel aus dem Feed"
                  maxlength="500"
                />
                <q-select
                  v-model="draft.folderId"
                  class="col-12 col-sm-6"
                  outlined
                  dense
                  emit-value
                  map-options
                  label="Feed-Ordner"
                  :options="folderOptions"
                />
                <q-select
                  v-model="draft.fetchIntervalMinutes"
                  class="col-12 col-sm-6"
                  outlined
                  dense
                  emit-value
                  map-options
                  label="Abrufintervall"
                  :options="intervalOptions"
                  data-test="feed-settings-interval"
                />
                <q-input
                  v-model="userAgent"
                  class="col-12 col-sm-6"
                  outlined
                  dense
                  label="Eigener User-Agent"
                  hint="leer = User-Agent der App"
                  maxlength="500"
                />
                <div class="col-12">
                  <q-toggle
                    v-model="draft.paused"
                    label="Abruf pausieren"
                    data-test="feed-settings-paused"
                  />
                  <div class="text-caption text-grey-8 q-ml-sm">
                    Pausierte Abos werden nur abgerufen, wenn du „Abrufen“ im Kontextmenü wählst.
                  </div>
                </div>
                <div class="col-12 text-caption text-grey-8">Adresse: {{ draft.feedUrl }}</div>
              </div>
            </q-tab-panel>

            <q-tab-panel name="content" class="q-pa-none q-gutter-y-md">
              <div>
                <q-toggle
                  v-model="draft.fullText"
                  label="Volltext laden"
                  data-test="feed-settings-full-text"
                />
                <div class="text-caption text-grey-8 q-ml-sm">
                  Lädt bei neuen Artikeln die Originalseite und übernimmt deren Haupttext. Hilft bei
                  Feeds, die nur einen Anriss liefern.
                </div>
              </div>
              <q-input
                v-model="contentSelector"
                outlined
                dense
                label="Selektor für den Haupttext"
                placeholder="article .post-content"
                hint="nur nötig, wenn die automatische Erkennung danebenliegt"
                :disable="!draft.fullText"
              />
              <q-input
                v-model="removeSelectors"
                outlined
                dense
                autogrow
                type="textarea"
                label="Elemente entfernen"
                placeholder=".ad, .newsletter-box"
                hint="CSS-Selektoren, einer je Zeile"
                data-test="feed-settings-remove"
              />
            </q-tab-panel>

            <q-tab-panel name="rewrite" class="q-pa-none">
              <div class="text-caption text-grey-8 q-mb-sm">
                Die Regeln laufen in dieser Reihenfolge, nach dem Entfernen der Elemente aus
                „Inhalt“.
              </div>
              <div
                v-for="(rule, index) in draft.rewriteRules"
                :key="index"
                class="row q-col-gutter-sm items-start q-mb-sm"
                data-test="rewrite-rule"
              >
                <q-select
                  v-model="rule.type"
                  class="col-12 col-sm-3"
                  outlined
                  dense
                  emit-value
                  map-options
                  :options="rewriteTypeOptions"
                  data-test="rewrite-rule-type"
                />
                <template v-if="rule.type === 'REMOVE'">
                  <q-input
                    v-model="rule.selector"
                    class="col"
                    outlined
                    dense
                    label="Selektor"
                    placeholder=".teaser-box"
                  />
                </template>
                <template v-else-if="rule.type === 'REPLACE'">
                  <q-select
                    v-model="rule.target"
                    class="col-12 col-sm-2"
                    outlined
                    dense
                    emit-value
                    map-options
                    :options="targetOptions"
                  />
                  <q-input
                    v-model="rule.pattern"
                    class="col-6 col-sm"
                    outlined
                    dense
                    label="Regulärer Ausdruck"
                    data-test="rewrite-rule-pattern"
                  />
                  <q-input
                    v-model="rule.replacement"
                    class="col-6 col-sm"
                    outlined
                    dense
                    label="Ersetzen durch"
                    hint="$1 für Gruppen"
                    data-test="rewrite-rule-replacement"
                  />
                </template>
                <div v-else class="col text-caption text-grey-8 q-pt-sm">
                  Setzt das Bild aus Enclosure oder media:thumbnail an den Anfang, falls es im
                  Inhalt fehlt.
                </div>
                <div class="col-auto row no-wrap">
                  <q-btn
                    flat
                    round
                    dense
                    icon="arrow_upward"
                    aria-label="Nach oben"
                    :disable="index === 0"
                    @click="move(index, -1)"
                  />
                  <q-btn
                    flat
                    round
                    dense
                    icon="arrow_downward"
                    aria-label="Nach unten"
                    :disable="index === draft.rewriteRules.length - 1"
                    @click="move(index, 1)"
                  />
                  <q-btn
                    flat
                    round
                    dense
                    icon="close"
                    aria-label="Regel entfernen"
                    @click="draft.rewriteRules.splice(index, 1)"
                  />
                </div>
              </div>
              <q-btn
                flat
                no-caps
                color="primary"
                icon="add"
                label="Regel hinzufügen"
                :disable="draft.rewriteRules.length >= 20"
                data-test="rewrite-rule-add"
                @click="addRule"
              />
            </q-tab-panel>

            <q-tab-panel v-if="draft.scraper" name="web" class="q-pa-none">
              <div class="text-caption text-grey-8 q-mb-sm">
                Selektoren für die Seite {{ draft.feedUrl }}. JavaScript auf der Seite wird nicht
                ausgeführt.
              </div>
              <ScraperFields v-model="draft.scraper" />
            </q-tab-panel>
          </q-tab-panels>

          <div v-if="preview" class="q-mt-lg" data-test="feed-settings-preview">
            <div class="text-subtitle2">Vorschau am neuesten Artikel</div>
            <div v-if="preview.fullTextRequested && !preview.fullTextLoaded" class="text-warning">
              Der Volltext konnte nicht geladen werden, es bleibt der Inhalt aus dem Feed.
            </div>
            <div class="row q-col-gutter-md q-mt-xs">
              <div v-for="side in previewSides" :key="side.label" class="col-12 col-md-6">
                <div class="text-caption text-grey-8">
                  {{ side.label
                  }}<template v-if="side.version.readingTimeMinutes">
                    · {{ side.version.readingTimeMinutes }} Min.</template
                  >
                </div>
                <q-card flat bordered class="q-pa-sm preview-box">
                  <div class="text-weight-medium q-mb-xs">
                    {{ side.version.title ?? '(ohne Titel)' }}
                  </div>
                  <!-- Inhalt ist vom Server bereinigt (FA-2.6) -->
                  <div
                    v-if="side.version.content"
                    class="article-content"
                    :data-test="`preview-${side.key}`"
                    v-html="side.version.content"
                  ></div>
                  <div v-else class="text-grey-7">(kein Inhalt)</div>
                </q-card>
              </div>
            </div>
          </div>
          <div v-if="error" class="text-negative q-mt-md" data-test="feed-settings-error">
            {{ error }}
          </div>
        </q-card-section>

        <q-separator />
        <q-card-actions class="row">
          <div class="col-12 col-sm row no-wrap">
            <q-btn
              flat
              no-caps
              icon="visibility"
              label="Vorschau"
              :loading="busy === 'preview'"
              :disable="!!busy"
              data-test="feed-settings-preview-btn"
              @click="runPreview"
            />
            <q-btn
              flat
              no-caps
              icon="replay"
              label="Auf vorhandene anwenden"
              :loading="busy === 'reprocess'"
              :disable="!!busy"
              data-test="feed-settings-reprocess"
              @click="reprocess"
            />
          </div>
          <div class="col-12 col-sm-auto row justify-end">
            <q-btn flat no-caps label="Abbrechen" :disable="!!busy" @click="onDialogCancel" />
            <q-btn
              unelevated
              no-caps
              color="primary"
              label="Speichern"
              :loading="busy === 'save'"
              :disable="!!busy"
              data-test="feed-settings-save"
              @click="save"
            />
          </div>
        </q-card-actions>
      </template>
    </q-card>
  </q-dialog>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useDialogPluginComponent, useQuasar } from 'quasar';
import { api } from '@/api/api';
import type { ApiError } from '@/api/client';
import type {
  Feed,
  FeedSettings,
  FeedSettingsPreview,
  RewriteRule,
  RewriteRuleType,
} from '@/api/types';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import ScraperFields from './ScraperFields.vue';

const props = defineProps<{ feed: Feed }>();
defineEmits([...useDialogPluginComponent.emits]);
const { dialogRef, onDialogHide, onDialogOK, onDialogCancel } = useDialogPluginComponent<{
  saved: boolean;
  reprocessed: boolean;
}>();

const $q = useQuasar();
const subscriptions = useSubscriptionsStore();
const tab = ref('general');
const draft = ref<FeedSettings | null>(null);
const preview = ref<FeedSettingsPreview | null>(null);
const error = ref<string | null>(null);
const busy = ref<'preview' | 'save' | 'reprocess' | null>(null);

/** Textfelder, die im Formular als Text und im Backend als null oder Liste erscheinen */
const customTitle = ref('');
const userAgent = ref('');
const contentSelector = ref('');
const removeSelectors = ref('');

const folderOptions = computed(() => [
  { label: 'Ohne Ordner', value: null },
  ...subscriptions.folders.map((f) => ({ label: f.name, value: f.id })),
]);

const intervalOptions = [
  { label: 'Standard (Einstellung der App)', value: null },
  { label: '15 Min.', value: 15 },
  { label: '30 Min.', value: 30 },
  { label: '1 Std.', value: 60 },
  { label: '3 Std.', value: 180 },
  { label: '6 Std.', value: 360 },
  { label: '24 Std.', value: 1440 },
];

const rewriteTypeOptions: { label: string; value: RewriteRuleType }[] = [
  { label: 'Element entfernen', value: 'REMOVE' },
  { label: 'Text ersetzen', value: 'REPLACE' },
  { label: 'Bild oben einfügen', value: 'INSERT_IMAGE' },
];

const targetOptions = [
  { label: 'Titel', value: 'TITLE' },
  { label: 'Inhalt', value: 'CONTENT' },
];

const previewSides = computed(() =>
  preview.value
    ? [
        { key: 'before', label: 'Vorher', version: preview.value.before },
        { key: 'after', label: 'Nachher', version: preview.value.after },
      ]
    : [],
);

onMounted(async () => {
  try {
    const settings = await api.feedSettings(props.feed.id);
    customTitle.value = settings.customTitle ?? '';
    userAgent.value = settings.userAgent ?? '';
    contentSelector.value = settings.contentSelector ?? '';
    removeSelectors.value = settings.removeSelectors.join('\n');
    draft.value = settings;
  } catch (e) {
    $q.notify({ type: 'negative', message: (e as ApiError).message });
    onDialogCancel();
  }
});

function blankToNull(value: string): string | null {
  return value.trim() ? value.trim() : null;
}

function current(): FeedSettings {
  const d = draft.value!;
  return {
    ...d,
    customTitle: blankToNull(customTitle.value),
    userAgent: blankToNull(userAgent.value),
    contentSelector: blankToNull(contentSelector.value),
    removeSelectors: removeSelectors.value
      .split('\n')
      .map((s) => s.trim())
      .filter((s) => s),
    rewriteRules: d.rewriteRules.map((r) => ({ ...r })),
  };
}

function addRule() {
  const rule: RewriteRule = { type: 'REMOVE', selector: '', target: 'CONTENT', pattern: '' };
  draft.value!.rewriteRules.push(rule);
}

function move(index: number, delta: number) {
  const rules = draft.value!.rewriteRules;
  const [rule] = rules.splice(index, 1);
  rules.splice(index + delta, 0, rule!);
}

async function runPreview() {
  error.value = null;
  busy.value = 'preview';
  try {
    preview.value = await api.previewFeedSettings(props.feed.id, current());
  } catch (e) {
    error.value = (e as ApiError).message;
  } finally {
    busy.value = null;
  }
}

async function persist(): Promise<boolean> {
  error.value = null;
  try {
    draft.value = await api.saveFeedSettings(props.feed.id, current());
    return true;
  } catch (e) {
    error.value = (e as ApiError).message;
    return false;
  }
}

async function save() {
  busy.value = 'save';
  const ok = await persist();
  busy.value = null;
  if (ok) {
    onDialogOK({ saved: true, reprocessed: false });
  }
}

/** Speichert und verarbeitet die vorhandenen Artikel neu (FA-E.6.4). */
function reprocess() {
  $q.dialog({
    title: 'Auf vorhandene Artikel anwenden?',
    message:
      'Die Einstellungen werden gespeichert und auf alle gespeicherten Artikel dieses Abos angewendet. ' +
      'Lesestatus, Stern und Speicherordner bleiben erhalten.' +
      (draft.value?.fullText ? ' Für die neuesten 100 Artikel wird der Volltext neu geladen.' : ''),
    cancel: { flat: true, noCaps: true, label: 'Abbrechen' },
    ok: { unelevated: true, noCaps: true, label: 'Anwenden', color: 'primary' },
  }).onOk(() => void runReprocess());
}

async function runReprocess() {
  busy.value = 'reprocess';
  try {
    if (!(await persist())) {
      return;
    }
    const result = await api.reprocessFeed(props.feed.id);
    $q.notify({ type: 'positive', message: `${result.processed} Artikel neu verarbeitet` });
    onDialogOK({ saved: true, reprocessed: true });
  } catch (e) {
    error.value = (e as ApiError).message;
  } finally {
    busy.value = null;
  }
}
</script>

<style scoped>
.preview-box {
  max-height: 320px;
  overflow: auto;
}
</style>
