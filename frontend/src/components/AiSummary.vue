<template>
  <div
    class="ai-summary q-pa-sm q-mb-sm rounded-borders"
    :data-test="testId ?? 'ai-summary'"
    aria-live="polite"
  >
    <div class="row items-center text-caption text-grey-8 q-mb-xs">
      <q-icon :name="icon ?? 'auto_awesome'" size="16px" class="q-mr-xs" />
      <span>{{ title ?? 'Zusammenfassung' }}</span>
      <q-spinner-dots v-if="state.loading" size="18px" class="q-ml-sm" />
      <span v-else-if="hint" class="q-ml-xs">({{ hint }})</span>
      <span v-else-if="state.cached" class="q-ml-xs">(gespeichert)</span>
      <slot name="actions" />
    </div>
    <div v-if="state.error" class="text-negative" :data-test="(testId ?? 'ai-summary') + '-error'">
      {{ state.error }}
    </div>
    <template v-else>
      <ul v-if="bullets.length" class="q-my-none q-pl-md">
        <li v-for="(block, i) in bullets" :key="i">
          <template v-for="(part, j) in block.parts" :key="j">
            <strong v-if="part.bold">{{ part.text }}</strong>
            <template v-else>{{ part.text }}</template>
          </template>
        </li>
      </ul>
      <p v-for="(block, i) in paragraphs" :key="'p' + i" class="q-my-xs">
        <template v-for="(part, j) in block.parts" :key="j">
          <strong v-if="part.bold">{{ part.text }}</strong>
          <template v-else>{{ part.text }}</template>
        </template>
      </p>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import type { SummaryState } from '@/stores/ai';
import { parseSummary } from '@/utils/summary';

const props = defineProps<{
  state: SummaryState;
  title?: string;
  icon?: string;
  /** Ersetzt „(gespeichert)“ */
  hint?: string | undefined;
  testId?: string;
}>();

const blocks = computed(() => parseSummary(props.state.text));
const bullets = computed(() => blocks.value.filter((b) => b.bullet));
const paragraphs = computed(() => blocks.value.filter((b) => !b.bullet));
</script>

<style scoped>
.ai-summary {
  background: rgba(26, 95, 180, 0.06);
  border-left: 3px solid #1a5fb4;
}
.body--dark .ai-summary {
  background: rgba(120, 170, 240, 0.1);
  border-left-color: #78aaf0;
}
</style>
