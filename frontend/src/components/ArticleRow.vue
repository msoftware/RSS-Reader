<template>
  <div>
    <q-item
      clickable
      dense
      class="q-py-xs"
      :aria-expanded="open"
      @click="emit('toggle', article.id)"
    >
      <q-item-section side class="q-pr-sm">
        <q-btn
          flat
          round
          dense
          size="sm"
          :icon="article.starred ? 'star' : 'star_border'"
          :color="article.starred ? 'amber-9' : 'grey-7'"
          :aria-label="article.starred ? 'Stern entfernen' : 'Stern setzen'"
          @click.stop="articles.toggleStar(article.id)"
        />
      </q-item-section>
      <q-item-section
        v-if="article.feedId !== null"
        side
        class="q-pr-sm"
        data-test="article-feed-icon"
        :aria-label="article.feedTitle ?? undefined"
      >
        <FeedIcon :src="feedIcon" />
        <q-tooltip>{{ article.feedTitle }}</q-tooltip>
      </q-item-section>
      <q-item-section class="gt-xs compact-feed">
        <div class="ellipsis-1 text-grey-8 text-caption">{{ article.feedTitle }}</div>
      </q-item-section>
      <q-item-section class="compact-title">
        <div class="ellipsis-1">
          <span
            v-if="article.titleHighlight"
            class="article-title"
            v-html="article.titleHighlight"
          ></span>
          <span v-else class="article-title">{{ article.title || '(ohne Titel)' }}</span>
          <span v-if="article.summary" class="text-grey-7">
            –
            <q-icon
              v-if="article.videoSummary"
              name="smart_display"
              size="14px"
              aria-label="KI-Zusammenfassung des Videos"
            />
            {{ article.summary }}</span
          >
        </div>
      </q-item-section>
      <q-item-section side class="q-pl-sm">
        <div class="row items-center no-wrap q-gutter-x-xs">
          <q-icon v-if="article.hidden" name="visibility_off" size="16px" color="grey-7">
            <q-tooltip>Von einer Regel ausgeblendet</q-tooltip>
          </q-icon>
          <span
            v-if="article.cluster?.sources.length"
            class="text-caption text-grey-8"
            data-test="cluster-count"
            >+{{ article.cluster.sources.length }}
            <q-tooltip
              >Dieselbe Meldung auch bei
              {{ article.cluster.sources.map((s) => s.feedTitle).join(', ') }}</q-tooltip
            >
          </span>
          <q-icon v-if="article.saveFolderIds.length" name="bookmark" size="16px" color="primary">
            <q-tooltip>{{ savedTooltip }}</q-tooltip>
          </q-icon>
          <span class="text-caption text-grey-8">
            {{ relativeDate(article.publishedAt) }}
            <q-tooltip>
              {{ absoluteDate(article.publishedAt)
              }}<template v-if="length"><br />{{ length.description }}</template>
            </q-tooltip>
          </span>
        </div>
      </q-item-section>
    </q-item>
    <ArticleContent v-if="open" :article="article" />
    <q-separator />
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import type { ArticleListItem } from '@/api/types';
import { useArticlesStore } from '@/stores/articles';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import { useSettingsStore } from '@/stores/settings';
import { absoluteDate, relativeDate } from '@/utils/date';
import { lengthInfo } from '@/utils/length';
import ArticleContent from './ArticleContent.vue';
import FeedIcon from './FeedIcon.vue';

const props = defineProps<{ article: ArticleListItem; open: boolean }>();
const emit = defineEmits<{ toggle: [id: number] }>();
const articles = useArticlesStore();
const subscriptions = useSubscriptionsStore();
const settings = useSettingsStore();

/** Icon des Abos wie in der Navigation; gespeicherte Seiten haben keins */
const feedIcon = computed(() => subscriptions.feedById(props.article.feedId)?.faviconUrl ?? null);

/** In der kompakten Ansicht nur im Tooltip (FA-E.7.2) */
const length = computed(() => lengthInfo(props.article, settings.settings.showVideoDuration));

const savedTooltip = computed(
  () =>
    'Gespeichert in: ' +
    props.article.saveFolderIds
      .map((id) => subscriptions.saveFolderById(id)?.name ?? '?')
      .join(', '),
);
</script>

<style lang="scss">
.compact-feed {
  flex: 0 0 160px;
  max-width: 160px;
  min-width: 0;
  padding-right: 12px;
}

.compact-title,
.compact-feed {
  overflow: hidden;

  > .ellipsis-1 {
    max-width: 100%;
  }
}

.compact-title {
  min-width: 0;
}
</style>
