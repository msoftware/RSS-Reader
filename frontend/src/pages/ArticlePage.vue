<template>
  <q-page padding>
    <div style="max-width: 860px" class="q-mx-auto">
      <q-btn
        flat
        dense
        no-caps
        icon="arrow_back"
        label="Zur Übersicht"
        class="q-mb-sm"
        :to="article?.feedId ? { name: 'feed', params: { id: article.feedId } } : { name: 'all' }"
      />
      <div v-if="loading" class="q-pa-md">
        <q-skeleton type="text" width="60%" class="text-h5" />
        <q-skeleton type="text" width="30%" />
      </div>
      <div v-else-if="!article" class="text-grey-8 q-pa-md" data-test="article-missing">
        Dieser Artikel existiert nicht mehr.
      </div>
      <q-card v-else flat bordered data-test="single-article">
        <q-card-section class="q-pb-none">
          <h1 class="text-h5 q-my-none">
            <a
              v-if="article.link"
              :href="article.link"
              target="_blank"
              rel="noopener noreferrer"
              class="text-inherit"
              >{{ article.title || '(ohne Titel)' }}</a
            >
            <span v-else>{{ article.title || '(ohne Titel)' }}</span>
          </h1>
          <div class="text-caption text-grey-8 q-mt-xs">
            {{ article.feedTitle }}
            <span v-if="article.author"> · {{ article.author }}</span>
            · {{ absoluteDate(article.publishedAt) }}
          </div>
        </q-card-section>
        <ArticleContent :article="article" />
      </q-card>
    </div>
  </q-page>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import ArticleContent from '@/components/ArticleContent.vue';
import { useArticlesStore } from '@/stores/articles';
import { absoluteDate } from '@/utils/date';

const route = useRoute();
const articles = useArticlesStore();
const loading = ref(true);

const id = computed(() => Number(route.params.id));
const article = computed(() => articles.items.find((a) => a.id === id.value) ?? null);

watch(
  id,
  async (current) => {
    loading.value = true;
    const loaded = await articles.showSingle(current);
    loading.value = false;
    // Wer den Artikel aus einer Benachrichtigung öffnet, liest ihn
    if (loaded) {
      articles.markRead(current);
    }
  },
  { immediate: true },
);
</script>

<style scoped>
.text-inherit {
  color: inherit;
  text-decoration: none;
}
</style>
