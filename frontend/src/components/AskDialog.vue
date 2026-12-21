<template>
  <q-dialog ref="dialogRef" @hide="onHide">
    <q-card style="width: 720px; max-width: 95vw" data-test="ask-dialog">
      <q-card-section>
        <div class="text-h6">Frage stellen</div>
        <div class="text-caption text-grey-8">
          Antworten kommen nur aus deinen Artikeln mit Stern und deinen gespeicherten Artikeln.
        </div>
      </q-card-section>
      <q-card-section class="q-pt-none">
        <q-form class="row items-start q-gutter-sm" @submit="ask">
          <q-input
            v-model="question"
            class="col"
            outlined
            dense
            autofocus
            autogrow
            :maxlength="MAX_QUESTION"
            label="Deine Frage"
            data-test="ask-input"
            @keydown.enter.exact.prevent="ask"
          />
          <q-btn
            type="submit"
            unelevated
            no-caps
            color="primary"
            icon="send"
            label="Fragen"
            :loading="loading"
            :disable="!question.trim()"
            data-test="ask-submit"
          />
        </q-form>
      </q-card-section>
      <q-separator v-if="answer || loading || error" />
      <q-card-section
        v-if="answer || loading || error"
        style="max-height: 60vh; overflow-y: auto"
        aria-live="polite"
      >
        <q-banner v-if="error" dense rounded class="bg-red-1 text-negative">
          <template #avatar><q-icon name="error" /></template>
          {{ error }}
        </q-banner>
        <div v-else data-test="ask-answer">
          <q-spinner-dots v-if="loading && !answer" size="28px" color="primary" />
          <p
            v-for="(block, i) in blocks"
            :key="i"
            class="q-my-xs"
            :class="{ bullet: block.bullet }"
          >
            <template v-for="(part, j) in block.parts" :key="j">
              <a
                v-if="part.kind === 'cite'"
                class="citation"
                :href="articleHref(part.source.id)"
                :title="part.source.title ?? ''"
                @click.prevent="openSource(part.source.id)"
                >[{{ part.number }}]</a
              >
              <strong v-else-if="part.bold">{{ part.text }}</strong>
              <template v-else>{{ part.text }}</template>
            </template>
          </p>
          <div v-if="cached" class="text-caption text-grey-8 q-mt-xs">(gespeicherte Antwort)</div>
        </div>
        <div v-if="sources.length" class="q-mt-md" data-test="ask-sources">
          <div class="text-caption text-grey-8 q-mb-xs">Quellen</div>
          <ol class="q-my-none q-pl-md">
            <li v-for="source in sources" :key="source.id" :value="source.number">
              <a :href="articleHref(source.id)" @click.prevent="openSource(source.id)">
                {{ source.title || '(ohne Titel)' }}
              </a>
              <span class="text-caption text-grey-8">
                · {{ source.feedTitle ?? 'Gespeicherte Seite' }} ·
                {{ absoluteDate(source.publishedAt) }}
              </span>
            </li>
          </ol>
        </div>
      </q-card-section>
      <q-card-actions align="right">
        <q-btn flat no-caps label="Schließen" @click="onDialogCancel" />
      </q-card-actions>
    </q-card>
  </q-dialog>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue';
import { useDialogPluginComponent } from 'quasar';
import { useRouter } from 'vue-router';
import { streamAsk } from '@/api/api';
import type { AskSource } from '@/api/types';
import { useAiStore } from '@/stores/ai';
import { absoluteDate } from '@/utils/date';
import { parseAnswer } from '@/utils/answer';

defineEmits([...useDialogPluginComponent.emits]);
const { dialogRef, onDialogHide, onDialogCancel } = useDialogPluginComponent();

/** Wie im Backend */
const MAX_QUESTION = 500;

const router = useRouter();
const ai = useAiStore();
const question = ref('');
const answer = ref('');
const sources = ref<AskSource[]>([]);
const loading = ref(false);
const cached = ref(false);
const error = ref<string | null>(null);
let cancel: (() => void) | null = null;

const blocks = computed(() => parseAnswer(answer.value, sources.value));

function ask() {
  const text = question.value.trim();
  if (!text || loading.value) {
    return;
  }
  cancel?.();
  answer.value = '';
  sources.value = [];
  cached.value = false;
  error.value = null;
  loading.value = true;
  cancel = streamAsk(text, {
    onSources: (list) => {
      sources.value = list;
    },
    onDelta: (delta) => {
      answer.value += delta;
    },
    onDone: (result) => {
      answer.value = result.answer;
      sources.value = result.sources;
      cached.value = result.cached;
      loading.value = false;
      void ai.load();
    },
    onFailure: (message) => {
      error.value = message;
      loading.value = false;
      void ai.load();
    },
  });
}

function articleHref(id: number) {
  return router.resolve({ name: 'article', params: { id } }).href;
}

function openSource(id: number) {
  void router.push({ name: 'article', params: { id } });
  onDialogCancel();
}

function onHide() {
  cancel?.();
  onDialogHide();
}

onBeforeUnmount(() => cancel?.());
</script>

<style scoped>
.bullet {
  padding-left: 1em;
  text-indent: -0.8em;
}
.bullet::before {
  content: '• ';
}
.citation {
  font-size: 0.85em;
  vertical-align: super;
  text-decoration: none;
  padding: 0 1px;
}
</style>
