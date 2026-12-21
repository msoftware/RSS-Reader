<template>
  <div v-if="items.length" class="q-mt-md" data-test="similar-articles">
    <div class="text-subtitle2 text-grey-8 q-mb-xs">Ähnliche Artikel</div>
    <q-list dense bordered separator class="rounded-borders">
      <q-item
        v-for="item in items"
        :key="item.id"
        clickable
        :to="{ name: 'article', params: { id: item.id } }"
      >
        <q-item-section>
          <q-item-label :class="{ 'text-weight-medium': !item.read }">{{
            item.title || '(ohne Titel)'
          }}</q-item-label>
          <q-item-label caption>
            {{ item.feedTitle }} · {{ relativeDate(item.publishedAt) }}
          </q-item-label>
        </q-item-section>
      </q-item>
    </q-list>
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue';
import { api } from '@/api/api';
import type { SimilarArticle } from '@/api/types';
import { relativeDate } from '@/utils/date';

const props = defineProps<{ articleId: number }>();
const items = ref<SimilarArticle[]>([]);

watch(
  () => props.articleId,
  async (id) => {
    items.value = [];
    try {
      items.value = await api.similarArticles(id);
    } catch {
      // Ähnliche Artikel sind ein Zusatz; ohne sie bleibt der Artikel lesbar
    }
  },
  { immediate: true },
);
</script>
