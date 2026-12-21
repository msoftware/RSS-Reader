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
      <div v-if="summaryFeature.shown && !summary">
        <q-btn
          flat
          dense
          no-caps
          icon="auto_awesome"
          label="Zusammenfassen"
          :disable="!summaryFeature.available"
          data-test="ai-summarize"
          @click.stop="ai.summarize(article.id)"
        />
        <q-tooltip>{{ summaryFeature.reason ?? 'Kernpunkte mit KI zusammenfassen (z)' }}</q-tooltip>
      </div>
      <q-btn
        v-if="actions.currentSaveFolderId.value !== null"
        flat
        dense
        no-caps
        icon="bookmark_remove"
        label="Aus Ordner entfernen"
        @click.stop="actions.removeFromCurrentFolder(article.id)"
      />
      <template v-if="article.origin === 'PAGE'">
        <q-btn
          flat
          dense
          no-caps
          icon="refresh"
          label="Erneut laden"
          :loading="refetching"
          data-test="page-refetch"
          @click.stop="refetch"
        />
        <q-btn
          flat
          dense
          no-caps
          icon="delete"
          label="Seite löschen"
          data-test="page-delete"
          @click.stop="removePage"
        />
      </template>
      <q-btn
        v-else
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
        @click.stop="articles.openedOriginal(article.id)"
      />
    </div>
    <q-banner
      v-if="article.fetchFailed"
      dense
      rounded
      class="bg-orange-1 text-orange-10 q-mb-sm"
      data-test="page-fetch-failed"
    >
      <template #avatar><q-icon name="warning" color="orange-9" /></template>
      Die Seite ließ sich beim Speichern nicht laden. „Erneut laden“ versucht es noch einmal.
    </q-banner>
    <AiSummary v-if="summary" :state="summary" />
    <div v-if="article.cluster?.sources.length" class="text-caption text-grey-8 q-mb-sm">
      Dieselbe Meldung auch bei:
      <template v-for="(source, i) in article.cluster.sources" :key="source.id">
        <span v-if="i > 0">, </span>
        <a
          v-if="source.link"
          :href="source.link"
          target="_blank"
          rel="noopener noreferrer"
          @click.stop
          >{{ source.feedTitle }}</a
        >
        <span v-else>{{ source.feedTitle }}</span>
      </template>
    </div>
    <div v-if="detail === undefined" class="q-py-sm">
      <q-skeleton type="text" width="90%" />
      <q-skeleton type="text" width="80%" />
      <q-skeleton type="text" width="85%" />
    </div>
    <!-- Inhalt ist im Backend mit jsoup bereinigt (FA-2.6) -->
    <div v-else-if="detail?.content" class="article-content" v-html="detail.content"></div>
    <div v-else class="text-grey-8">Dieser Artikel hat keinen Inhalt.</div>
    <SimilarArticles v-if="similarFeature.available" :article-id="article.id" />
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useQuasar } from 'quasar';
import type { ArticleListItem } from '@/api/types';
import { useArticlesStore } from '@/stores/articles';
import { useArticleActions } from '@/composables/useArticleActions';
import { useAiStore } from '@/stores/ai';
import AiSummary from '@/components/AiSummary.vue';
import SimilarArticles from '@/components/SimilarArticles.vue';

const props = defineProps<{ article: ArticleListItem }>();
const articles = useArticlesStore();
const actions = useArticleActions();

const detail = computed(() => articles.details[props.article.id]);
const $q = useQuasar();
const refetching = ref(false);
const ai = useAiStore();
const summaryFeature = computed(() => ai.feature('summary'));
const similarFeature = computed(() => ai.feature('similar'));
const summary = computed(() => ai.summaries[props.article.id]);

// Gespeicherte Zusammenfassung erscheint beim Öffnen sofort (FA-K.3)
watch(
  () => [props.article.id, summaryFeature.value.shown] as const,
  ([id, shown]) => {
    if (shown) {
      void ai.loadCachedSummary(id);
    }
  },
  { immediate: true },
);

/** FA-E.4.4: gespeicherte Seite erneut laden */
async function refetch() {
  refetching.value = true;
  try {
    await articles.refetchPage(props.article.id);
    $q.notify({ type: 'positive', message: 'Seite neu geladen', timeout: 1500 });
  } catch (error) {
    $q.notify({ type: 'negative', message: (error as Error).message });
  } finally {
    refetching.value = false;
  }
}

function removePage() {
  $q.dialog({
    title: 'Seite löschen?',
    message: `„${props.article.title ?? props.article.link ?? ''}“ wird auch aus allen Speicherordnern entfernt.`,
    cancel: { label: 'Abbrechen', flat: true, noCaps: true },
    ok: { label: 'Löschen', color: 'negative', unelevated: true, noCaps: true },
  }).onOk(() => {
    articles.deletePage(props.article.id).then(
      () => $q.notify({ type: 'positive', message: 'Seite gelöscht', timeout: 1500 }),
      (error: unknown) => $q.notify({ type: 'negative', message: (error as Error).message }),
    );
  });
}
</script>
