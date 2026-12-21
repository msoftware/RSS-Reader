<template>
  <q-page padding>
    <div style="max-width: 720px" class="q-mx-auto">
      <div class="row items-center q-mb-md">
        <q-btn
          flat
          round
          dense
          icon="arrow_back"
          aria-label="Zurück"
          class="q-mr-sm"
          @click="back"
        />
        <h1 class="text-h5 q-my-none">Einstellungen</h1>
      </div>

      <q-card flat bordered class="q-mb-md">
        <q-card-section>
          <div class="text-subtitle1 text-weight-medium q-mb-sm">Lesen</div>
          <q-toggle
            :model-value="settings.settings.autoMarkRead"
            label="Artikel beim Scrollen automatisch als gelesen markieren"
            @update:model-value="save({ autoMarkRead: $event })"
          />
          <q-toggle
            :model-value="settings.settings.darkMode"
            label="Dunkles Farbschema"
            @update:model-value="save({ darkMode: $event })"
          />
          <q-toggle
            :model-value="settings.settings.showVideoDuration"
            label="Bei Videos die Laufzeit statt der Lesezeit zeigen"
            data-test="show-video-duration"
            @update:model-value="save({ showVideoDuration: $event })"
          />
          <div class="row q-col-gutter-md q-mt-xs">
            <q-select
              class="col-12 col-sm-6"
              :model-value="settings.settings.viewMode"
              outlined
              dense
              emit-value
              map-options
              label="Ansicht"
              :options="[
                { label: 'Erweitert', value: 'expanded' },
                { label: 'Kompakt', value: 'compact' },
              ]"
              @update:model-value="save({ viewMode: $event })"
            />
            <q-select
              class="col-12 col-sm-6"
              :model-value="settings.settings.sortOrder"
              outlined
              dense
              emit-value
              map-options
              label="Sortierung"
              :options="sortOptions"
              @update:model-value="save({ sortOrder: $event })"
            />
          </div>
        </q-card-section>
      </q-card>

      <q-card flat bordered class="q-mb-md">
        <q-card-section>
          <div class="text-subtitle1 text-weight-medium q-mb-sm">Abruf und Aufbewahrung</div>
          <q-form class="q-gutter-md" @submit="saveNumbers">
            <q-input
              v-model.number="refreshInterval"
              type="number"
              outlined
              dense
              label="Abrufintervall in Minuten"
              hint="Zwischen 5 und 1440 Minuten. Fehlerhafte Abos werden seltener abgerufen."
              :rules="[
                (v: number) =>
                  (Number.isInteger(v) && v >= 5 && v <= 1440) ||
                  'Bitte 5 bis 1440 Minuten angeben.',
              ]"
            />
            <q-input
              v-model.number="retentionDays"
              type="number"
              outlined
              dense
              label="Gelesene Artikel löschen nach (Tagen)"
              hint="Artikel mit Stern oder in einem Speicherordner werden nie gelöscht."
              :rules="[
                (v: number) =>
                  (Number.isInteger(v) && v >= 1 && v <= 3650) || 'Bitte 1 bis 3650 Tage angeben.',
              ]"
            />
            <div>
              <q-btn
                unelevated
                no-caps
                color="primary"
                type="submit"
                label="Speichern"
                :loading="saving"
              />
            </div>
          </q-form>
        </q-card-section>
      </q-card>

      <q-card flat bordered class="q-mb-md">
        <q-card-section class="row items-center">
          <div class="col">
            <div class="text-subtitle1 text-weight-medium">Regeln</div>
            <div class="text-caption text-grey-8">
              Neue Artikel automatisch markieren, speichern, ausblenden oder melden.
            </div>
          </div>
          <q-btn
            outline
            no-caps
            color="primary"
            icon="rule"
            label="Regeln verwalten"
            :to="{ name: 'rules' }"
            data-test="open-rules"
          />
        </q-card-section>
      </q-card>

      <NotificationSettingsCard />

      <AiSettingsCard />

      <q-card flat bordered class="q-mb-md">
        <q-card-section>
          <div class="text-subtitle1 text-weight-medium">Bookmarklet „Seite speichern“</div>
          <div class="text-caption text-grey-8 q-mb-sm">
            Ziehe den Link in die Lesezeichenleiste deines Browsers. Ein Klick darauf öffnet die
            gerade angezeigte Seite hier im Speicherdialog. Bietet sie einen Feed an, kannst du ihn
            dort auch abonnieren.
          </div>
          <div class="row items-center q-gutter-sm">
            <a
              :href="bookmarklet"
              class="bookmarklet"
              draggable="true"
              data-test="bookmarklet"
              @click.prevent="bookmarkletHint"
              ><q-icon name="bookmark_add" class="q-mr-xs" />Im RSS Reader speichern</a
            >
            <q-btn
              flat
              dense
              no-caps
              icon="content_copy"
              label="Code kopieren"
              @click="copyBookmarklet"
            />
          </div>
        </q-card-section>
      </q-card>

      <q-card flat bordered>
        <q-card-section>
          <div class="text-subtitle1 text-weight-medium q-mb-sm">Abos</div>
          <div class="row q-gutter-sm">
            <q-btn
              outline
              no-caps
              color="primary"
              icon="upload_file"
              label="OPML-Import"
              @click="openImport"
            />
            <q-btn
              outline
              no-caps
              color="primary"
              icon="download"
              label="OPML-Export"
              :href="api.exportOpmlUrl"
              download
            />
          </div>
        </q-card-section>
      </q-card>
    </div>
  </q-page>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { copyToClipboard, useQuasar } from 'quasar';
import { useRouter } from 'vue-router';
import { api } from '@/api/api';
import type { Settings } from '@/api/types';
import { useSettingsStore } from '@/stores/settings';
import { useAiStore } from '@/stores/ai';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import NotificationSettingsCard from '@/components/NotificationSettingsCard.vue';
import AiSettingsCard from '@/components/AiSettingsCard.vue';
import OpmlImportDialog from '@/components/OpmlImportDialog.vue';

const $q = useQuasar();
const router = useRouter();
const settings = useSettingsStore();
const subscriptions = useSubscriptionsStore();
const ai = useAiStore();

/** „Wichtig für dich“ (FA-K.9) nur, wenn die Funktion eingeschaltet ist oder schon gewählt wurde */
const sortOptions = computed(() => [
  { label: 'Neueste zuerst', value: 'newest' },
  { label: 'Älteste zuerst', value: 'oldest' },
  ...(ai.feature('ranking').shown || settings.settings.sortOrder === 'relevance'
    ? [{ label: 'Wichtig für dich', value: 'relevance' }]
    : []),
]);

/**
 * FA-E.4.5: öffnet /save mit Adresse und Titel der aktuellen Seite in einem neuen Tab. Blockiert
 * der Browser das, wird im selben Tab gewechselt.
 */
const bookmarklet =
  'javascript:(function(){var u=' +
  JSON.stringify(`${window.location.origin}/save?url=`) +
  "+encodeURIComponent(location.href)+'&title='+encodeURIComponent(document.title);" +
  "window.open(u,'_blank')||(location.href=u);})();";

function bookmarkletHint() {
  $q.notify({
    message: 'Ziehe den Link in die Lesezeichenleiste, statt ihn hier anzuklicken.',
    timeout: 2500,
  });
}

async function copyBookmarklet() {
  try {
    await copyToClipboard(bookmarklet);
    $q.notify({
      type: 'positive',
      message: 'Kopiert. Lege ein Lesezeichen an und füge den Code als Adresse ein.',
    });
  } catch {
    $q.notify({ type: 'negative', message: 'Kopieren hat nicht geklappt.' });
  }
}

const refreshInterval = ref(settings.settings.refreshIntervalMinutes);
const retentionDays = ref(settings.settings.retentionDays);
const saving = ref(false);

watch(
  () => [settings.settings.refreshIntervalMinutes, settings.settings.retentionDays] as const,
  ([interval, days]) => {
    refreshInterval.value = interval;
    retentionDays.value = days;
  },
);

async function save(changes: Partial<Settings>) {
  try {
    await settings.update(changes);
    $q.notify({ type: 'positive', message: 'Einstellung gespeichert', timeout: 1500 });
  } catch (error) {
    $q.notify({ type: 'negative', message: (error as Error).message });
  }
}

async function saveNumbers() {
  saving.value = true;
  try {
    await save({
      refreshIntervalMinutes: refreshInterval.value,
      retentionDays: retentionDays.value,
    });
  } finally {
    saving.value = false;
  }
}

function openImport() {
  $q.dialog({ component: OpmlImportDialog }).onOk(() => void subscriptions.load());
}

function back() {
  if (window.history.length > 1) {
    router.back();
  } else {
    void router.push({ name: 'all' });
  }
}
</script>

<style scoped>
.bookmarklet {
  display: inline-flex;
  align-items: center;
  padding: 6px 14px;
  border: 1px dashed var(--q-primary);
  border-radius: 16px;
  color: var(--q-primary);
  text-decoration: none;
  cursor: grab;
}
</style>
