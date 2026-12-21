<template>
  <q-dialog ref="dialogRef" @hide="onDialogHide">
    <q-card style="width: 720px; max-width: 95vw" data-test="digest-dialog">
      <q-card-section class="row items-center q-gutter-sm">
        <div class="col">
          <div class="text-h6">Digest</div>
          <div class="text-caption text-grey-8 ellipsis-1">{{ title }}</div>
        </div>
        <q-select
          v-model="since"
          dense
          outlined
          emit-value
          map-options
          options-dense
          :options="SINCE_OPTIONS"
          label="Zeitraum"
          style="min-width: 150px"
          :disable="loading"
          data-test="digest-since"
          @update:model-value="load"
        />
      </q-card-section>
      <q-separator />
      <q-card-section style="max-height: 65vh; overflow-y: auto">
        <div v-if="loading" class="column items-center q-py-lg text-grey-8">
          <q-spinner-dots size="40px" color="primary" />
          <div class="q-mt-sm">Die ungelesenen Artikel werden nach Themen geordnet …</div>
        </div>
        <q-banner v-else-if="error" dense rounded class="bg-red-1 text-negative">
          <template #avatar><q-icon name="error" /></template>
          {{ error }}
        </q-banner>
        <div v-else-if="digest && digest.topics.length === 0" class="text-grey-8">
          Keine ungelesenen Artikel in diesem Zeitraum.
        </div>
        <template v-else-if="digest">
          <div class="text-caption text-grey-8 q-mb-sm">
            {{ digest.articleIds.length }} von {{ digest.inputCount }} ungelesenen Artikeln
            <span v-if="digest.cached">· gespeichert vom {{ absoluteDate(digest.createdAt) }}</span>
          </div>
          <section
            v-for="(topic, i) in digest.topics"
            :key="i"
            class="q-mb-md"
            data-test="digest-topic"
          >
            <h2 class="text-subtitle1 text-weight-bold q-my-none">{{ topic.title }}</h2>
            <p class="q-my-xs">{{ topic.text }}</p>
            <ul class="q-my-none q-pl-md">
              <li v-for="item in topic.articles" :key="item.id">
                <router-link :to="{ name: 'article', params: { id: item.id } }" @click="onDialogOK">
                  {{ item.title || '(ohne Titel)' }}
                </router-link>
                <span class="text-caption text-grey-8"> · {{ item.feedTitle }}</span>
              </li>
            </ul>
          </section>
        </template>
      </q-card-section>
      <q-card-actions align="right">
        <q-btn flat no-caps label="Schließen" @click="onDialogCancel" />
        <q-btn
          unelevated
          no-caps
          color="primary"
          icon="done_all"
          label="Abgedeckte Artikel als gelesen markieren"
          :disable="!digest || digest.articleIds.length === 0 || loading"
          :loading="marking"
          data-test="digest-mark-read"
          @click="markCovered"
        />
      </q-card-actions>
    </q-card>
  </q-dialog>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useDialogPluginComponent, useQuasar } from 'quasar';
import { api } from '@/api/api';
import type { Digest, DigestSince } from '@/api/types';
import { useArticlesStore } from '@/stores/articles';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import { useAiStore } from '@/stores/ai';
import { absoluteDate } from '@/utils/date';

const props = defineProps<{ feedId: number | null; feedFolderId: number | null; title: string }>();
defineEmits([...useDialogPluginComponent.emits]);
const { dialogRef, onDialogHide, onDialogOK, onDialogCancel } = useDialogPluginComponent();

const SINCE_OPTIONS: { label: string; value: DigestSince }[] = [
  { label: 'Seit gestern', value: 'yesterday' },
  { label: 'Letzte 3 Tage', value: '3d' },
  { label: 'Letzte 7 Tage', value: '7d' },
];

const $q = useQuasar();
const articles = useArticlesStore();
const subscriptions = useSubscriptionsStore();
const ai = useAiStore();
const since = ref<DigestSince>('yesterday');
const digest = ref<Digest | null>(null);
const loading = ref(false);
const marking = ref(false);
const error = ref<string | null>(null);

async function load() {
  loading.value = true;
  error.value = null;
  try {
    digest.value = await api.digest(since.value, props.feedId, props.feedFolderId);
  } catch (e) {
    error.value = (e as Error).message;
    digest.value = null;
  } finally {
    loading.value = false;
    void ai.load();
  }
}

/** Nur die Artikel, die im Digest stehen (FA-K.8) */
async function markCovered() {
  const ids = digest.value?.articleIds ?? [];
  marking.value = true;
  try {
    for (let i = 0; i < ids.length; i += 1000) {
      await api.markRead(ids.slice(i, i + 1000), true);
    }
    await Promise.all([subscriptions.refreshCounts(), articles.reload()]);
    $q.notify({
      type: 'positive',
      message: `${ids.length} Artikel als gelesen markiert`,
      timeout: 2000,
    });
    onDialogOK();
  } catch (e) {
    $q.notify({ type: 'negative', message: (e as Error).message });
  } finally {
    marking.value = false;
  }
}

onMounted(load);
</script>
