<template>
  <q-card flat bordered class="q-ma-sm">
    <q-card-section class="q-pb-sm" @click="emit('select', article.id)">
      <div class="row no-wrap items-start">
        <div
          v-if="article.feedId !== null"
          class="article-feed-icon"
          data-test="article-feed-icon"
          :aria-label="article.feedTitle ?? undefined"
        >
          <FeedIcon :src="feedIcon" :size="20" />
          <q-tooltip>{{ article.feedTitle }}</q-tooltip>
        </div>
        <div class="col">
          <a
            v-if="article.link"
            :href="article.link"
            target="_blank"
            rel="noopener noreferrer"
            class="text-h6 article-title text-primary"
            style="text-decoration: none; line-height: 1.3"
            @click="articles.openedOriginal(article.id)"
          >
            <span v-if="article.titleHighlight" v-html="article.titleHighlight"></span>
            <span v-else>{{ article.title || '(ohne Titel)' }}</span>
          </a>
          <div v-else class="text-h6 article-title" style="line-height: 1.3">
            <span v-if="article.titleHighlight" v-html="article.titleHighlight"></span>
            <span v-else>{{ article.title || '(ohne Titel)' }}</span>
          </div>
          <div class="text-caption text-grey-8 q-mt-xs">
            <q-icon v-if="article.hidden" name="visibility_off" size="14px" class="q-mr-xs">
              <q-tooltip>Von einer Regel ausgeblendet</q-tooltip>
            </q-icon>
            <span>{{ article.feedTitle }}</span>
            <span v-if="article.author"> · {{ article.author }}</span>
            <span>
              · {{ relativeDate(article.publishedAt) }}
              <q-tooltip>{{ absoluteDate(article.publishedAt) }}</q-tooltip>
            </span>
            <template v-if="article.cluster?.sources.length">
              · <ClusterBadge :cluster="article.cluster" />
            </template>
            <span v-if="length" class="text-no-wrap" data-test="article-length">
              ·
              <q-icon :name="length.icon" size="14px" style="vertical-align: -2px" />
              {{ length.label }}
              <q-tooltip>{{ length.description }}</q-tooltip>
            </span>
          </div>
        </div>
        <q-btn
          flat
          round
          dense
          :icon="article.starred ? 'star' : 'star_border'"
          :color="article.starred ? 'amber-9' : 'grey-7'"
          :aria-label="article.starred ? 'Stern entfernen' : 'Stern setzen'"
          @click.stop="articles.toggleStar(article.id)"
        />
        <q-btn
          flat
          round
          dense
          :icon="article.saveFolderIds.length ? 'bookmark' : 'bookmark_border'"
          :color="article.saveFolderIds.length ? 'primary' : 'grey-7'"
          aria-label="Speichern in …"
          @click.stop="actions.openSaveDialog(article.id)"
        >
          <q-tooltip v-if="article.saveFolderIds.length">{{ savedTooltip }}</q-tooltip>
        </q-btn>
        <q-btn
          v-if="actions.currentSaveFolderId.value !== null"
          flat
          round
          dense
          icon="bookmark_remove"
          color="grey-7"
          aria-label="Aus Ordner entfernen"
          @click.stop="actions.removeFromCurrentFolder(article.id)"
        >
          <q-tooltip>Aus diesem Speicherordner entfernen</q-tooltip>
        </q-btn>
      </div>
      <div v-if="!open" class="row no-wrap q-mt-sm">
        <img
          v-if="article.imageUrl"
          :src="article.imageUrl"
          alt=""
          loading="lazy"
          referrerpolicy="no-referrer"
          class="q-mr-md rounded-borders"
          style="width: 120px; height: 80px; object-fit: cover; flex: none"
          @error="($event.target as HTMLElement).style.display = 'none'"
        />
        <div class="col text-body2">
          <span v-if="article.summaryHighlight" v-html="article.summaryHighlight"></span>
          <span v-else>
            <q-icon
              v-if="article.videoSummary"
              name="smart_display"
              size="16px"
              class="q-mr-xs text-grey-7"
              aria-label="KI-Zusammenfassung des Videos"
            >
              <q-tooltip>KI-Zusammenfassung des Videos</q-tooltip>
            </q-icon>
            {{ article.summary }}
          </span>
        </div>
      </div>
      <q-btn
        flat
        dense
        no-caps
        color="primary"
        class="q-mt-xs"
        :label="open ? 'Weniger anzeigen' : 'Weiterlesen'"
        :icon-right="open ? 'expand_less' : 'expand_more'"
        @click.stop="emit('toggle', article.id)"
      />
    </q-card-section>
    <ArticleContent v-if="open" :article="article" />
  </q-card>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import type { ArticleListItem } from '@/api/types';
import { useArticlesStore } from '@/stores/articles';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import { useSettingsStore } from '@/stores/settings';
import { useArticleActions } from '@/composables/useArticleActions';
import { absoluteDate, relativeDate } from '@/utils/date';
import { lengthInfo } from '@/utils/length';
import ArticleContent from './ArticleContent.vue';
import ClusterBadge from './ClusterBadge.vue';
import FeedIcon from './FeedIcon.vue';

const props = defineProps<{ article: ArticleListItem; open: boolean }>();
const emit = defineEmits<{ toggle: [id: number]; select: [id: number] }>();
const articles = useArticlesStore();
const subscriptions = useSubscriptionsStore();
const actions = useArticleActions();
const settings = useSettingsStore();

/** Icon des Abos wie in der Navigation; gespeicherte Seiten haben keins */
const feedIcon = computed(() => subscriptions.feedById(props.article.feedId)?.faviconUrl ?? null);

/** Lesezeit neben dem Datum (FA-E.7.2) */
const length = computed(() => lengthInfo(props.article, settings.settings.showVideoDuration));

const savedTooltip = computed(
  () =>
    'Gespeichert in: ' +
    props.article.saveFolderIds
      .map((id) => subscriptions.saveFolderById(id)?.name ?? '?')
      .join(', '),
);
</script>
