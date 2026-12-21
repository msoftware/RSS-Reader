<template>
  <div data-test="web-preview">
    <div class="text-caption text-grey-8 q-mb-xs">
      {{ preview.valid }} von {{ preview.total }} Einträgen vollständig<template
        v-if="preview.total > preview.items.length"
        >, die ersten {{ preview.items.length }} werden gezeigt</template
      >.
    </div>
    <div v-if="!preview.items.length" class="text-negative">
      Mit dem Selektor für den Eintrag wurde nichts gefunden.
    </div>
    <q-list v-else bordered separator dense class="rounded-borders">
      <q-item v-for="(item, index) in preview.items" :key="index">
        <q-item-section avatar style="min-width: 28px">
          <q-icon
            :name="item.missing.length ? 'block' : 'check_circle'"
            :color="item.missing.length ? 'negative' : 'positive'"
            size="18px"
          />
        </q-item-section>
        <q-item-section>
          <q-item-label class="text-weight-medium">{{ item.title ?? '(ohne Titel)' }}</q-item-label>
          <q-item-label caption class="ellipsis">{{ item.link ?? '(ohne Link)' }}</q-item-label>
          <q-item-label caption>
            <span v-if="item.missing.length" class="text-negative">
              Übersprungen, es fehlt: {{ item.missing.join(', ') }}
            </span>
            <span v-else-if="item.dateFound && item.publishedAt">{{
              absoluteDate(item.publishedAt)
            }}</span>
            <span v-else>Kein Datum, es gilt der Zeitpunkt des Abrufs</span>
          </q-item-label>
        </q-item-section>
        <q-item-section v-if="item.imageUrl" side>
          <q-icon name="image" size="18px"
            ><q-tooltip>{{ item.imageUrl }}</q-tooltip></q-icon
          >
        </q-item-section>
      </q-item>
    </q-list>
  </div>
</template>

<script setup lang="ts">
import type { WebPreview } from '@/api/types';
import { absoluteDate } from '@/utils/date';

defineProps<{ preview: WebPreview }>();
</script>
