<template>
  <img
    v-if="src && !failed"
    :src="src"
    class="feed-favicon"
    :style="size ? { width: `${size}px`, height: `${size}px` } : undefined"
    alt=""
    loading="lazy"
    referrerpolicy="no-referrer"
    @error="failed = true"
  />
  <q-icon v-else name="rss_feed" :size="`${size ?? 16}px`" color="grey-7" />
</template>

<script setup lang="ts">
import { ref, watch } from 'vue';

const props = defineProps<{ src: string | null; size?: number }>();
const failed = ref(false);
watch(
  () => props.src,
  () => {
    failed.value = false;
  },
);
</script>
