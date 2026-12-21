<template>
  <q-btn
    flat
    dense
    no-caps
    size="sm"
    padding="0 4px"
    class="text-grey-8"
    :label="`+${cluster.sources.length} ${cluster.sources.length === 1 ? 'Quelle' : 'Quellen'}`"
    icon-right="expand_more"
    data-test="cluster-badge"
    :aria-label="`Dieselbe Meldung in ${cluster.sources.length} weiteren Abos`"
    @click.stop
  >
    <q-menu anchor="bottom left" self="top left">
      <q-list dense style="min-width: 260px; max-width: 420px">
        <q-item-label header>Auch berichtet von</q-item-label>
        <q-item
          v-for="source in cluster.sources"
          :key="source.id"
          clickable
          tag="a"
          :href="source.link ?? undefined"
          target="_blank"
          rel="noopener noreferrer"
          :disable="!source.link"
        >
          <q-item-section>
            <q-item-label>{{ source.feedTitle }}</q-item-label>
            <q-item-label caption lines="2">{{ source.title || '(ohne Titel)' }}</q-item-label>
          </q-item-section>
          <q-item-section side>
            <q-icon name="open_in_new" size="16px" />
          </q-item-section>
        </q-item>
      </q-list>
    </q-menu>
  </q-btn>
</template>

<script setup lang="ts">
import type { ArticleCluster } from '@/api/types';

defineProps<{ cluster: ArticleCluster }>();
</script>
