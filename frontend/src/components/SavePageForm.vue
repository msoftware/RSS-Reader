<template>
  <q-form @submit="submit">
    <q-card-section>
      <div class="text-h6">Seite speichern</div>
      <div v-if="!result" class="text-caption text-grey-8">
        Die App lädt die Seite und legt ihren Haupttext ab. Gespeicherte Seiten stehen unter
        „Gespeicherte Seiten“ und werden nie automatisch gelöscht.
      </div>
    </q-card-section>

    <q-card-section v-if="!result" class="q-pt-none q-gutter-md">
      <q-input
        v-model="url"
        outlined
        autofocus
        type="url"
        label="Adresse der Seite"
        placeholder="https://…"
        :error="!!error"
        :error-message="error ?? undefined"
        :disable="busy"
        data-test="save-page-url"
      />
      <q-input
        v-model="title"
        outlined
        maxlength="1000"
        label="Titel, falls die Seite sich nicht laden lässt"
        hint="Sonst kommt der Titel aus der Seite selbst."
        :disable="busy"
        data-test="save-page-title"
      />
      <div>
        <div class="text-subtitle2">Speicherordner</div>
        <div v-if="subscriptions.saveFolders.length === 0" class="text-caption text-grey-8">
          Noch keine Speicherordner. Die Seite steht dann nur unter „Gespeicherte Seiten“.
        </div>
        <q-checkbox
          v-for="folder in subscriptions.saveFolders"
          :key="folder.id"
          v-model="folderIds"
          :val="folder.id"
          :label="folder.name"
          :disable="busy"
          class="full-width"
          :data-test="`save-page-folder-${folder.name}`"
        />
      </div>
    </q-card-section>

    <q-card-section v-else class="q-pt-none q-gutter-md" data-test="save-page-result">
      <q-banner v-if="result.error" rounded class="bg-orange-1 text-orange-10">
        <template #avatar><q-icon name="warning" color="orange-9" /></template>
        Die Seite ließ sich nicht laden ({{ result.error }}). Sie ist trotzdem mit Adresse und Titel
        gespeichert. „Erneut laden“ an der Seite versucht es später noch einmal.
      </q-banner>
      <q-banner v-else rounded class="bg-green-1 text-green-10">
        <template #avatar><q-icon name="check_circle" color="positive" /></template>
        {{ result.existing ? 'Diese Seite war schon gespeichert.' : 'Gespeichert:' }}
        <strong>{{ result.page.title }}</strong>
        <span v-if="folderNames"> · in {{ folderNames }}</span>
      </q-banner>
      <div v-if="result.feeds.length" data-test="save-page-feeds">
        <div class="text-subtitle2">Diese Seite bietet einen Feed an</div>
        <q-list dense>
          <q-item v-for="feed in result.feeds" :key="feed.url">
            <q-item-section avatar><q-icon name="rss_feed" color="orange-9" /></q-item-section>
            <q-item-section>
              <q-item-label class="ellipsis">{{ feed.title }}</q-item-label>
              <q-item-label caption class="ellipsis">{{ feed.url }}</q-item-label>
            </q-item-section>
            <q-item-section side>
              <q-btn
                outline
                dense
                no-caps
                color="primary"
                label="Abonnieren"
                data-test="save-page-subscribe"
                @click="subscribe(feed.url)"
              />
            </q-item-section>
          </q-item>
        </q-list>
      </div>
    </q-card-section>

    <q-card-actions align="right">
      <template v-if="!result">
        <q-btn flat no-caps label="Abbrechen" :disable="busy" @click="emit('cancel')" />
        <q-btn
          unelevated
          no-caps
          color="primary"
          type="submit"
          label="Speichern"
          :loading="busy"
          data-test="save-page-submit"
        />
      </template>
      <template v-else>
        <q-btn flat no-caps label="Gespeicherte Seiten" @click="emit('done', true)" />
        <q-btn
          unelevated
          no-caps
          color="primary"
          label="Fertig"
          data-test="save-page-done"
          @click="emit('done', false)"
        />
      </template>
    </q-card-actions>
  </q-form>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue';
import { useQuasar } from 'quasar';
import { useRouter } from 'vue-router';
import { api } from '@/api/api';
import type { Feed, SavedPage } from '@/api/types';
import { useArticlesStore } from '@/stores/articles';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import AddFeedDialog from './AddFeedDialog.vue';

const props = defineProps<{ initialUrl?: string | undefined; initialTitle?: string | undefined }>();
/** done(true): zu „Gespeicherte Seiten“ wechseln */
const emit = defineEmits<{ done: [showPages: boolean]; cancel: [] }>();

const $q = useQuasar();
const router = useRouter();
const articles = useArticlesStore();
const subscriptions = useSubscriptionsStore();
const url = ref(props.initialUrl ?? '');
const title = ref(props.initialTitle ?? '');
const folderIds = ref<number[]>([]);
const error = ref<string | null>(null);
const busy = ref(false);
const result = ref<SavedPage | null>(null);

const folderNames = computed(() =>
  (result.value?.page.saveFolderIds ?? [])
    .map((id) => subscriptions.saveFolderById(id)?.name)
    .filter((name): name is string => !!name)
    .join(', '),
);

async function submit() {
  if (!url.value.trim()) {
    error.value = 'Bitte eine Adresse angeben.';
    return;
  }
  error.value = null;
  busy.value = true;
  try {
    result.value = await api.savePage(
      url.value.trim(),
      title.value.trim() || null,
      folderIds.value,
    );
    void subscriptions.load();
    const kind = articles.view?.kind;
    if (kind === 'pages' || kind === 'saved') {
      void articles.reload();
    }
  } catch (e) {
    error.value = (e as Error).message;
  } finally {
    busy.value = false;
  }
}

/** FA-E.4.5: Feed der Seite abonnieren */
function subscribe(feedUrl: string) {
  $q.dialog({ component: AddFeedDialog, componentProps: { initialUrl: feedUrl } }).onOk(
    (feed: Feed) => {
      $q.notify({ type: 'positive', message: `„${feed.title}“ abonniert` });
      void subscriptions.load();
      emit('done', false);
      void router.push({ name: 'feed', params: { id: feed.id } });
    },
  );
}
</script>
