<template>
  <q-dialog ref="dialogRef" @hide="onDialogHide">
    <q-card style="width: 560px; max-width: 95vw">
      <q-card-section>
        <div class="text-h6">OPML-Import</div>
        <div class="text-caption text-grey-8">
          Abo-Liste aus einem anderen Reader (z. B. Feedly oder Inoreader), Datei .opml oder .xml,
          höchstens 5 MB.
        </div>
      </q-card-section>

      <q-card-section v-if="!report" class="q-pt-none">
        <q-file
          v-model="file"
          outlined
          accept=".opml,.xml"
          label="Datei auswählen"
          :max-file-size="5 * 1024 * 1024"
          :error="!!error"
          :error-message="error ?? undefined"
          data-test="opml-file"
          @rejected="error = 'Die Datei ist größer als 5 MB oder hat den falschen Typ.'"
        >
          <template #prepend><q-icon name="attach_file" /></template>
        </q-file>
      </q-card-section>

      <q-card-section v-else class="q-pt-none" data-test="opml-report">
        <div class="text-subtitle1">
          {{ report.created }} neue Abos importiert, {{ report.skipped.length }} übersprungen,
          {{ report.failed.length }} fehlerhaft.
        </div>
        <div v-if="report.createdFolders.length" class="text-caption q-mt-xs">
          Neue Feed-Ordner: {{ report.createdFolders.join(', ') }}
        </div>
        <q-expansion-item
          v-if="report.skipped.length"
          dense
          :label="`Übersprungen (${report.skipped.length})`"
          class="q-mt-sm"
        >
          <q-list dense>
            <q-item v-for="item in report.skipped" :key="item.url">
              <q-item-section>
                <q-item-label>{{ item.title }}</q-item-label>
                <q-item-label caption>{{ item.url }} – {{ item.reason }}</q-item-label>
              </q-item-section>
            </q-item>
          </q-list>
        </q-expansion-item>
        <q-expansion-item
          v-if="report.failed.length"
          dense
          default-opened
          :label="`Fehlerhaft (${report.failed.length})`"
          header-class="text-negative"
        >
          <q-list dense>
            <q-item v-for="item in report.failed" :key="item.url">
              <q-item-section>
                <q-item-label>{{ item.title }}</q-item-label>
                <q-item-label caption>{{ item.url }} – {{ item.reason }}</q-item-label>
              </q-item-section>
            </q-item>
          </q-list>
        </q-expansion-item>
        <div class="text-caption text-grey-8 q-mt-sm">
          Die neuen Abos werden jetzt im Hintergrund abgerufen.
        </div>
      </q-card-section>

      <q-card-actions align="right">
        <template v-if="!report">
          <q-btn flat no-caps label="Abbrechen" @click="onDialogCancel" />
          <q-btn
            unelevated
            no-caps
            color="primary"
            label="Importieren"
            :disable="!file"
            :loading="busy"
            data-test="opml-submit"
            @click="upload"
          />
        </template>
        <q-btn
          v-else
          unelevated
          no-caps
          color="primary"
          label="Schließen"
          @click="onDialogOK(report)"
        />
      </q-card-actions>
    </q-card>
  </q-dialog>
</template>

<script setup lang="ts">
import { ref } from 'vue';
import { useDialogPluginComponent } from 'quasar';
import { api } from '@/api/api';
import type { OpmlImportReport } from '@/api/types';

defineEmits([...useDialogPluginComponent.emits]);
const { dialogRef, onDialogHide, onDialogOK, onDialogCancel } =
  useDialogPluginComponent<OpmlImportReport>();

const file = ref<File | null>(null);
const busy = ref(false);
const error = ref<string | null>(null);
const report = ref<OpmlImportReport | null>(null);

async function upload() {
  if (!file.value) {
    return;
  }
  busy.value = true;
  error.value = null;
  try {
    report.value = await api.importOpml(file.value);
  } catch (e) {
    error.value = (e as Error).message;
  } finally {
    busy.value = false;
  }
}
</script>
