<template>
  <q-dialog ref="dialogRef" @hide="onDialogHide">
    <q-card style="width: 520px; max-width: 95vw">
      <q-form @submit="submit">
        <q-card-section>
          <div class="text-h6">Abo hinzufügen</div>
          <div class="text-caption text-grey-8">
            Adresse eines RSS- oder Atom-Feeds oder einer Website, die einen Feed anbietet.
          </div>
        </q-card-section>
        <q-card-section class="q-pt-none q-gutter-md">
          <q-input
            v-model="url"
            autofocus
            outlined
            label="Adresse"
            placeholder="https://example.org"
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
          <div v-if="candidates.length">
            <div class="text-subtitle2 q-mb-xs">Auf dieser Seite gibt es mehrere Feeds:</div>
            <q-option-group v-model="candidate" :options="candidateOptions" type="radio" />
          </div>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn flat no-caps label="Abbrechen" :disable="busy" @click="onDialogCancel" />
          <q-btn
            unelevated
            no-caps
            color="primary"
            type="submit"
            :loading="busy"
            :label="candidates.length ? 'Ausgewählten Feed abonnieren' : 'Abonnieren'"
            data-test="add-feed-submit"
          />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue';
import { useDialogPluginComponent } from 'quasar';
import { api } from '@/api/api';
import type { ApiError } from '@/api/client';
import type { Feed, FeedCandidate } from '@/api/types';
import { useSubscriptionsStore } from '@/stores/subscriptions';

const props = defineProps<{ folderId?: number | null }>();
defineEmits([...useDialogPluginComponent.emits]);
const { dialogRef, onDialogHide, onDialogOK, onDialogCancel } = useDialogPluginComponent<Feed>();

const subscriptions = useSubscriptionsStore();
const url = ref('');
const folderId = ref<number | null>(props.folderId ?? null);
const error = ref<string | null>(null);
const busy = ref(false);
const candidates = ref<FeedCandidate[]>([]);
const candidate = ref<string | null>(null);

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

async function submit() {
  const target = candidates.value.length && candidate.value ? candidate.value : url.value;
  if (!target.trim()) {
    error.value = 'Bitte eine Adresse angeben.';
    return;
  }
  error.value = null;
  busy.value = true;
  try {
    const feed = await api.createFeed(target.trim(), folderId.value);
    onDialogOK(feed);
  } catch (e) {
    const apiError = e as ApiError;
    if (apiError.status === 409 && apiError.problem?.candidates?.length) {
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
