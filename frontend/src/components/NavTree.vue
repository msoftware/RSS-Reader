<template>
  <q-list dense padding class="nav-tree" aria-label="Navigation">
    <q-item clickable :to="{ name: 'all' }" exact active-class="nav-active" data-test="nav-all">
      <q-item-section avatar><q-icon name="home" /></q-item-section>
      <q-item-section :class="{ 'nav-unread': subscriptions.totalUnread > 0 }"
        >Alle Artikel</q-item-section
      >
      <q-item-section side>
        <q-badge
          v-if="subscriptions.totalUnread"
          color="primary"
          :label="subscriptions.totalUnread"
        />
      </q-item-section>
    </q-item>
    <q-item clickable :to="{ name: 'starred' }" active-class="nav-active" data-test="nav-starred">
      <q-item-section avatar><q-icon name="star" color="amber-9" /></q-item-section>
      <q-item-section>Mit Stern</q-item-section>
      <q-item-section side>
        <span class="text-caption text-grey-8">{{ subscriptions.starredCount || '' }}</span>
      </q-item-section>
    </q-item>
    <q-item clickable :to="{ name: 'pages' }" active-class="nav-active" data-test="nav-pages">
      <q-item-section avatar><q-icon name="web" /></q-item-section>
      <q-item-section :class="{ 'nav-unread': subscriptions.pagesUnread > 0 }"
        >Gespeicherte Seiten</q-item-section
      >
      <q-item-section side>
        <q-badge
          v-if="subscriptions.pagesUnread"
          color="primary"
          :label="subscriptions.pagesUnread"
        />
      </q-item-section>
    </q-item>

    <q-item-label header class="row items-center q-pr-sm">
      <span class="col">Speicherordner</span>
      <q-btn
        flat
        round
        dense
        size="sm"
        icon="create_new_folder"
        aria-label="Speicherordner anlegen"
        @click="createSaveFolder"
      >
        <q-tooltip>Speicherordner anlegen</q-tooltip>
      </q-btn>
    </q-item-label>
    <q-item
      v-for="folder in subscriptions.saveFolders"
      :key="`saved-${folder.id}`"
      clickable
      :to="{ name: 'saved', params: { id: folder.id } }"
      active-class="nav-active"
    >
      <q-item-section avatar><q-icon name="bookmark" color="primary" /></q-item-section>
      <q-item-section class="ellipsis-1">{{ folder.name }}</q-item-section>
      <q-item-section side>
        <span class="text-caption text-grey-8">{{ folder.articleCount || '' }}</span>
      </q-item-section>
      <q-menu touch-position context-menu>
        <q-list dense style="min-width: 180px">
          <q-item v-close-popup clickable @click="renameSaveFolder(folder)">
            <q-item-section>Umbenennen</q-item-section>
          </q-item>
          <q-item v-close-popup clickable @click="deleteSaveFolder(folder)">
            <q-item-section class="text-negative">Löschen</q-item-section>
          </q-item>
        </q-list>
      </q-menu>
    </q-item>

    <q-item-label header class="row items-center q-pr-sm">
      <span class="col">Abos</span>
      <q-btn
        flat
        round
        dense
        size="sm"
        icon="create_new_folder"
        aria-label="Feed-Ordner anlegen"
        @click="createFeedFolder"
      >
        <q-tooltip>Feed-Ordner anlegen</q-tooltip>
      </q-btn>
    </q-item-label>

    <q-expansion-item
      v-for="folder in subscriptions.folders"
      :key="`folder-${folder.id}`"
      :model-value="expanded[folder.id] ?? true"
      @update:model-value="setExpanded(folder.id, $event)"
      dense
      expand-icon-toggle
      :to="{ name: 'folder', params: { id: folder.id } }"
      active-class="nav-active"
      :header-class="{ 'drop-target': dropTarget === `folder-${folder.id}` }"
      :content-inset-level="0.3"
      draggable="true"
      @dragstart.stop="onDragStart($event, { type: 'folder', id: folder.id })"
      @dragover.prevent="dropTarget = `folder-${folder.id}`"
      @dragleave="dropTarget = null"
      @drop.prevent.stop="onDropOnFolder(folder.id)"
    >
      <template #header>
        <q-item-section avatar><q-icon name="folder" color="grey-7" /></q-item-section>
        <q-item-section class="ellipsis-1" :class="{ 'nav-unread': folder.unreadCount > 0 }">
          {{ folder.name }}
        </q-item-section>
        <q-item-section side>
          <q-badge v-if="folder.unreadCount" color="primary" :label="folder.unreadCount" />
        </q-item-section>
        <q-menu touch-position context-menu>
          <q-list dense style="min-width: 180px">
            <q-item v-close-popup clickable @click="renameFeedFolder(folder)">
              <q-item-section>Umbenennen</q-item-section>
            </q-item>
            <q-item v-close-popup clickable @click="refreshFolder(folder)">
              <q-item-section>Abrufen</q-item-section>
            </q-item>
            <q-item v-close-popup clickable @click="deleteFeedFolder(folder)">
              <q-item-section class="text-negative">Löschen</q-item-section>
            </q-item>
          </q-list>
        </q-menu>
      </template>
      <NavFeedItem
        v-for="feed in folder.feeds"
        :key="`feed-${feed.id}`"
        :feed="feed"
        :drop-active="dropTarget === `feed-${feed.id}`"
        @dragstart="onDragStart($event, { type: 'feed', id: feed.id })"
        @dragover.prevent="dropTarget = `feed-${feed.id}`"
        @dragleave="dropTarget = null"
        @drop.prevent.stop="onDropOnFeed(feed)"
        @rename="renameFeed"
        @move="moveFeed"
        @refresh="refreshFeed"
        @settings="openSettings"
        @toggle-notify="toggleNotify"
        @remove="unsubscribe"
      />
    </q-expansion-item>

    <q-item-label
      v-if="subscriptions.folders.length && subscriptions.ungroupedFeeds.length"
      header
      class="q-pt-sm q-pb-xs"
      :class="{ 'drop-target': dropTarget === 'ungrouped' }"
      @dragover.prevent="dropTarget = 'ungrouped'"
      @dragleave="dropTarget = null"
      @drop.prevent.stop="onDropOnUngrouped"
    >
      Ohne Ordner
    </q-item-label>
    <NavFeedItem
      v-for="feed in subscriptions.ungroupedFeeds"
      :key="`feed-${feed.id}`"
      :feed="feed"
      :drop-active="dropTarget === `feed-${feed.id}`"
      @dragstart="onDragStart($event, { type: 'feed', id: feed.id })"
      @dragover.prevent="dropTarget = `feed-${feed.id}`"
      @dragleave="dropTarget = null"
      @drop.prevent.stop="onDropOnFeed(feed)"
      @rename="renameFeed"
      @move="moveFeed"
      @refresh="refreshFeed"
      @settings="openSettings"
      @toggle-notify="toggleNotify"
      @remove="unsubscribe"
    />
    <q-item v-if="subscriptions.data && !subscriptions.hasFeeds" class="text-grey-8 text-caption">
      <q-item-section>Noch keine Abos.</q-item-section>
    </q-item>
  </q-list>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue';
import { useQuasar } from 'quasar';
import { useRoute, useRouter } from 'vue-router';
import { api } from '@/api/api';
import type { Feed, FeedFolder, SaveFolder } from '@/api/types';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import { useArticlesStore } from '@/stores/articles';
import NavFeedItem from './NavFeedItem.vue';
import FeedSettingsDialog from './FeedSettingsDialog.vue';

const $q = useQuasar();
const route = useRoute();
const router = useRouter();
const subscriptions = useSubscriptionsStore();
const articles = useArticlesStore();

// Auf- und zugeklappte Feed-Ordner bleiben über Neuladen hinweg erhalten
const EXPANDED_KEY = 'rss-reader.expanded-folders';
const expanded = reactive<Record<number, boolean>>(readExpanded());

function readExpanded(): Record<number, boolean> {
  try {
    return JSON.parse(localStorage.getItem(EXPANDED_KEY) ?? '{}') as Record<number, boolean>;
  } catch {
    return {};
  }
}

function setExpanded(id: number, value: boolean) {
  expanded[id] = value;
  try {
    localStorage.setItem(EXPANDED_KEY, JSON.stringify(expanded));
  } catch {
    // Speicher nicht verfügbar: Zustand gilt nur für diese Sitzung
  }
}
const dropTarget = ref<string | null>(null);
let dragged: { type: 'feed' | 'folder'; id: number } | null = null;

function notifyError(error: unknown) {
  $q.notify({ type: 'negative', message: (error as Error).message });
}

async function afterChange() {
  await subscriptions.load();
}

function prompt(
  title: string,
  label: string,
  value: string,
  onOk: (name: string) => Promise<void>,
) {
  $q.dialog({
    title,
    prompt: {
      model: value,
      type: 'text',
      label,
      isValid: (v: string) => v.trim().length > 0 && v.length <= 100,
    },
    cancel: { label: 'Abbrechen', flat: true, noCaps: true },
    ok: { label: 'Speichern', color: 'primary', unelevated: true, noCaps: true },
  }).onOk((name: string) => {
    onOk(name.trim()).catch(notifyError);
  });
}

function confirm(title: string, message: string, okLabel: string, onOk: () => Promise<void>) {
  $q.dialog({
    title,
    message,
    cancel: { label: 'Abbrechen', flat: true, noCaps: true },
    ok: { label: okLabel, color: 'negative', unelevated: true, noCaps: true },
  }).onOk(() => {
    onOk().catch(notifyError);
  });
}

function isCurrent(name: string, id: number) {
  return route.name === name && Number(route.params.id) === id;
}

// --- Speicherordner (FA-6.1) ---

function createSaveFolder() {
  prompt('Neuer Speicherordner', 'Name', '', async (name) => {
    await api.createSaveFolder(name);
    await afterChange();
  });
}

function renameSaveFolder(folder: SaveFolder) {
  prompt('Speicherordner umbenennen', 'Name', folder.name, async (name) => {
    await api.renameSaveFolder(folder.id, name);
    await afterChange();
  });
}

function deleteSaveFolder(folder: SaveFolder) {
  confirm(
    'Speicherordner löschen?',
    `„${folder.name}“ wird gelöscht. Die Artikel selbst bleiben erhalten.`,
    'Löschen',
    async () => {
      await api.deleteSaveFolder(folder.id);
      articles.items.forEach((a) => {
        a.saveFolderIds = a.saveFolderIds.filter((id) => id !== folder.id);
      });
      await afterChange();
      if (isCurrent('saved', folder.id)) {
        await router.push({ name: 'all' });
      }
    },
  );
}

// --- Feed-Ordner (FA-1.5) ---

function createFeedFolder() {
  prompt('Neuer Feed-Ordner', 'Name', '', async (name) => {
    await api.createFeedFolder(name);
    await afterChange();
  });
}

function renameFeedFolder(folder: FeedFolder) {
  prompt('Feed-Ordner umbenennen', 'Name', folder.name, async (name) => {
    await api.renameFeedFolder(folder.id, name);
    await afterChange();
  });
}

function deleteFeedFolder(folder: FeedFolder) {
  confirm(
    'Feed-Ordner löschen?',
    `„${folder.name}“ wird gelöscht. Seine Abos wandern nach „Ohne Ordner“.`,
    'Löschen',
    async () => {
      await api.deleteFeedFolder(folder.id);
      await afterChange();
      if (isCurrent('folder', folder.id)) {
        await router.push({ name: 'all' });
      }
    },
  );
}

async function refreshFolder(folder: FeedFolder) {
  try {
    const results = await Promise.all(folder.feeds.map((f) => api.refreshFeed(f.id)));
    const created = results.reduce((sum, r) => sum + r.newArticles, 0);
    $q.notify({ type: 'positive', message: `${created} neue Artikel in „${folder.name}“` });
    await afterChange();
  } catch (error) {
    notifyError(error);
  }
}

// --- Abos (FA-1.4) ---

function renameFeed(feed: Feed) {
  prompt(
    'Abo umbenennen',
    'Name (leer = Name aus dem Feed)',
    feed.customTitle ?? feed.title,
    async (name) => {
      await api.updateFeed(feed.id, { customTitle: name });
      await afterChange();
    },
  );
}

function moveFeed(feed: Feed) {
  $q.dialog({
    title: 'Abo verschieben',
    message: `In welchen Feed-Ordner soll „${feed.title}“?`,
    options: {
      type: 'radio',
      model: String(feed.folderId ?? ''),
      items: [
        { label: 'Ohne Ordner', value: '' },
        ...subscriptions.folders.map((f) => ({ label: f.name, value: String(f.id) })),
      ],
    },
    cancel: { label: 'Abbrechen', flat: true, noCaps: true },
    ok: { label: 'Verschieben', color: 'primary', unelevated: true, noCaps: true },
  }).onOk((value: string) => {
    api
      .updateFeed(feed.id, { folderId: value === '' ? null : Number(value) })
      .then(afterChange)
      .catch(notifyError);
  });
}

/** Feed-Einstellungen (Abschnitt 10.6) */
function openSettings(feed: Feed) {
  $q.dialog({ component: FeedSettingsDialog, componentProps: { feed } }).onOk(
    (result: { saved: boolean; reprocessed: boolean }) => {
      void afterChange().then(() =>
        result.reprocessed && isCurrent('feed', feed.id) ? articles.reload() : undefined,
      );
    },
  );
}

/** „Bei neuen Artikeln benachrichtigen“ (FA-E.3.7) */
async function toggleNotify(feed: Feed) {
  try {
    const updated = await api.setFeedNotify(feed.id, !feed.notifyOnNew);
    feed.notifyOnNew = updated.notifyOnNew;
    $q.notify({
      type: 'positive',
      message: updated.notifyOnNew
        ? `Benachrichtigung für „${feed.title}“ eingeschaltet`
        : `Benachrichtigung für „${feed.title}“ ausgeschaltet`,
      timeout: 2000,
    });
  } catch (error) {
    notifyError(error);
  }
}

async function refreshFeed(feed: Feed) {
  try {
    const result = await api.refreshFeed(feed.id);
    if (result.status === 'ERROR') {
      $q.notify({ type: 'negative', message: `Abruf fehlgeschlagen: ${result.error ?? ''}` });
    } else {
      $q.notify({
        type: 'positive',
        message: `${result.newArticles} neue Artikel in „${result.feed.title}“`,
      });
    }
    await afterChange();
    if (isCurrent('feed', feed.id) && result.newArticles > 0) {
      await articles.reload();
    }
  } catch (error) {
    notifyError(error);
  }
}

function unsubscribe(feed: Feed) {
  confirm(
    'Abo abbestellen?',
    `„${feed.title}“ wird abbestellt. Artikel mit Stern oder in einem Speicherordner bleiben erhalten.`,
    'Abbestellen',
    async () => {
      await api.deleteFeed(feed.id);
      await afterChange();
      $q.notify({ type: 'positive', message: `„${feed.title}“ abbestellt` });
      if (isCurrent('feed', feed.id)) {
        await router.push({ name: 'all' });
      } else {
        await articles.reload();
      }
    },
  );
}

// --- Drag-and-drop (FA-1.6) ---

function onDragStart(event: DragEvent, item: { type: 'feed' | 'folder'; id: number }) {
  dragged = item;
  event.dataTransfer?.setData('text/plain', `${item.type}:${item.id}`);
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move';
  }
}

async function run(action: () => Promise<void>) {
  dropTarget.value = null;
  const item = dragged;
  dragged = null;
  if (!item) {
    return;
  }
  try {
    await action();
    await afterChange();
  } catch (error) {
    notifyError(error);
  }
}

function onDropOnFolder(folderId: number) {
  const item = dragged;
  void run(async () => {
    if (item?.type === 'feed') {
      await api.updateFeed(item.id, { folderId });
    } else if (item?.type === 'folder' && item.id !== folderId) {
      const ids = subscriptions.folders.map((f) => f.id).filter((id) => id !== item.id);
      ids.splice(ids.indexOf(folderId), 0, item.id);
      await api.reorderFeedFolders(ids);
    }
  });
}

function onDropOnUngrouped() {
  const item = dragged;
  void run(async () => {
    if (item?.type === 'feed') {
      await api.updateFeed(item.id, { folderId: null });
    }
  });
}

/** Abo vor einem anderen Abo einsortieren, dabei dessen Feed-Ordner übernehmen. */
function onDropOnFeed(target: Feed) {
  const item = dragged;
  void run(async () => {
    if (item?.type !== 'feed' || item.id === target.id) {
      return;
    }
    const source = subscriptions.feedById(item.id);
    if (source && source.folderId !== target.folderId) {
      await api.updateFeed(item.id, { folderId: target.folderId });
    }
    const ids = subscriptions.allFeeds.map((f) => f.id).filter((id) => id !== item.id);
    ids.splice(ids.indexOf(target.id), 0, item.id);
    await api.reorderFeeds(ids);
  });
}
</script>

<style lang="scss">
.nav-active {
  color: $primary;
  background: rgba(26, 95, 180, 0.08);
}

.body--dark .nav-active {
  color: #8ab4f8;
  background: rgba(138, 180, 248, 0.12);
}
</style>
