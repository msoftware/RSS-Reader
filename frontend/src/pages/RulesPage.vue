<template>
  <q-page padding>
    <div style="max-width: 860px" class="q-mx-auto">
      <div class="row items-center q-mb-md">
        <h1 class="text-h5 q-my-none col">Regeln</h1>
        <q-btn
          unelevated
          no-caps
          color="primary"
          icon="add"
          label="Neue Regel"
          data-test="rule-new"
          @click="openEditor()"
        />
      </div>
      <p class="text-grey-8">
        Regeln prüfen jeden neuen Artikel beim Abruf und lösen Aktionen aus. Sie laufen von oben
        nach unten; die Reihenfolge lässt sich per Drag-and-drop ändern. Benachrichtigungen richtest
        du in den
        <router-link :to="{ name: 'settings', hash: '#benachrichtigungen' }"
          >Einstellungen</router-link
        >
        ein.
      </p>

      <q-banner v-if="loadError" class="bg-negative text-white q-mb-md">{{ loadError }}</q-banner>
      <div
        v-else-if="loaded && rules.length === 0"
        class="text-grey-8 q-my-xl text-center"
        data-test="rules-empty"
      >
        Noch keine Regeln.
      </div>

      <q-list bordered separator class="rounded-borders" data-test="rule-list">
        <q-item
          v-for="(rule, index) in rules"
          :key="rule.id"
          draggable="true"
          :class="{ 'drop-target': dropIndex === index, 'text-grey-6': !rule.enabled }"
          data-test="rule-item"
          @dragstart="dragIndex = index"
          @dragover.prevent="dropIndex = index"
          @dragleave="dropIndex = null"
          @drop.prevent="drop(index)"
          @dragend="dragIndex = dropIndex = null"
        >
          <q-item-section avatar class="cursor-move">
            <q-icon name="drag_indicator" color="grey-6" />
          </q-item-section>
          <q-item-section>
            <q-item-label class="text-weight-medium">{{ rule.name }}</q-item-label>
            <q-item-label caption>
              {{ scopeLabel(rule) }} · {{ conditionLabel(rule) }}
            </q-item-label>
            <q-item-label caption>
              <q-icon
                v-for="action in rule.actions"
                :key="`${action.type}${action.saveFolderId}`"
                :name="ACTION_ICONS[action.type]"
                size="14px"
                class="q-mr-xs"
              />
              {{ describeActions(rule.actions, saveFolderName) }}
              <span v-if="rule.stopProcessing"> · danach keine weiteren Regeln</span>
            </q-item-label>
          </q-item-section>
          <q-item-section side>
            <div class="row items-center no-wrap">
              <q-toggle
                :model-value="rule.enabled"
                :aria-label="rule.enabled ? 'Regel ausschalten' : 'Regel einschalten'"
                data-test="rule-enabled"
                @update:model-value="setEnabled(rule, $event)"
              />
              <q-btn
                flat
                round
                dense
                icon="edit"
                aria-label="Bearbeiten"
                @click="openEditor(rule)"
              />
              <q-btn
                flat
                round
                dense
                icon="more_vert"
                aria-label="Weitere Aktionen"
                data-test="rule-menu"
              >
                <q-menu auto-close>
                  <q-list dense style="min-width: 220px">
                    <q-item clickable data-test="rule-apply" @click="applyToExisting(rule)">
                      <q-item-section>Auf vorhandene anwenden …</q-item-section>
                    </q-item>
                    <q-item clickable class="text-negative" @click="remove(rule)">
                      <q-item-section>Löschen</q-item-section>
                    </q-item>
                  </q-list>
                </q-menu>
              </q-btn>
            </div>
          </q-item-section>
        </q-item>
      </q-list>
    </div>
  </q-page>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useQuasar } from 'quasar';
import { api } from '@/api/api';
import type { Rule } from '@/api/types';
import RuleEditorDialog from '@/components/RuleEditorDialog.vue';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import {
  ACTION_ICONS,
  FIELD_LABELS,
  OPERATOR_LABELS,
  describeActions,
  hasAiCondition,
} from '@/utils/rules';

const $q = useQuasar();
const subscriptions = useSubscriptionsStore();
const rules = ref<Rule[]>([]);
const loaded = ref(false);
const loadError = ref<string | null>(null);
const dragIndex = ref<number | null>(null);
const dropIndex = ref<number | null>(null);

function notifyError(error: unknown) {
  $q.notify({ type: 'negative', message: (error as Error).message });
}

async function load() {
  try {
    rules.value = await api.rules();
    loadError.value = null;
  } catch (error) {
    loadError.value = (error as Error).message;
  } finally {
    loaded.value = true;
  }
}

onMounted(load);

function saveFolderName(id: number): string {
  return subscriptions.saveFolders.find((f) => f.id === id)?.name ?? 'gelöschter Ordner';
}

function scopeLabel(rule: Rule): string {
  if (rule.scopeType === 'FOLDER') {
    return `Ordner „${subscriptions.folders.find((f) => f.id === rule.scopeId)?.name ?? '?'}“`;
  }
  if (rule.scopeType === 'FEED') {
    return `Abo „${subscriptions.allFeeds.find((f) => f.id === rule.scopeId)?.title ?? '?'}“`;
  }
  return 'Alle Abos';
}

function conditionLabel(rule: Rule): string {
  if (rule.conditions.length === 0) {
    return 'jeder neue Artikel';
  }
  const joiner = rule.matchMode === 'ALL' ? ' und ' : ' oder ';
  return rule.conditions
    .map((c) => `${FIELD_LABELS[c.field]} ${OPERATOR_LABELS[c.operator]} „${c.value}“`)
    .join(joiner);
}

function openEditor(rule?: Rule) {
  $q.dialog({ component: RuleEditorDialog, componentProps: { rule: rule ?? null } }).onOk(() => {
    void load();
    void subscriptions.load();
  });
}

async function setEnabled(rule: Rule, enabled: boolean) {
  const previous = rule.enabled;
  rule.enabled = enabled;
  try {
    await api.updateRule(rule.id, { enabled });
    void subscriptions.load();
  } catch (error) {
    rule.enabled = previous;
    notifyError(error);
  }
}

async function drop(index: number) {
  const from = dragIndex.value;
  dragIndex.value = dropIndex.value = null;
  if (from === null || from === index) {
    return;
  }
  const previous = [...rules.value];
  const [moved] = rules.value.splice(from, 1);
  if (moved) {
    rules.value.splice(index, 0, moved);
  }
  try {
    await api.reorderRules(rules.value.map((r) => r.id));
  } catch (error) {
    rules.value = previous;
    notifyError(error);
  }
}

async function applyToExisting(rule: Rule) {
  try {
    const count = await api.applyRule(rule.id, true);
    if (count === 0) {
      $q.notify({ message: 'Die Regel trifft auf keinen vorhandenen Artikel zu.' });
      return;
    }
    $q.dialog({
      title: 'Auf vorhandene anwenden',
      message:
        `Die Regel „${rule.name}“ trifft auf ${count} vorhandene Artikel zu. Aktionen jetzt ausführen? Benachrichtigungen werden dabei nicht gesendet.` +
        (hasAiCondition(rule)
          ? ' Wegen der KI-Bedingung gilt sie nur für die neuesten 500 Artikel.'
          : ''),
      cancel: { flat: true, noCaps: true, label: 'Abbrechen' },
      ok: { unelevated: true, noCaps: true, label: `Auf ${count} Artikel anwenden` },
    }).onOk(() => {
      api
        .applyRule(rule.id, false)
        .then((applied) => {
          $q.notify({ type: 'positive', message: `Auf ${applied} Artikel angewendet.` });
          void subscriptions.refreshCounts();
          void subscriptions.load();
        })
        .catch(notifyError);
    });
  } catch (error) {
    notifyError(error);
  }
}

function remove(rule: Rule) {
  $q.dialog({
    title: 'Regel löschen',
    message: `„${rule.name}“ löschen? Bereits ausgeführte Aktionen bleiben bestehen.`,
    cancel: { flat: true, noCaps: true, label: 'Abbrechen' },
    ok: { unelevated: true, noCaps: true, color: 'negative', label: 'Löschen' },
  }).onOk(() => {
    api
      .deleteRule(rule.id)
      .then(() => {
        rules.value = rules.value.filter((r) => r.id !== rule.id);
        void subscriptions.load();
      })
      .catch(notifyError);
  });
}
</script>

<style scoped>
.drop-target {
  box-shadow: inset 0 2px 0 var(--q-primary);
}
</style>
