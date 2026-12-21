<template>
  <div class="row q-col-gutter-sm">
    <div class="col-12">
      <q-input
        v-model="model.itemSelector"
        outlined
        dense
        label="Eintrag (Selektor für jeden Artikel) *"
        placeholder="article.teaser"
        :disable="disable"
        data-test="scraper-item"
      />
    </div>
    <div class="col-12 col-sm-6">
      <q-input
        v-model="model.titleSelector"
        outlined
        dense
        label="Titel *"
        placeholder="h2"
        hint="relativ zum Eintrag"
        :disable="disable"
        data-test="scraper-title"
      />
    </div>
    <div class="col-12 col-sm-6">
      <q-input
        v-model="model.linkSelector"
        outlined
        dense
        label="Link *"
        placeholder="a.more"
        hint="Attribut href"
        :disable="disable"
        data-test="scraper-link"
      />
    </div>
    <div class="col-12 col-sm-6">
      <q-input
        v-model="model.dateSelector"
        outlined
        dense
        label="Datum"
        placeholder="time[datetime]"
        :disable="disable"
        data-test="scraper-date"
      />
    </div>
    <div class="col-12 col-sm-6">
      <q-input
        v-model="model.dateFormat"
        outlined
        dense
        label="Datumsformat"
        placeholder="dd.MM.yyyy"
        hint="leer = ISO-Datum oder 1.12.2026"
        :disable="disable"
        data-test="scraper-date-format"
      />
    </div>
    <div class="col-12 col-sm-6">
      <q-input
        v-model="model.summarySelector"
        outlined
        dense
        label="Zusammenfassung"
        placeholder="p.lead"
        :disable="disable"
      />
    </div>
    <div class="col-12 col-sm-6">
      <q-input
        v-model="model.imageSelector"
        outlined
        dense
        label="Bild"
        placeholder="img"
        hint="Attribut src"
        :disable="disable"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import type { ScraperConfig } from '@/api/types';

defineProps<{ disable?: boolean }>();
const model = defineModel<ScraperConfig>({ required: true });
</script>
