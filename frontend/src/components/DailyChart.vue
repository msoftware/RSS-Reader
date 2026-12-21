<template>
  <div ref="root" class="daily-chart" data-test="daily-chart">
    <svg
      :width="width"
      :height="HEIGHT"
      role="img"
      :aria-label="summary"
      @mouseleave="hover = null"
    >
      <!-- Hilfslinien zurückhaltend, Beschriftung in Textfarbe -->
      <g v-for="tick in ticks" :key="tick.value">
        <line
          :x1="PAD_LEFT"
          :x2="width - PAD_RIGHT"
          :y1="tick.y"
          :y2="tick.y"
          class="grid"
          :class="{ baseline: tick.value === 0 }"
        />
        <text :x="PAD_LEFT - 6" :y="tick.y + 4" text-anchor="end" class="axis">
          {{ tick.value }}
        </text>
      </g>
      <g v-for="(bar, index) in bars" :key="bar.day">
        <path v-if="bar.height > 0" :d="bar.path" :class="['bar', { active: hover === index }]" />
        <text v-if="bar.label" :x="bar.center" :y="HEIGHT - 6" text-anchor="middle" class="axis">
          {{ bar.label }}
        </text>
        <!-- Trefferfläche über die ganze Höhe, größer als der Balken -->
        <rect
          :x="bar.slotX"
          :y="PAD_TOP"
          :width="slot"
          :height="plotHeight"
          fill="transparent"
          @mouseenter="hover = index"
        />
      </g>
    </svg>
    <div
      v-if="hover !== null && bars[hover]"
      class="chart-tooltip"
      :style="tooltipStyle"
      data-test="daily-chart-tooltip"
    >
      <div class="text-weight-medium">{{ bars[hover]!.longDay }}</div>
      <div>{{ countLabel(bars[hover]!.value) }}</div>
    </div>
    <!-- Tabellenansicht für Screenreader -->
    <table class="sr-only">
      <caption>
        Neue Artikel pro Tag
      </caption>
      <thead>
        <tr>
          <th scope="col">Tag</th>
          <th scope="col">Neue Artikel</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="bar in bars" :key="bar.day">
          <td>{{ bar.longDay }}</td>
          <td>{{ bar.value }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import type { DailyCount } from '@/api/types';

const props = defineProps<{ data: DailyCount[] }>();

const HEIGHT = 180;
const PAD_TOP = 12;
const PAD_BOTTOM = 24;
const PAD_LEFT = 36;
const PAD_RIGHT = 8;
const MAX_BAR = 24;
const GAP = 2;
const RADIUS = 4;

const root = ref<HTMLElement | null>(null);
const width = ref(600);
const hover = ref<number | null>(null);
const plotHeight = HEIGHT - PAD_TOP - PAD_BOTTOM;

const shortDay = new Intl.DateTimeFormat('de-DE', { day: 'numeric', month: 'numeric' });
const longDay = new Intl.DateTimeFormat('de-DE', {
  weekday: 'short',
  day: 'numeric',
  month: 'long',
});

/** yyyy-MM-dd als lokales Datum */
function parseDay(day: string): Date {
  const [y, m, d] = day.split('-').map(Number);
  return new Date(y ?? 1970, (m ?? 1) - 1, d ?? 1);
}

function countLabel(value: number): string {
  return value === 1 ? '1 neuer Artikel' : `${value} neue Artikel`;
}

/** Runde Obergrenze: 1, 2, 5 mal Zehnerpotenz */
const niceMax = computed(() => {
  const max = Math.max(0, ...props.data.map((d) => d.newArticles));
  if (max <= 4) return 4;
  const power = 10 ** Math.floor(Math.log10(max));
  for (const step of [1, 2, 5, 10]) {
    if (step * power >= max) return step * power;
  }
  return 10 * power;
});

const ticks = computed(() =>
  [0, niceMax.value / 2, niceMax.value].map((value) => ({
    value,
    y: PAD_TOP + plotHeight - (value / niceMax.value) * plotHeight,
  })),
);

const slot = computed(() => (width.value - PAD_LEFT - PAD_RIGHT) / Math.max(1, props.data.length));

const bars = computed(() => {
  const barWidth = Math.max(2, Math.min(MAX_BAR, slot.value - GAP));
  const baseline = PAD_TOP + plotHeight;
  // Beschriftung der x-Achse nur an jedem n-ten Tag, damit nichts kollidiert
  const every = Math.max(1, Math.ceil(44 / slot.value));
  const last = props.data.length - 1;
  return props.data.map((d, index) => {
    const slotX = PAD_LEFT + index * slot.value;
    const x = slotX + (slot.value - barWidth) / 2;
    const height = (d.newArticles / niceMax.value) * plotHeight;
    const r = Math.min(RADIUS, height, barWidth / 2);
    const top = baseline - height;
    // Abgerundet am Datenende, eckig an der Grundlinie
    const path =
      `M${x},${baseline} V${top + r} Q${x},${top} ${x + r},${top} ` +
      `H${x + barWidth - r} Q${x + barWidth},${top} ${x + barWidth},${top + r} ` +
      `V${baseline} Z`;
    const date = parseDay(d.day);
    return {
      day: d.day,
      value: d.newArticles,
      height,
      path,
      slotX,
      center: slotX + slot.value / 2,
      top,
      label: (last - index) % every === 0 ? shortDay.format(date) : '',
      longDay: longDay.format(date),
    };
  });
});

const summary = computed(() => {
  const total = props.data.reduce((sum, d) => sum + d.newArticles, 0);
  return `Neue Artikel pro Tag, ${props.data.length} Tage, zusammen ${total}`;
});

const tooltipStyle = computed(() => {
  const bar = hover.value === null ? null : bars.value[hover.value];
  if (!bar) return {};
  const left = Math.min(Math.max(bar.center, 70), width.value - 70);
  return {
    left: `${left}px`,
    top: `${Math.max(0, Math.min(bar.top, PAD_TOP + plotHeight) - 52)}px`,
  };
});

let observer: ResizeObserver | null = null;
onMounted(() => {
  width.value = root.value?.clientWidth || 600;
  if (root.value && typeof ResizeObserver !== 'undefined') {
    observer = new ResizeObserver(() => {
      width.value = root.value?.clientWidth || width.value;
    });
    observer.observe(root.value);
  }
});
onBeforeUnmount(() => observer?.disconnect());
</script>

<style scoped>
.daily-chart {
  position: relative;
  width: 100%;
}
svg {
  display: block;
}
.grid {
  stroke: #e0e0e0;
  stroke-width: 1;
}
.grid.baseline {
  stroke: #9e9e9e;
}
.axis {
  font-size: 11px;
  fill: #616161;
}
.bar {
  fill: var(--q-primary);
}
.bar.active {
  fill: #0d3f7a;
}
.chart-tooltip {
  position: absolute;
  transform: translateX(-50%);
  pointer-events: none;
  background: #fff;
  color: #212121;
  border: 1px solid #e0e0e0;
  border-radius: 6px;
  box-shadow: 0 2px 6px rgba(0, 0, 0, 0.15);
  padding: 4px 10px;
  font-size: 12px;
  white-space: nowrap;
}
.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0 0 0 0);
  white-space: nowrap;
}
</style>
