<template>
  <q-dialog ref="dialogRef" @hide="onDialogHide">
    <q-card style="width: 420px; max-width: 95vw">
      <q-card-section>
        <div class="text-h6">Speichern in …</div>
        <div class="text-caption text-grey-8 ellipsis-1">{{ article?.title }}</div>
      </q-card-section>
      <q-card-section class="q-pt-none" style="max-height: 50vh; overflow-y: auto">
        <div v-if="subscriptions.saveFolders.length === 0" class="text-grey-8">
          Noch keine Speicherordner. Lege unten einen an.
        </div>
        <div v-for="folder in orderedFolders" :key="folder.id" class="row items-center no-wrap">
          <q-checkbox
            v-model="selected"
            :val="folder.id"
            :label="folder.name"
            class="col"
            :data-test="`save-folder-${folder.name}`"
          />
          <q-badge
            v-if="suggestedIds.includes(folder.id)"
            outline
            color="primary"
            label="Vorschlag"
            data-test="folder-suggestion"
          >
            <q-tooltip>Passt zu den Artikeln, die schon in diesem Ordner liegen</q-tooltip>
          </q-badge>
        </div>
      </q-card-section>
      <q-card-section class="q-pt-none">
        <q-form class="row items-start q-gutter-sm no-wrap" @submit="createFolder">
          <q-input
            v-model="newName"
            dense
            outlined
            class="col"
            label="Neuer Ordner"
            maxlength="100"
            :error="!!error"
            :error-message="error ?? undefined"
            data-test="new-save-folder"
          />
          <q-btn
            unelevated
            no-caps
            color="secondary"
            type="submit"
            label="Anlegen"
            :disable="!newName.trim()"
          />
        </q-form>
      </q-card-section>
      <q-card-actions align="right">
        <q-btn flat no-caps label="Abbrechen" @click="onDialogCancel" />
        <q-btn
          unelevated
          no-caps
          color="primary"
          label="Speichern"
          :loading="busy"
          data-test="save-to-submit"
          @click="save"
        />
      </q-card-actions>
    </q-card>
  </q-dialog>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useDialogPluginComponent, useQuasar } from 'quasar';
import { api } from '@/api/api';
import { useArticlesStore } from '@/stores/articles';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import { useAiStore } from '@/stores/ai';

const props = defineProps<{ articleId: number }>();
defineEmits([...useDialogPluginComponent.emits]);
const { dialogRef, onDialogHide, onDialogOK, onDialogCancel } = useDialogPluginComponent();

const $q = useQuasar();
const articles = useArticlesStore();
const subscriptions = useSubscriptionsStore();
const article = computed(() => articles.find(props.articleId));
const selected = ref<number[]>([...(article.value?.saveFolderIds ?? [])]);
const newName = ref('');
const error = ref<string | null>(null);
const busy = ref(false);
const ai = useAiStore();
/** Bis zu zwei Vorschläge (FA-K.7), oben und nicht vorausgewählt */
const suggestedIds = ref<number[]>([]);

const orderedFolders = computed(() => {
  const suggested = suggestedIds.value
    .map((id) => subscriptions.saveFolders.find((f) => f.id === id))
    .filter((f) => f !== undefined);
  return [
    ...suggested,
    ...subscriptions.saveFolders.filter((f) => !suggestedIds.value.includes(f.id)),
  ];
});

onMounted(async () => {
  if (!ai.feature('folderSuggestions').available) {
    return;
  }
  try {
    suggestedIds.value = (await api.folderSuggestions(props.articleId)).map((s) => s.folderId);
  } catch {
    // Ohne Vorschläge bleibt die normale Liste
  }
});

async function createFolder() {
  error.value = null;
  try {
    const folder = await api.createSaveFolder(newName.value.trim());
    await subscriptions.load();
    selected.value.push(folder.id);
    newName.value = '';
  } catch (e) {
    error.value = (e as Error).message;
  }
}

async function save() {
  busy.value = true;
  try {
    await articles.setSaveFolders(props.articleId, selected.value);
    onDialogOK(selected.value);
  } catch (e) {
    $q.notify({ type: 'negative', message: (e as Error).message });
  } finally {
    busy.value = false;
  }
}
</script>
