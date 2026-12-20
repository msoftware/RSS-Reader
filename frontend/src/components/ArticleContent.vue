<template>
  <div class="q-px-md q-pb-md">
    <div class="row items-center q-gutter-xs q-py-sm" role="toolbar" aria-label="Artikelaktionen">
      <q-btn
        flat
        dense
        no-caps
        :icon="article.starred ? 'star' : 'star_border'"
        :color="article.starred ? 'amber-9' : undefined"
        :label="article.starred ? 'Stern entfernen' : 'Stern'"
        @click.stop="articles.toggleStar(article.id)"
      />
      <q-btn
        flat
        dense
        no-caps
        :icon="article.saveFolderIds.length ? 'bookmark' : 'bookmark_border'"
        label="Speichern in …"
        @click.stop="actions.openSaveDialog(article.id)"
      />
      <q-btn
        flat
        dense
        no-caps
        :icon="article.read ? 'mark_email_unread' : 'drafts'"
        :label="article.read ? 'Als ungelesen markieren' : 'Als gelesen markieren'"
        @click.stop="articles.toggleRead(article.id)"
      />
      <q-btn
        v-if="actions.currentSaveFolderId.value !== null"
        flat
        dense
        no-caps
        icon="bookmark_remove"
        label="Aus Ordner entfernen"
        @click.stop="actions.removeFromCurrentFolder(article.id)"
      />
      <q-btn
        flat
        dense
        no-caps
        icon="rule"
        label="Regel erstellen"
        data-test="create-rule"
        @click.stop="actions.createRule(article)"
      />
      <q-btn
        v-if="article.link"
        flat
        dense
        no-caps
        icon="open_in_new"
        label="Original öffnen"
        :href="article.link"
        target="_blank"
        rel="noopener noreferrer"
        @click.stop
      />
    </div>
    <div v-if="detail === undefined" class="q-py-sm">
      <q-skeleton type="text" width="90%" />
      <q-skeleton type="text" width="80%" />
      <q-skeleton type="text" width="85%" />
    </div>
    <!-- Inhalt ist im Backend mit jsoup bereinigt (FA-2.6) -->
    <div v-else-if="detail?.content" class="article-content" v-html="detail.content"></div>
    <div v-else class="text-grey-8">Dieser Artikel hat keinen Inhalt.</div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import type { ArticleListItem } from '@/api/types';
import { useArticlesStore } from '@/stores/articles';
import { useArticleActions } from '@/composables/useArticleActions';

const props = defineProps<{ article: ArticleListItem }>();
const articles = useArticlesStore();
const actions = useArticleActions();

const detail = computed(() => articles.details[props.article.id]);
</script>
