<template>
  <q-page padding class="row justify-center items-start">
    <q-card flat bordered style="width: 560px; max-width: 100%" class="q-mt-md">
      <SavePageForm
        :initial-url="queryText('url')"
        :initial-title="queryText('title')"
        @done="done"
        @cancel="done(false)"
      />
    </q-card>
  </q-page>
</template>

<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router';
import SavePageForm from '@/components/SavePageForm.vue';

/** Ziel des Bookmarklets: /save?url=…&title=… zeigt direkt den Speicherdialog (FA-E.4.5). */
const route = useRoute();
const router = useRouter();

function queryText(name: string): string {
  const value = route.query[name];
  return typeof value === 'string' ? value : '';
}

function done(showPages: boolean) {
  void router.push({ name: showPages ? 'pages' : 'all' });
}
</script>
