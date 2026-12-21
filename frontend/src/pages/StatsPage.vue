<template>
  <q-page padding>
    <div style="max-width: 1100px" class="q-mx-auto">
      <h1 class="text-h5 q-mt-none q-mb-sm">Statistiken</h1>
      <p class="text-grey-8">
        Hilft beim Aufräumen: Welche Abos liefern viel, welche liest du, welche sind eingeschlafen
        oder fehlerhaft? Die Zahlen zählen beim Abruf mit und bleiben auch nach dem Löschen alter
        Artikel richtig.
      </p>

      <!-- FA-E.8.4: Neue Artikel pro Tag -->
      <q-card flat bordered class="q-mb-md">
        <q-card-section class="row items-center q-col-gutter-sm q-pb-none">
          <div class="col-12 col-sm text-subtitle1 text-weight-medium">
            Neue Artikel pro Tag
            <span class="text-caption text-grey-8">letzte 30 Tage · {{ dailyTotal }} zusammen</span>
          </div>
          <q-select
            v-model="chartFolderId"
            dense
            outlined
            emit-value
            map-options
            options-dense
            :options="folderOptions"
            aria-label="Diagramm für"
            class="col-12 col-sm-auto"
            style="min-width: 200px"
            data-test="chart-folder"
          />
        </q-card-section>
        <q-card-section>
          <q-skeleton v-if="daily === null" height="180px" />
          <DailyChart v-else :data="daily" />
        </q-card-section>
      </q-card>

      <q-card flat bordered>
        <q-card-section class="row items-center q-gutter-sm">
          <q-toggle v-model="filter.inactive" label="Nur inaktive" data-test="filter-inactive" />
          <q-toggle v-model="filter.failing" label="Nur fehlerhafte" data-test="filter-failing" />
          <q-space />
          <!-- Kartenansicht auf schmalen Bildschirmen hat keine Spaltenköpfe zum Sortieren -->
          <div v-if="$q.screen.lt.sm" class="row no-wrap items-center full-width">
            <q-select
              v-model="pagination.sortBy"
              dense
              outlined
              emit-value
              map-options
              options-dense
              class="col"
              label="Sortieren nach"
              :options="columns.map((c) => ({ label: c.label, value: c.name }))"
            />
            <q-btn
              flat
              round
              dense
              :icon="pagination.descending ? 'arrow_downward' : 'arrow_upward'"
              :aria-label="pagination.descending ? 'Absteigend' : 'Aufsteigend'"
              @click="pagination.descending = !pagination.descending"
            />
          </div>
          <q-btn
            unelevated
            no-caps
            color="negative"
            icon="delete"
            :label="selected.length ? `${selected.length} abbestellen` : 'Abbestellen'"
            :disable="selected.length === 0"
            :loading="removing"
            data-test="stats-unsubscribe"
            @click="unsubscribeSelected"
          />
        </q-card-section>
        <q-table
          v-model:selected="selected"
          flat
          :rows="visibleRows"
          :columns="columns"
          row-key="feedId"
          v-model:pagination="pagination"
          :grid="$q.screen.lt.sm"
          selection="multiple"
          :loading="rows === null"
          hide-pagination
          no-data-label="Keine Abos für diesen Filter."
          data-test="stats-table"
        >
          <template #body-cell-title="scope">
            <q-td :props="scope">
              <router-link
                :to="{ name: 'feed', params: { id: scope.row.feedId } }"
                class="text-primary"
                style="text-decoration: none"
                >{{ scope.row.title }}</router-link
              >
              <q-icon v-if="scope.row.paused" name="pause_circle" color="grey-7" class="q-ml-xs">
                <q-tooltip>Abruf pausiert</q-tooltip>
              </q-icon>
              <div v-if="scope.row.folderName" class="text-caption text-grey-7">
                {{ scope.row.folderName }}
              </div>
            </q-td>
          </template>
          <template #body-cell-lastArticleAt="scope">
            <q-td :props="scope">
              <template v-if="scope.row.lastArticleAt">
                {{ relativeDate(scope.row.lastArticleAt) }}
                <q-tooltip>{{ absoluteDate(scope.row.lastArticleAt) }}</q-tooltip>
              </template>
              <span v-else class="text-grey-7">–</span>
            </q-td>
          </template>
          <template #body-cell-status="scope">
            <q-td :props="scope" :data-test="`stats-status-${scope.row.feedId}`">
              <span class="row no-wrap items-center">
                <q-icon
                  :name="statusIcon(scope.row.status)"
                  :color="statusColor(scope.row.status)"
                  size="18px"
                  class="q-mr-xs"
                />
                {{ STATUS_LABELS[scope.row.status as FeedStatus] }}
              </span>
              <div
                v-if="scope.row.status === 'ERROR'"
                class="text-caption text-grey-8 ellipsis"
                style="max-width: 220px"
              >
                <template v-if="scope.row.errorSince"
                  >seit {{ relativeDate(scope.row.errorSince) }}:
                </template>
                {{ scope.row.lastError }}
                <q-tooltip max-width="360px">{{ scope.row.lastError }}</q-tooltip>
              </div>
            </q-td>
          </template>
        </q-table>
      </q-card>
    </div>
  </q-page>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { useQuasar, type QTableColumn } from 'quasar';
import { api } from '@/api/api';
import type { DailyCount, FeedStat, FeedStatus } from '@/api/types';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import { absoluteDate, relativeDate } from '@/utils/date';
import {
  STATUS_LABELS,
  compareNullable,
  compareStatus,
  filterStats,
  type StatFilter,
} from '@/utils/stats';
import DailyChart from '@/components/DailyChart.vue';

const $q = useQuasar();
const subscriptions = useSubscriptionsStore();

const rows = ref<FeedStat[] | null>(null);
const daily = ref<DailyCount[] | null>(null);
const chartFolderId = ref<number | null>(null);
const filter = reactive<StatFilter>({ inactive: false, failing: false });
const selected = ref<FeedStat[]>([]);
const removing = ref(false);
const pagination = ref({ rowsPerPage: 0, sortBy: 'articlesPerWeek', descending: true });

const visibleRows = computed(() => filterStats(rows.value ?? [], filter));
const dailyTotal = computed(() => (daily.value ?? []).reduce((sum, d) => sum + d.newArticles, 0));

const folderOptions = computed(() => [
  { label: 'Alle Abos', value: null },
  ...subscriptions.folders.map((f) => ({ label: `Ordner: ${f.name}`, value: f.id })),
]);

const numberFormat = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 1 });

const columns: QTableColumn<FeedStat>[] = [
  { name: 'title', label: 'Abo', field: 'title', align: 'left', sortable: true },
  {
    name: 'articlesPerWeek',
    label: 'Artikel pro Woche',
    field: 'articlesPerWeek',
    sortable: true,
    format: (v: number) => numberFormat.format(v),
  },
  {
    name: 'lastArticleAt',
    label: 'Letzter Artikel',
    field: 'lastArticleAt',
    align: 'left',
    sortable: true,
    sort: (a: string | null, b: string | null) => compareNullable(a, b),
    // Für die Kartenansicht auf schmalen Bildschirmen; die Tabelle nutzt eigene Zellen
    format: (v: string | null) => (v ? relativeDate(v) : '–'),
  },
  { name: 'unread', label: 'Ungelesen', field: 'unread', sortable: true },
  {
    name: 'openedPercent',
    label: 'Geöffnet',
    field: 'openedPercent',
    sortable: true,
    sort: (a: number | null, b: number | null) => compareNullable(a, b),
    format: (v: number | null) => (v === null ? '–' : `${v} %`),
  },
  { name: 'starredOrSaved', label: 'Stern / gespeichert', field: 'starredOrSaved', sortable: true },
  {
    name: 'status',
    label: 'Status',
    field: 'status',
    align: 'left',
    sortable: true,
    sort: (a: FeedStatus, b: FeedStatus) => compareStatus(a, b),
    format: (v: FeedStatus, row: FeedStat) =>
      v === 'ERROR' && row.lastError ? `${STATUS_LABELS[v]}: ${row.lastError}` : STATUS_LABELS[v],
  },
];

function statusIcon(status: FeedStatus): string {
  return status === 'ERROR' ? 'error' : status === 'INACTIVE' ? 'bedtime' : 'check_circle';
}

function statusColor(status: FeedStatus): string {
  return status === 'ERROR' ? 'negative' : status === 'INACTIVE' ? 'orange-9' : 'positive';
}

async function loadRows() {
  try {
    rows.value = await api.feedStats();
    const ids = new Set(rows.value.map((r) => r.feedId));
    selected.value = selected.value.filter((r) => ids.has(r.feedId));
  } catch (error) {
    rows.value = [];
    $q.notify({ type: 'negative', message: (error as Error).message });
  }
}

async function loadDaily() {
  try {
    daily.value = await api.dailyStats(30, chartFolderId.value);
  } catch (error) {
    daily.value = [];
    $q.notify({ type: 'negative', message: (error as Error).message });
  }
}

watch(chartFolderId, () => void loadDaily());
// Ausgeblendete Zeilen nicht versehentlich mit abbestellen
watch(visibleRows, (visible) => {
  const ids = new Set(visible.map((r) => r.feedId));
  selected.value = selected.value.filter((r) => ids.has(r.feedId));
});

onMounted(() => {
  void loadRows();
  void loadDaily();
});

/** FA-E.8.2: mehrere Abos auf einmal abbestellen */
function unsubscribeSelected() {
  const chosen = [...selected.value];
  const names = chosen
    .slice(0, 5)
    .map((r) => `„${r.title}“`)
    .join(', ');
  const more = chosen.length > 5 ? ` und ${chosen.length - 5} weitere` : '';
  $q.dialog({
    title: chosen.length === 1 ? 'Abo abbestellen?' : `${chosen.length} Abos abbestellen?`,
    message: `${names}${more} ${chosen.length === 1 ? 'wird' : 'werden'} abbestellt. Artikel mit Stern oder in einem Speicherordner bleiben erhalten.`,
    cancel: { label: 'Abbrechen', flat: true, noCaps: true },
    ok: { label: 'Abbestellen', color: 'negative', unelevated: true, noCaps: true },
  }).onOk(() => void runUnsubscribe(chosen));
}

async function runUnsubscribe(chosen: FeedStat[]) {
  removing.value = true;
  let done = 0;
  try {
    for (const row of chosen) {
      await api.deleteFeed(row.feedId);
      done++;
    }
    $q.notify({
      type: 'positive',
      message: done === 1 ? `„${chosen[0]?.title}“ abbestellt` : `${done} Abos abbestellt`,
    });
  } catch (error) {
    $q.notify({
      type: 'negative',
      message: `Nach ${done} von ${chosen.length} Abos abgebrochen: ${(error as Error).message}`,
    });
  } finally {
    removing.value = false;
    selected.value = [];
    await Promise.all([loadRows(), loadDaily(), subscriptions.load()]);
  }
}
</script>
