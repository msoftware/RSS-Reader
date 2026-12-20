<template>
  <img
    v-if="src && !failed"
    :src="src"
    class="feed-favicon"
    alt=""
    loading="lazy"
    referrerpolicy="no-referrer"
    @error="failed = true"
  />
  <q-icon v-else name="rss_feed" size="16px" color="grey-7" />
</template>

<script setup lang="ts">
import { ref, watch } from 'vue';

const props = defineProps<{ src: string | null }>();
const failed = ref(false);
watch(
  () => props.src,
  () => {
    failed.value = false;
  },
);
</script>
