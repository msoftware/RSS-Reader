<template>
  <div
    id="article-scroll"
    ref="scrollEl"
    class="article-scroll"
    tabindex="-1"
    role="feed"
    :aria-busy="articles.loading"
    aria-label="Artikelliste"
  >
    <div v-if="articles.loading" class="q-pa-md" aria-label="Artikel werden geladen">
      <div v-for="n in 8" :key="n" class="q-mb-md">
        <q-skeleton type="text" width="35%" />
        <q-skeleton type="text" width="85%" />
        <q-skeleton v-if="!compact" type="text" width="70%" />
      </div>
    </div>

    <div v-else-if="articles.loadError" class="q-pa-lg text-center">
      <q-icon name="error_outline" size="48px" color="negative" />
      <div class="q-mt-sm">{{ articles.loadError }}</div>
      <q-btn
        class="q-mt-md"
        outline
        color="primary"
        no-caps
        label="Erneut versuchen"
        @click="articles.reload()"
      />
    </div>

    <div
      v-else-if="articles.items.length === 0"
      class="q-pa-xl text-center text-grey-8"
      data-test="empty-state"
    >
      <q-icon :name="emptyIcon" size="56px" color="grey-6" />
      <div class="text-subtitle1 q-mt-md">{{ emptyText }}</div>
      <q-btn
        v-if="!subscriptions.hasFeeds && !articles.isSearch"
        class="q-mt-md"
        color="primary"
        unelevated
        no-caps
        icon="add"
        label="Abo hinzufügen"
        @click="emit('add-feed')"
      />
    </div>

    <template v-else>
      <q-infinite-scroll
        :key="listKey"
        scroll-target="#article-scroll"
        :offset="800"
        :disable="!articles.hasMore"
        @load="onLoad"
      >
        <div
          v-for="article in articles.items"
          :key="article.id"
          :data-article-id="article.id"
          class="article-item"
          :class="{
            'is-selected': article.id === articles.selectedId,
            'is-read': article.read,
            'is-unread': !article.read,
          }"
          @click="articles.select(article.id)"
        >
          <div v-read-marker class="read-marker" :data-article-id="article.id"></div>
          <ArticleRow
            v-if="compact"
            :article="article"
            :open="article.id === articles.openId"
            @toggle="toggle"
          />
          <ArticleCard
            v-else
            :article="article"
            :open="article.id === articles.openId"
            @toggle="toggle"
            @select="articles.select"
          />
        </div>
        <template #loading>
          <div class="row justify-center q-my-md">
            <q-spinner-dots color="primary" size="40px" />
          </div>
        </template>
      </q-infinite-scroll>
      <!-- FA-4.2: Leerer Bereich in Höhe des sichtbaren Bereichs, damit auch die letzten Artikel hinausscrollen -->
      <div v-if="!articles.hasMore" class="end-spacer" :style="{ height: `${viewportHeight}px` }">
        Keine weiteren Artikel
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, type Directive } from 'vue';
import { useArticlesStore } from '@/stores/articles';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import { useSettingsStore } from '@/stores/settings';
import { useMarkReadOnScroll } from '@/composables/useMarkReadOnScroll';
import { registerListControls } from '@/composables/listControls';
import ArticleRow from './ArticleRow.vue';
import ArticleCard from './ArticleCard.vue';

defineProps<{ compact: boolean }>();
const emit = defineEmits<{ 'add-feed': [] }>();

const articles = useArticlesStore();
const subscriptions = useSubscriptionsStore();
const settings = useSettingsStore();
const scrollEl = ref<HTMLElement | null>(null);
const viewportHeight = ref(600);

const listKey = computed(() => JSON.stringify(articles.view) + String(articles.loadedAt));

// FA-4.1 / FA-4.6 / FA-7.7: Markieren beim Scrollen, abschaltbar, nicht in Suchergebnissen
const markReadOnScroll = useMarkReadOnScroll(scrollEl, {
  enabled: () => settings.settings.autoMarkRead && !articles.isSearch,
  shouldSkip: (id) => articles.shouldSkipAutoRead(id),
  onScrolledPast: (id) => articles.scrolledPast(id),
});

const vReadMarker: Directive<HTMLElement> = {
  mounted: (el) => markReadOnScroll.observe(el),
  beforeUnmount: (el) => markReadOnScroll.unobserve(el),
};

const emptyIcon = computed(() => {
  if (articles.isSearch) return 'search_off';
  if (!subscriptions.hasFeeds) return 'rss_feed';
  return 'done_all';
});

const emptyText = computed(() => {
  const view = articles.view;
  if (view?.kind === 'search') {
    return `Keine Treffer für „${view.q}“.`;
  }
  if (
    !subscriptions.hasFeeds &&
    (view?.kind === 'all' || view?.kind === 'feed' || view?.kind === 'folder')
  ) {
    return 'Noch keine Abos. Füge eins hinzu oder importiere eine OPML-Datei.';
  }
  if (view?.kind === 'starred') {
    return 'Noch keine Artikel mit Stern.';
  }
  if (view?.kind === 'pages') {
    return 'Noch keine gespeicherten Seiten. Speichere eine über „Seite speichern“ oben oder mit dem Bookmarklet aus den Einstellungen.';
  }
  if (view?.kind === 'saved') {
    return 'In diesem Speicherordner liegen noch keine Artikel.';
  }
  if (articles.options.unreadOnly) {
    return 'Keine ungelesenen Artikel. Gut gemacht!';
  }
  return 'Keine Artikel.';
});

function onLoad(_index: number, done: (stop?: boolean) => void) {
  void articles.loadMore().then(() => done(!articles.hasMore));
}

/**
 * Aufklappen per Klick („Weiterlesen“ oder Zeile): Der Titel steht danach ganz oben. Ohne das rutscht
 * der Artikel nach oben aus dem Bild, wenn darüber ein anderer Artikel zuklappt.
 */
function toggle(id: number) {
  const opening = articles.openId !== id;
  void articles.toggleOpen(id);
  if (opening) {
    void nextTick(() => scrollToArticle(id));
  }
}

function articleElement(id: number): HTMLElement | null {
  return (
    scrollEl.value?.querySelector<HTMLElement>(`.article-item[data-article-id="${id}"]`) ?? null
  );
}

/** Scrollt den Artikel an den oberen Rand der Liste. */
function scrollToArticle(id: number, behavior: ScrollBehavior = 'auto') {
  const container = scrollEl.value;
  const el = articleElement(id);
  if (container && el) {
    const top =
      el.getBoundingClientRect().top - container.getBoundingClientRect().top + container.scrollTop;
    container.scrollTo({ top, behavior });
  }
}

let resizeObserver: ResizeObserver | null = null;

onMounted(() => {
  const unregister = registerListControls({
    scrollToArticle,
    topVisibleId() {
      const container = scrollEl.value;
      if (!container) return null;
      const containerTop = container.getBoundingClientRect().top;
      for (const el of container.querySelectorAll<HTMLElement>('.article-item')) {
        if (el.getBoundingClientRect().bottom > containerTop + 1) {
          return Number(el.dataset.articleId);
        }
      }
      return null;
    },
    focusList() {
      scrollEl.value?.focus({ preventScroll: true });
    },
  });
  onBeforeUnmount(unregister);

  if (scrollEl.value && typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(() => {
      viewportHeight.value = scrollEl.value?.clientHeight ?? 600;
    });
    resizeObserver.observe(scrollEl.value);
  }
  viewportHeight.value = scrollEl.value?.clientHeight ?? 600;
});

onBeforeUnmount(() => resizeObserver?.disconnect());
</script>
