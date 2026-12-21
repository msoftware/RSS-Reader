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
              :options="[
                { label: 'Neueste zuerst', value: 'newest' },
                { label: 'Älteste zuerst', value: 'oldest' },
              ]"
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
import { ref, watch } from 'vue';
import { useQuasar } from 'quasar';
import { useRouter } from 'vue-router';
import { api } from '@/api/api';
import type { Settings } from '@/api/types';
import { useSettingsStore } from '@/stores/settings';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import NotificationSettingsCard from '@/components/NotificationSettingsCard.vue';
import OpmlImportDialog from '@/components/OpmlImportDialog.vue';

const $q = useQuasar();
const router = useRouter();
const settings = useSettingsStore();
const subscriptions = useSubscriptionsStore();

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
