<template>
  <q-page class="column no-wrap" :style-fn="pageStyle">
    <div class="row items-center q-px-md q-py-sm no-wrap" style="min-height: 52px">
      <div class="col ellipsis-1">
        <h1 class="text-h6 q-my-none ellipsis-1" data-test="view-title">
          {{ title }}
          <span v-if="unreadLabel" class="text-grey-8 text-subtitle1">{{ unreadLabel }}</span>
        </h1>
      </div>
      <template v-if="view?.kind === 'search'">
        <div v-if="semanticFeature.shown" class="q-mr-sm">
          <q-toggle
            :model-value="view.semantic === true"
            :disable="!semanticFeature.available && view.semantic !== true"
            dense
            label="Nach Bedeutung"
            data-test="search-semantic"
            @update:model-value="setSearchQuery({ mode: $event ? 'hybrid' : undefined })"
          />
          <q-tooltip v-if="semanticFeature.reason">{{ semanticFeature.reason }}</q-tooltip>
          <q-tooltip v-else
            >Auch Artikel finden, die das Thema mit anderen Worten behandeln</q-tooltip
          >
        </div>
        <q-btn-toggle
          :model-value="view.sort"
          dense
          flat
          no-caps
          toggle-color="primary"
          :options="[
            { label: 'Relevanz', value: 'relevance' },
            { label: 'Datum', value: 'newest' },
          ]"
          aria-label="Sortierung der Treffer"
          @update:model-value="setSearchQuery({ sort: $event === 'newest' ? 'newest' : undefined })"
        />
        <q-btn flat dense round icon="tune" aria-label="Suchfilter">
          <q-menu>
            <div class="q-pa-md" style="min-width: 260px">
              <q-select
                :model-value="searchScope"
                dense
                outlined
                emit-value
                map-options
                label="Suchen in"
                :options="scopeOptions"
                @update:model-value="setScope"
              />
              <q-toggle
                :model-value="view.unreadOnly === true"
                label="Nur ungelesene"
                @update:model-value="setSearchQuery({ unread: $event ? '1' : undefined })"
              />
              <q-toggle
                :model-value="view.starred === true"
                label="Mit Stern"
                @update:model-value="setSearchQuery({ starred: $event ? '1' : undefined })"
              />
            </div>
          </q-menu>
        </q-btn>
      </template>
      <q-select
        v-else-if="view && !isCollection"
        :model-value="effectiveSort"
        dense
        borderless
        emit-value
        map-options
        options-dense
        :options="sortOptions"
        aria-label="Sortierung"
        style="min-width: 150px"
        menu-anchor="bottom right"
        menu-self="top right"
        data-test="sort-select"
        @update:model-value="setSort"
      >
        <template #option="scope">
          <q-item v-bind="scope.itemProps">
            <q-item-section>
              <q-item-label>{{ scope.opt.label }}</q-item-label>
              <q-item-label
                v-if="scope.opt.caption"
                caption
                style="white-space: normal; max-width: 240px"
                >{{ scope.opt.caption }}</q-item-label
              >
            </q-item-section>
          </q-item>
        </template>
      </q-select>
      <div v-if="digestFeature.shown && digestScope">
        <q-btn
          flat
          dense
          no-caps
          icon="summarize"
          label="Digest"
          :disable="!digestFeature.available"
          data-test="digest-open"
          @click="openDigest"
        />
        <q-tooltip v-if="digestFeature.reason">{{ digestFeature.reason }}</q-tooltip>
        <q-tooltip v-else>Überblick über die ungelesenen Artikel nach Themen</q-tooltip>
      </div>
      <q-btn
        v-if="view && view.kind !== 'search' && !isCollection"
        flat
        dense
        round
        :icon="showHidden ? 'visibility' : 'visibility_off'"
        :color="showHidden ? 'primary' : undefined"
        :aria-pressed="showHidden"
        aria-label="Ausgeblendete zeigen"
        data-test="toggle-hidden"
        @click="toggleHidden"
      >
        <q-tooltip>{{ showHidden ? 'Ausgeblendete verbergen' : 'Ausgeblendete zeigen' }}</q-tooltip>
      </q-btn>
    </div>
    <q-separator />
    <ArticleList :compact="compact" @add-feed="emit('add-feed')" />
  </q-page>
</template>

<script setup lang="ts">
import { computed, watch } from 'vue';
import { useQuasar } from 'quasar';
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router';
import type { SortOrder } from '@/api/types';
import { useArticlesStore, type ArticleView } from '@/stores/articles';
import { useSettingsStore } from '@/stores/settings';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import ArticleList from '@/components/ArticleList.vue';
import DigestDialog from '@/components/DigestDialog.vue';
import { useAiStore } from '@/stores/ai';

const emit = defineEmits<{ 'add-feed': [] }>();
const $q = useQuasar();
const route = useRoute();
const router = useRouter();
const articles = useArticlesStore();
const settings = useSettingsStore();
const subscriptions = useSubscriptionsStore();
const ai = useAiStore();

const semanticFeature = computed(() => ai.feature('semanticSearch'));
const digestFeature = computed(() => ai.feature('digest'));

/** Digest gibt es für „Alle Artikel“, Feed-Ordner und Abos (FA-K.8). */
const digestScope = computed(() => {
  const v = view.value;
  if (v?.kind === 'all') return { feedId: null, feedFolderId: null };
  if (v?.kind === 'feed') return { feedId: v.id, feedFolderId: null };
  if (v?.kind === 'folder') return { feedId: null, feedFolderId: v.id };
  return null;
});

function openDigest() {
  const scope = digestScope.value;
  if (!scope) return;
  $q.dialog({ component: DigestDialog, componentProps: { ...scope, title: title.value } });
}

const compact = computed(() => settings.settings.viewMode === 'compact');

function numberParam(value: unknown): number | undefined {
  const n = Number(value);
  return Number.isFinite(n) && n > 0 ? n : undefined;
}

/** Ansicht aus der URL (FA-3.3). */
const view = computed<ArticleView | null>(() => {
  const id = Number(route.params.id);
  switch (route.name) {
    case 'all':
      return { kind: 'all' };
    case 'starred':
      return { kind: 'starred' };
    case 'pages':
      return { kind: 'pages' };
    case 'feed':
      return { kind: 'feed', id };
    case 'folder':
      return { kind: 'folder', id };
    case 'saved':
      return { kind: 'saved', id };
    case 'search': {
      const q = typeof route.query.q === 'string' ? route.query.q.trim() : '';
      if (!q) return null;
      const feedId = numberParam(route.query.feedId);
      const feedFolderId = numberParam(route.query.folderId);
      return {
        kind: 'search',
        q,
        sort: route.query.sort === 'newest' ? 'newest' : 'relevance',
        ...(feedId ? { feedId } : {}),
        ...(feedFolderId ? { feedFolderId } : {}),
        ...(route.query.unread === '1' ? { unreadOnly: true } : {}),
        ...(route.query.starred === '1' ? { starred: true } : {}),
        ...(route.query.mode === 'hybrid' ? { semantic: true } : {}),
      };
    }
    default:
      return null;
  }
});

const title = computed(() => {
  const v = view.value;
  switch (v?.kind) {
    case 'all':
      return 'Alle Artikel';
    case 'starred':
      return 'Mit Stern';
    case 'pages':
      return 'Gespeicherte Seiten';
    case 'feed':
      return subscriptions.feedById(v.id)?.title ?? 'Abo';
    case 'folder':
      return subscriptions.folderById(v.id)?.name ?? 'Feed-Ordner';
    case 'saved':
      return subscriptions.saveFolderById(v.id)?.name ?? 'Speicherordner';
    case 'search':
      return `Suche: „${v.q}“`;
    default:
      return 'Suche';
  }
});

const unreadLabel = computed(() => {
  const v = view.value;
  if (!v) return '';
  if (v.kind === 'search') {
    return articles.loading ? '' : `(${articles.searchTotal} Treffer)`;
  }
  if (v.kind === 'all' || v.kind === 'feed' || v.kind === 'folder') {
    return `(${articles.unreadInView} ungelesen)`;
  }
  if (v.kind === 'pages' && subscriptions.pagesUnread > 0) {
    return `(${subscriptions.pagesUnread} ungelesen)`;
  }
  return '';
});

/** Sammlungen zeigen immer alle Artikel in fester Reihenfolge */
const isCollection = computed(() => {
  const kind = view.value?.kind;
  return kind === 'starred' || kind === 'saved' || kind === 'pages';
});

const rankingFeature = computed(() => ai.feature('ranking'));

/** „Wichtig für dich“ (FA-K.9) gilt nur, solange ein Modell da ist; sonst „Neueste zuerst“. */
const effectiveSort = computed<SortOrder>(() => {
  const sort = settings.settings.sortOrder;
  if (sort !== 'relevance') {
    return sort;
  }
  return !isCollection.value && rankingFeature.value.available ? 'relevance' : 'newest';
});

const sortOptions = computed(() => {
  const options: { label: string; value: SortOrder; disable?: boolean; caption?: string }[] = [
    { label: 'Neueste zuerst', value: 'newest' },
    { label: 'Älteste zuerst', value: 'oldest' },
  ];
  if (rankingFeature.value.shown) {
    options.push({
      label: 'Wichtig für dich',
      value: 'relevance',
      disable: !rankingFeature.value.available,
      ...(rankingFeature.value.reason ? { caption: rankingFeature.value.reason } : {}),
    });
  }
  return options;
});

const searchScope = computed(() => {
  const v = view.value;
  if (v?.kind !== 'search') return '';
  if (v.feedId) return `feed:${v.feedId}`;
  if (v.feedFolderId) return `folder:${v.feedFolderId}`;
  return '';
});

const scopeOptions = computed(() => [
  { label: 'Allen Abos', value: '' },
  ...subscriptions.folders.map((f) => ({ label: `Ordner: ${f.name}`, value: `folder:${f.id}` })),
  ...subscriptions.allFeeds.map((f) => ({ label: `Abo: ${f.title}`, value: `feed:${f.id}` })),
]);

function setSearchQuery(changes: Record<string, string | undefined>) {
  const query: LocationQueryRaw = { ...route.query };
  Object.entries(changes).forEach(([key, value]) => {
    if (value === undefined) {
      delete query[key];
    } else {
      query[key] = value;
    }
  });
  void router.replace({ name: 'search', query });
}

function setScope(value: string) {
  const [kind, id] = value.split(':');
  setSearchQuery({
    feedId: kind === 'feed' ? id : undefined,
    folderId: kind === 'folder' ? id : undefined,
  });
}

function setSort(sortOrder: SortOrder) {
  settings.update({ sortOrder }).catch((error: unknown) => {
    $q.notify({ type: 'negative', message: (error as Error).message });
  });
}

/** Von Regeln ausgeblendete Artikel zeigen (FA-E.2.3), als Teil der URL */
const showHidden = computed(() => route.query.hidden === '1');

function toggleHidden() {
  void router.replace({
    query: { ...route.query, hidden: showHidden.value ? undefined : '1' },
  });
}

function pageStyle(offset: number, height: number) {
  return { height: `${height - offset}px` };
}

// Liste neu laden, wenn sich Ansicht, Filter oder Sortierung ändern (FA-3.4)
watch(
  [view, () => settings.settings.unreadOnly, effectiveSort, () => settings.loaded, showHidden],
  ([newView, unreadOnly, sort, loaded, includeHidden], old) => {
    if (!newView || !loaded) {
      return;
    }
    const oldView = old?.[0];
    if (
      old &&
      JSON.stringify(oldView) === JSON.stringify(newView) &&
      old[1] === unreadOnly &&
      old[2] === sort &&
      old[3] === loaded &&
      old[4] === includeHidden
    ) {
      return;
    }
    void articles.loadView(newView, { unreadOnly, sort, includeHidden });
  },
  { immediate: true },
);
</script>
