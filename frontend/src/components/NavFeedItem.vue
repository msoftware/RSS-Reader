<template>
  <q-item
    clickable
    dense
    :to="{ name: 'feed', params: { id: feed.id } }"
    active-class="nav-active"
    :class="{ 'drop-target': dropActive }"
    draggable="true"
    :data-test="`nav-feed-${feed.id}`"
  >
    <q-item-section avatar style="min-width: 28px">
      <FeedIcon :src="feed.faviconUrl" />
    </q-item-section>
    <q-item-section class="ellipsis-1" :class="{ 'nav-unread': feed.unreadCount > 0 }">
      {{ feed.title }}
    </q-item-section>
    <q-item-section v-if="feed.paused" side>
      <q-icon name="pause_circle" color="grey-7" size="18px" aria-label="Abruf pausiert">
        <q-tooltip>Abruf pausiert</q-tooltip>
      </q-icon>
    </q-item-section>
    <q-item-section v-if="feed.errorCount > 0" side>
      <q-icon
        name="warning"
        color="orange-9"
        size="18px"
        :aria-label="`Fehler: ${feed.lastError ?? ''}`"
      >
        <q-tooltip>{{ feed.lastError }}</q-tooltip>
      </q-icon>
    </q-item-section>
    <q-item-section side>
      <q-badge v-if="feed.unreadCount" color="primary" :label="feed.unreadCount" />
    </q-item-section>
    <q-menu touch-position context-menu>
      <q-list dense style="min-width: 180px">
        <q-item v-close-popup clickable @click="emit('rename', feed)">
          <q-item-section>Umbenennen</q-item-section>
        </q-item>
        <q-item v-close-popup clickable @click="emit('move', feed)">
          <q-item-section>Verschieben</q-item-section>
        </q-item>
        <q-item v-close-popup clickable @click="emit('refresh', feed)">
          <q-item-section>Abrufen</q-item-section>
        </q-item>
        <q-item v-close-popup clickable data-test="feed-settings" @click="emit('settings', feed)">
          <q-item-section>Feed-Einstellungen …</q-item-section>
        </q-item>
        <q-item
          v-close-popup
          clickable
          data-test="feed-notify"
          @click="emit('toggle-notify', feed)"
        >
          <q-item-section>Bei neuen Artikeln benachrichtigen</q-item-section>
          <q-item-section side>
            <q-icon
              :name="feed.notifyOnNew ? 'check_box' : 'check_box_outline_blank'"
              size="18px"
            />
          </q-item-section>
        </q-item>
        <q-separator />
        <q-item v-close-popup clickable @click="emit('remove', feed)">
          <q-item-section class="text-negative">Abbestellen</q-item-section>
        </q-item>
      </q-list>
    </q-menu>
  </q-item>
</template>

<script setup lang="ts">
import type { Feed } from '@/api/types';
import FeedIcon from './FeedIcon.vue';

defineProps<{ feed: Feed; dropActive: boolean }>();
const emit = defineEmits<{
  rename: [feed: Feed];
  move: [feed: Feed];
  refresh: [feed: Feed];
  settings: [feed: Feed];
  'toggle-notify': [feed: Feed];
  remove: [feed: Feed];
}>();
</script>
