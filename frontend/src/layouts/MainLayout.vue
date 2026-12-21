<template>
  <q-layout view="hHh LpR fFf">
    <q-header elevated class="bg-primary text-white">
      <q-toolbar class="q-gutter-x-sm">
        <q-btn
          v-if="$q.screen.lt.md"
          flat
          dense
          round
          icon="menu"
          aria-label="Navigation ein- oder ausblenden"
          @click="drawerOpen = !drawerOpen"
        />
        <q-toolbar-title shrink class="gt-xs text-weight-bold">
          <router-link to="/" class="text-white" style="text-decoration: none"
            >RSS Reader</router-link
          >
        </q-toolbar-title>

        <q-input
          ref="searchInput"
          v-model="searchText"
          dense
          standout="bg-white text-dark"
          dark
          class="col"
          style="max-width: 520px"
          placeholder="Artikel durchsuchen"
          aria-label="Artikel durchsuchen"
          input-class="text-body2"
          data-test="search-input"
          @keydown.enter.prevent="submitSearch"
          @keydown.esc.prevent="blurSearch"
        >
          <template #prepend><q-icon name="search" /></template>
          <template v-if="searchText" #append>
            <q-icon
              name="close"
              class="cursor-pointer"
              aria-label="Suche leeren"
              @click="clearSearch"
            />
          </template>
        </q-input>

        <q-space />

        <div v-if="askFeature.shown" class="gt-xs">
          <q-btn
            flat
            dense
            round
            icon="question_answer"
            aria-label="Frage stellen"
            :disable="!askFeature.available"
            data-test="ask-open"
            @click="openAsk"
          />
          <q-tooltip>{{
            askFeature.reason ?? 'Frage an deine Artikel mit Stern und gespeicherten Artikel'
          }}</q-tooltip>
        </div>

        <q-btn
          flat
          dense
          round
          icon="bookmark_add"
          aria-label="Seite speichern"
          data-test="save-page"
          @click="openSavePage()"
        >
          <q-tooltip>Seite speichern</q-tooltip>
        </q-btn>

        <q-btn
          flat
          dense
          round
          icon="refresh"
          aria-label="Aktualisieren"
          :loading="refreshing"
          @click="refreshAll"
        >
          <q-tooltip>Aktualisieren (r)</q-tooltip>
        </q-btn>

        <q-btn-toggle
          :model-value="settings.settings.viewMode"
          class="gt-sm"
          flat
          dense
          toggle-color="white"
          color="white"
          text-color="blue-2"
          :options="[
            { value: 'expanded', slot: 'expanded', attrs: { 'aria-label': 'Erweiterte Ansicht' } },
            { value: 'compact', slot: 'compact', attrs: { 'aria-label': 'Kompakte Ansicht' } },
          ]"
          data-test="view-toggle"
          @update:model-value="setViewMode"
        >
          <template #expanded>
            <q-icon name="view_agenda" /><q-tooltip>Erweitert (1)</q-tooltip>
          </template>
          <template #compact>
            <q-icon name="view_list" /><q-tooltip>Kompakt (2)</q-tooltip>
          </template>
        </q-btn-toggle>

        <q-btn-toggle
          :model-value="settings.settings.unreadOnly"
          class="gt-sm"
          flat
          dense
          no-caps
          toggle-color="white"
          color="white"
          text-color="blue-2"
          :options="[
            { label: 'Ungelesen', value: true },
            { label: 'Alle', value: false },
          ]"
          aria-label="Filter"
          data-test="filter-toggle"
          @update:model-value="setUnreadOnly"
        />

        <q-btn
          flat
          dense
          round
          icon="done_all"
          aria-label="Alle als gelesen markieren"
          :disable="!articles.canMarkAllRead"
          data-test="mark-all-read"
          @click="actions.markAllRead()"
        >
          <q-tooltip>Alle als gelesen markieren (Shift + A)</q-tooltip>
        </q-btn>

        <q-btn flat dense round icon="more_vert" aria-label="Menü">
          <q-menu auto-close>
            <q-list style="min-width: 220px">
              <q-item
                clickable
                class="lt-md"
                @click="setViewMode(compact ? 'expanded' : 'compact')"
              >
                <q-item-section avatar
                  ><q-icon :name="compact ? 'view_agenda' : 'view_list'"
                /></q-item-section>
                <q-item-section>{{
                  compact ? 'Erweiterte Ansicht' : 'Kompakte Ansicht'
                }}</q-item-section>
              </q-item>
              <q-item clickable class="lt-md" @click="setUnreadOnly(!settings.settings.unreadOnly)">
                <q-item-section avatar><q-icon name="filter_list" /></q-item-section>
                <q-item-section>{{
                  settings.settings.unreadOnly ? 'Alle anzeigen' : 'Nur ungelesene'
                }}</q-item-section>
              </q-item>
              <q-item
                v-if="askFeature.shown"
                clickable
                class="xs"
                :disable="!askFeature.available"
                @click="openAsk"
              >
                <q-item-section avatar><q-icon name="question_answer" /></q-item-section>
                <q-item-section>Frage stellen</q-item-section>
              </q-item>
              <q-item clickable :to="{ name: 'stats' }" data-test="menu-stats">
                <q-item-section avatar><q-icon name="insights" /></q-item-section>
                <q-item-section>Statistiken</q-item-section>
              </q-item>
              <q-item clickable :to="{ name: 'settings' }">
                <q-item-section avatar><q-icon name="settings" /></q-item-section>
                <q-item-section>Einstellungen</q-item-section>
              </q-item>
              <q-item clickable data-test="menu-opml-import" @click="openOpmlImport">
                <q-item-section avatar><q-icon name="upload_file" /></q-item-section>
                <q-item-section>OPML-Import</q-item-section>
              </q-item>
              <q-item clickable tag="a" :href="api.exportOpmlUrl" download>
                <q-item-section avatar><q-icon name="download" /></q-item-section>
                <q-item-section>OPML-Export</q-item-section>
              </q-item>
              <q-separator />
              <q-item clickable @click="openShortcuts">
                <q-item-section avatar><q-icon name="keyboard" /></q-item-section>
                <q-item-section>Tastaturkürzel</q-item-section>
              </q-item>
            </q-list>
          </q-menu>
        </q-btn>
      </q-toolbar>
    </q-header>

    <q-drawer v-model="drawerOpen" show-if-above bordered :width="280" :breakpoint="1023">
      <div class="column no-wrap fit">
        <div class="q-pa-sm col-auto">
          <q-btn
            unelevated
            no-caps
            color="primary"
            icon="add"
            label="Abo hinzufügen"
            class="full-width"
            data-test="add-feed"
            @click="openAddFeed()"
          />
        </div>
        <q-scroll-area class="col">
          <NavTree />
        </q-scroll-area>
      </div>
    </q-drawer>

    <q-page-container>
      <router-view #default="{ Component }">
        <component :is="Component" @add-feed="openAddFeed()" />
      </router-view>
    </q-page-container>
  </q-layout>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useQuasar, type QInput } from 'quasar';
import { useRoute, useRouter } from 'vue-router';
import { api } from '@/api/api';
import type { Feed, ViewMode } from '@/api/types';
import { useArticlesStore } from '@/stores/articles';
import { useSettingsStore } from '@/stores/settings';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import { useAiStore } from '@/stores/ai';
import { useKeyboardShortcuts } from '@/composables/useKeyboardShortcuts';
import { useArticleActions } from '@/composables/useArticleActions';
import { listControls } from '@/composables/listControls';
import NavTree from '@/components/NavTree.vue';
import AddFeedDialog from '@/components/AddFeedDialog.vue';
import OpmlImportDialog from '@/components/OpmlImportDialog.vue';
import ShortcutsDialog from '@/components/ShortcutsDialog.vue';
import SavePageDialog from '@/components/SavePageDialog.vue';
import AskDialog from '@/components/AskDialog.vue';

const $q = useQuasar();
const route = useRoute();
const router = useRouter();
const settings = useSettingsStore();
const subscriptions = useSubscriptionsStore();
const ai = useAiStore();
const askFeature = computed(() => ai.feature('ask'));

/** „Frage stellen“ (FA-K.10) */
function openAsk() {
  $q.dialog({ component: AskDialog });
}
const articles = useArticlesStore();
const actions = useArticleActions();

const drawerOpen = ref(false);
const searchText = ref(typeof route.query.q === 'string' ? route.query.q : '');
const searchInput = ref<QInput | null>(null);
const refreshing = ref(false);
const compact = computed(() => settings.settings.viewMode === 'compact');

watch(
  () => route.query.q,
  (q) => {
    if (route.name === 'search') {
      searchText.value = typeof q === 'string' ? q : '';
    }
  },
);

// Auf schmalen Bildschirmen überdeckt die Seitenleiste die Liste: nach der Auswahl schließen
watch(
  () => route.fullPath,
  () => {
    if ($q.screen.lt.md) {
      drawerOpen.value = false;
    }
  },
);

watch(
  () => articles.errorMessage,
  (message) => {
    if (message) {
      $q.notify({ type: 'negative', message });
      articles.clearError();
    }
  },
);

let countsTimer: ReturnType<typeof setInterval> | null = null;

onMounted(async () => {
  try {
    await Promise.all([settings.load(), subscriptions.load(), ai.load()]);
  } catch (error) {
    $q.notify({ type: 'negative', message: (error as Error).message });
  }
  // Zähler regelmäßig aktualisieren, damit neue Artikel ohne Neuladen sichtbar werden
  countsTimer = setInterval(() => {
    subscriptions.refreshCounts().catch(() => undefined);
    // Auch die Erreichbarkeit der KI, damit ausgegraute Knöpfe wieder frei werden
    void ai.load();
  }, 120_000);
});

onBeforeUnmount(() => {
  if (countsTimer) {
    clearInterval(countsTimer);
  }
});

/** „Seite speichern“ (FA-E.4.1) */
function openSavePage() {
  $q.dialog({ component: SavePageDialog });
}

function submitSearch() {
  const q = searchText.value.trim();
  if (q) {
    // „Nach Bedeutung“ bleibt bei einer neuen Suche eingeschaltet (FA-K.5)
    const mode = route.name === 'search' && route.query.mode === 'hybrid' ? { mode: 'hybrid' } : {};
    void router.push({ name: 'search', query: { q, ...mode } });
    searchInput.value?.blur();
  }
}

function blurSearch() {
  searchInput.value?.blur();
}

function clearSearch() {
  searchText.value = '';
  if (route.name === 'search') {
    void router.push({ name: 'all' });
  }
}

/** FA-8.1 / FA-8.5: Ansicht wechseln, der oberste Artikel bleibt oben sichtbar. */
async function setViewMode(mode: ViewMode) {
  if (mode === settings.settings.viewMode) {
    return;
  }
  const topId = listControls().topVisibleId();
  const saving = settings.update({ viewMode: mode });
  await nextTick();
  if (topId !== null) {
    listControls().scrollToArticle(topId);
  }
  try {
    await saving;
  } catch (error) {
    $q.notify({ type: 'negative', message: (error as Error).message });
  }
}

function setUnreadOnly(unreadOnly: boolean) {
  settings.update({ unreadOnly }).catch((error: unknown) => {
    $q.notify({ type: 'negative', message: (error as Error).message });
  });
}

async function refreshAll() {
  refreshing.value = true;
  try {
    await api.refreshAll();
    await Promise.all([subscriptions.load(), articles.reload()]);
    // Abruf läuft im Hintergrund: Zähler kurz darauf erneut laden
    setTimeout(() => {
      subscriptions.refreshCounts().catch(() => undefined);
    }, 5000);
  } catch (error) {
    $q.notify({ type: 'negative', message: (error as Error).message });
  } finally {
    refreshing.value = false;
  }
}

function openAddFeed() {
  const folderId = route.name === 'folder' ? Number(route.params.id) : null;
  $q.dialog({ component: AddFeedDialog, componentProps: { folderId } }).onOk((feed: Feed) => {
    $q.notify({ type: 'positive', message: `„${feed.title}“ abonniert` });
    // FA-1.3: Artikel erscheinen ohne Neuladen der Seite
    void subscriptions.load();
    void router.push({ name: 'feed', params: { id: feed.id } });
  });
}

function openOpmlImport() {
  $q.dialog({ component: OpmlImportDialog }).onOk(() => {
    void subscriptions.load();
    // Neue Abos werden im Hintergrund abgerufen; Zähler danach aktualisieren
    setTimeout(() => {
      void subscriptions.load();
      void articles.reload();
    }, 8000);
  });
}

function openShortcuts() {
  $q.dialog({ component: ShortcutsDialog });
}

// --- Tastaturkürzel (Abschnitt 6) ---

function indexOfSelected(): number {
  return articles.items.findIndex((a) => a.id === articles.selectedId);
}

async function move(step: 1 | -1, openIt: boolean) {
  let index = indexOfSelected() + step;
  if (indexOfSelected() === -1) {
    index = step === 1 ? 0 : -1;
  }
  if (index >= articles.items.length && articles.hasMore) {
    await articles.loadMore();
  }
  const target = articles.items[index];
  if (!target) {
    return;
  }
  if (openIt) {
    void articles.open(target.id);
  } else {
    articles.select(target.id);
  }
  await nextTick();
  listControls().scrollToArticle(target.id);
}

function withSelected(action: (id: number) => void) {
  const id = articles.selectedId;
  if (id !== null) {
    action(id);
  }
}

function goSubscription(step: 1 | -1) {
  const order = subscriptions.navOrder;
  const index = order.findIndex((entry) => entry.path === route.path);
  const next = order[Math.min(order.length - 1, Math.max(0, index + step))];
  if (next) {
    void router.push(next.path);
  }
}

useKeyboardShortcuts(
  {
    next: () => void move(1, true),
    prev: () => void move(-1, true),
    nextNoOpen: () => void move(1, false),
    prevNoOpen: () => void move(-1, false),
    toggleOpen: () => {
      if (articles.selectedId === null) {
        void move(1, true);
      } else {
        void articles.toggleOpen(articles.selectedId);
      }
    },
    star: () => withSelected((id) => void articles.toggleStar(id)),
    save: () => withSelected((id) => actions.openSaveDialog(id)),
    toggleRead: () => withSelected((id) => void articles.toggleRead(id)),
    openOriginal: () =>
      withSelected((id) => {
        articles.openedOriginal(id);
        actions.openOriginal(articles.find(id)?.link ?? null);
      }),
    summarize: () =>
      withSelected((id) => {
        if (articles.openId !== id) {
          void articles.toggleOpen(id);
        }
        // Videos mit Zusammenfassung des Transkripts brauchen keine der Beschreibung
        if (!articles.find(id)?.videoSummary) {
          ai.summarize(id);
        }
      }),
    reload: () => {
      void articles.reload();
      void subscriptions.refreshCounts();
    },
    markAllRead: () => void actions.markAllRead(),
    viewExpanded: () => void setViewMode('expanded'),
    viewCompact: () => void setViewMode('compact'),
    focusSearch: () => searchInput.value?.focus(),
    goAll: () => void router.push({ name: 'all' }),
    goStarred: () => void router.push({ name: 'starred' }),
    nextSubscription: () => goSubscription(1),
    prevSubscription: () => goSubscription(-1),
    help: openShortcuts,
  },
  { isBlocked: () => document.querySelector('.q-dialog') !== null },
);
</script>
