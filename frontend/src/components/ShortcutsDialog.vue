<template>
  <q-dialog ref="dialogRef" @hide="onDialogHide">
    <q-card style="width: 620px; max-width: 95vw">
      <q-card-section class="row items-center">
        <div class="text-h6 col">Tastaturkürzel</div>
        <q-btn v-close-popup flat round dense icon="close" aria-label="Schließen" />
      </q-card-section>
      <q-card-section class="q-pt-none">
        <q-markup-table flat dense separator="horizontal">
          <tbody>
            <tr v-for="entry in SHORTCUT_HELP" :key="entry.keys">
              <td style="width: 190px">
                <kbd>{{ entry.keys }}</kbd>
              </td>
              <td style="white-space: normal">{{ entry.action }}</td>
            </tr>
          </tbody>
        </q-markup-table>
        <div class="text-caption text-grey-8 q-mt-sm">
          Die Kürzel gelten nur, wenn kein Eingabefeld den Fokus hat.
        </div>
      </q-card-section>
    </q-card>
  </q-dialog>
</template>

<script setup lang="ts">
import { useDialogPluginComponent } from 'quasar';
import { SHORTCUT_HELP } from '@/composables/useKeyboardShortcuts';

defineEmits([...useDialogPluginComponent.emits]);
const { dialogRef, onDialogHide } = useDialogPluginComponent();
</script>
