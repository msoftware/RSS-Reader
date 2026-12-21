<template>
  <q-dialog ref="dialogRef" @hide="onDialogHide">
    <q-card style="width: 520px; max-width: 95vw">
      <SavePageForm
        :initial-url="initialUrl"
        :initial-title="initialTitle"
        @done="done"
        @cancel="onDialogCancel"
      />
    </q-card>
  </q-dialog>
</template>

<script setup lang="ts">
import { useDialogPluginComponent } from 'quasar';
import { useRouter } from 'vue-router';
import SavePageForm from './SavePageForm.vue';

defineProps<{ initialUrl?: string | undefined; initialTitle?: string | undefined }>();
defineEmits([...useDialogPluginComponent.emits]);
const { dialogRef, onDialogHide, onDialogOK, onDialogCancel } = useDialogPluginComponent();
const router = useRouter();

function done(showPages: boolean) {
  onDialogOK();
  if (showPages) {
    void router.push({ name: 'pages' });
  }
}
</script>
