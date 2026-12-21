<template>
  <q-dialog ref="dialogRef" @hide="onDialogHide">
    <q-card style="width: 760px; max-width: 96vw" data-test="rule-editor">
      <q-card-section>
        <div class="text-h6">{{ rule ? 'Regel bearbeiten' : 'Neue Regel' }}</div>
      </q-card-section>

      <q-card-section class="q-pt-none" style="max-height: 70vh; overflow-y: auto">
        <div class="row q-col-gutter-sm">
          <q-input
            v-model="draft.name"
            class="col-12 col-sm-6"
            dense
            outlined
            label="Name"
            maxlength="100"
            autofocus
            data-test="rule-name"
          />
          <q-select
            :model-value="scopeValue"
            class="col-12 col-sm-6"
            dense
            outlined
            emit-value
            map-options
            label="Gilt für"
            :options="scopeOptions"
            data-test="rule-scope"
            @update:model-value="setScope"
          />
        </div>

        <div class="row items-center q-mt-md q-mb-xs">
          <div class="text-subtitle2 col-12 col-sm">Bedingungen</div>
          <q-btn-toggle
            v-if="draft.conditions.length > 1"
            v-model="draft.matchMode"
            dense
            flat
            no-caps
            toggle-color="primary"
            :options="[
              { label: 'Alle müssen zutreffen', value: 'ALL' },
              { label: 'Eine muss zutreffen', value: 'ANY' },
            ]"
            aria-label="Verknüpfung der Bedingungen"
          />
        </div>
        <div v-if="draft.conditions.length === 0" class="text-caption text-grey-8 q-mb-sm">
          Ohne Bedingung trifft die Regel jeden neuen Artikel im Geltungsbereich.
        </div>
        <div
          v-for="(condition, index) in draft.conditions"
          :key="`c${index}`"
          class="row q-col-gutter-sm items-start q-mb-sm"
          data-test="rule-condition"
        >
          <q-select
            :model-value="condition.field"
            class="col-6 col-sm-3"
            dense
            outlined
            emit-value
            map-options
            options-dense
            :options="fieldOptions(condition.field)"
            aria-label="Feld"
            data-test="rule-condition-field"
            @update:model-value="setField(index, $event)"
          />
          <q-select
            v-model="condition.operator"
            class="col-6 col-sm-3"
            dense
            outlined
            emit-value
            map-options
            options-dense
            :options="operatorOptions(condition.field)"
            aria-label="Operator"
          />
          <q-input
            v-model="condition.value"
            class="col"
            dense
            outlined
            :type="
              condition.operator === 'OLDER_THAN_DAYS' ||
              condition.operator === 'LONGER_THAN_MINUTES'
                ? 'number'
                : 'text'
            "
            :placeholder="placeholder(condition.field, condition.operator)"
            maxlength="500"
            aria-label="Wert"
            data-test="rule-condition-value"
          />
          <div class="col-auto">
            <q-btn
              flat
              round
              dense
              icon="close"
              aria-label="Bedingung entfernen"
              @click="draft.conditions.splice(index, 1)"
            />
          </div>
        </div>
        <q-btn
          flat
          dense
          no-caps
          icon="add"
          color="primary"
          label="Bedingung hinzufügen"
          data-test="rule-add-condition"
          @click="addCondition('TITLE', '')"
        />
        <div v-if="suggestions.length" class="q-mt-xs">
          <span class="text-caption text-grey-8 q-mr-xs">Titelwörter:</span>
          <q-chip
            v-for="word in suggestions"
            :key="word"
            dense
            clickable
            icon="add"
            :label="word"
            @click="addCondition('TITLE', word)"
          />
        </div>

        <div class="text-subtitle2 q-mt-md q-mb-xs">Aktionen</div>
        <div
          v-for="(action, index) in draft.actions"
          :key="`a${index}`"
          class="row q-col-gutter-sm items-start q-mb-sm"
          data-test="rule-action"
        >
          <q-select
            :model-value="action.type"
            :class="
              action.type === 'SAVE' || action.type === 'NOTIFY'
                ? 'col-12 col-sm-5'
                : 'col col-sm-5'
            "
            dense
            outlined
            emit-value
            map-options
            options-dense
            :options="actionOptions"
            aria-label="Aktion"
            data-test="rule-action-type"
            @update:model-value="setActionType(index, $event)"
          />
          <q-select
            v-if="action.type === 'SAVE'"
            v-model="action.saveFolderId"
            class="col"
            dense
            outlined
            emit-value
            map-options
            options-dense
            label="Speicherordner"
            :options="saveFolderOptions"
            :hint="saveFolderOptions.length ? undefined : 'Zuerst einen Speicherordner anlegen'"
          />
          <q-select
            v-else-if="action.type === 'NOTIFY'"
            v-model="action.priority"
            class="col"
            dense
            outlined
            emit-value
            map-options
            options-dense
            label="Priorität"
            :options="priorityOptions"
          />
          <div v-else class="col gt-xs" />
          <div class="col-auto">
            <q-btn
              flat
              round
              dense
              icon="close"
              aria-label="Aktion entfernen"
              :disable="draft.actions.length === 1"
              @click="draft.actions.splice(index, 1)"
            />
          </div>
        </div>
        <q-btn
          flat
          dense
          no-caps
          icon="add"
          color="primary"
          label="Aktion hinzufügen"
          @click="draft.actions.push({ type: 'MARK_READ', saveFolderId: null, priority: null })"
        />

        <div class="column q-mt-md">
          <q-toggle
            v-model="draft.stopProcessing"
            label="Weitere Regeln überspringen, wenn diese zutrifft"
          />
          <q-toggle v-model="draft.enabled" label="Regel ist eingeschaltet" />
        </div>

        <q-banner
          v-if="hasAiCondition(draft)"
          dense
          rounded
          class="bg-blue-1 text-blue-10 q-mt-sm"
          data-test="rule-ai-hint"
        >
          <template #avatar><q-icon name="auto_awesome" color="blue-9" /></template>
          Eine KI-Bedingung beschreibt in normaler Sprache, welche Artikel gemeint sind, z. B.
          „Gesponserte Beiträge“. Das günstige Modell prüft sie erst nach allen anderen Bedingungen,
          höchstens 20 Artikel je Anfrage. Ohne Antwort trifft sie nicht zu.
          <span v-if="!filterFeature.available" class="text-weight-medium">
            {{
              filterFeature.reason ?? 'KI-Bedingungen sind in den KI-Einstellungen ausgeschaltet.'
            }}
          </span>
        </q-banner>

        <q-banner v-if="error" dense class="bg-negative text-white q-mt-sm" data-test="rule-error">
          {{ error }}
        </q-banner>

        <div v-if="testResult" class="q-mt-md" data-test="rule-test-result">
          <div class="text-subtitle2">
            Trifft {{ testResult.matches.length }} von {{ testResult.checked }} neuesten Artikeln
          </div>
          <div v-if="testResult.ai" class="text-caption text-grey-8" data-test="rule-test-ai">
            KI-Bedingung für {{ testResult.ai.checked }} Artikel geprüft<template
              v-if="testResult.ai.unchecked > 0"
              >, {{ testResult.ai.unchecked }} nicht geprüft</template
            >.
            <template v-if="testResult.ai.problem">{{ testResult.ai.problem }}</template>
          </div>
          <q-list dense separator class="q-mt-xs" style="max-height: 200px; overflow-y: auto">
            <q-item v-for="match in testResult.matches.slice(0, 50)" :key="match.id">
              <q-item-section>
                <q-item-label class="ellipsis">{{ match.title || '(ohne Titel)' }}</q-item-label>
                <q-item-label caption class="ellipsis">
                  {{ match.feedTitle }} · {{ relativeDate(match.publishedAt) }}
                </q-item-label>
              </q-item-section>
            </q-item>
          </q-list>
        </div>
      </q-card-section>

      <q-card-actions align="right">
        <q-btn
          flat
          no-caps
          icon="science"
          label="Testen"
          :loading="testing"
          data-test="rule-test"
          @click="runTest"
        />
        <q-space />
        <q-btn flat no-caps label="Abbrechen" @click="onDialogCancel" />
        <q-btn
          unelevated
          no-caps
          color="primary"
          label="Speichern"
          :loading="saving"
          :disable="!draft.name.trim()"
          data-test="rule-save"
          @click="save"
        />
      </q-card-actions>
    </q-card>
  </q-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue';
import { useDialogPluginComponent } from 'quasar';
import { api } from '@/api/api';
import type { ActionType, ConditionField, Rule, RuleDraft, RuleTestResult } from '@/api/types';
import { useSubscriptionsStore } from '@/stores/subscriptions';
import { useAiStore } from '@/stores/ai';
import { relativeDate } from '@/utils/date';
import {
  ACTION_LABELS,
  FIELD_LABELS,
  hasAiCondition,
  OPERATOR_LABELS,
  draftFromRule,
  emptyDraft,
  normalizeOperator,
  operatorsFor,
} from '@/utils/rules';

const props = withDefaults(
  defineProps<{ rule?: Rule | null; initial?: RuleDraft | null; suggestions?: string[] }>(),
  { rule: null, initial: null, suggestions: () => [] },
);
defineEmits([...useDialogPluginComponent.emits]);
const { dialogRef, onDialogHide, onDialogOK, onDialogCancel } = useDialogPluginComponent();
const subscriptions = useSubscriptionsStore();

const draft = ref<RuleDraft>(
  props.rule
    ? draftFromRule(props.rule)
    : props.initial
      ? structuredClone(props.initial)
      : emptyDraft(),
);
const error = ref<string | null>(null);
const saving = ref(false);
const testing = ref(false);
const testResult = ref<RuleTestResult | null>(null);

const ai = useAiStore();
const filterFeature = computed(() => ai.feature('filterRules'));

/** „KI-Bedingung“ nur, wenn die Funktion eingeschaltet ist oder die Regel sie schon nutzt */
function fieldOptions(current: ConditionField) {
  return (Object.keys(FIELD_LABELS) as ConditionField[])
    .filter((value) => value !== 'AI' || filterFeature.value.shown || current === 'AI')
    .map((value) => ({ value, label: FIELD_LABELS[value] }));
}

function placeholder(field: ConditionField, operator: string) {
  if (field === 'AI') {
    return 'z. B. Gesponserte Beiträge';
  }
  return operator === 'REGEX' ? 'z. B. ^Release \\d+' : '';
}
const actionOptions = (Object.keys(ACTION_LABELS) as ActionType[]).map((value) => ({
  value,
  label: ACTION_LABELS[value],
}));
const priorityOptions = [
  { value: null, label: 'Standard' },
  { value: 1, label: '1 – minimal' },
  { value: 2, label: '2 – niedrig' },
  { value: 3, label: '3 – normal' },
  { value: 4, label: '4 – hoch' },
  { value: 5, label: '5 – dringend (auch in der Ruhezeit)' },
];

const scopeOptions = computed(() => [
  { value: 'ALL', label: 'Alle Abos' },
  ...subscriptions.folders.map((f) => ({ value: `FOLDER:${f.id}`, label: `Ordner: ${f.name}` })),
  ...subscriptions.allFeeds.map((f) => ({ value: `FEED:${f.id}`, label: `Abo: ${f.title}` })),
]);
const scopeValue = computed(() =>
  draft.value.scopeType === 'ALL' ? 'ALL' : `${draft.value.scopeType}:${draft.value.scopeId}`,
);
const saveFolderOptions = computed(() =>
  subscriptions.saveFolders.map((f) => ({ value: f.id, label: f.name })),
);

function operatorOptions(field: ConditionField) {
  return operatorsFor(field).map((value) => ({ value, label: OPERATOR_LABELS[value] }));
}

function setScope(value: string) {
  const [type, id] = value.split(':');
  draft.value.scopeType = type as RuleDraft['scopeType'];
  draft.value.scopeId = id ? Number(id) : null;
}

function setField(index: number, field: ConditionField) {
  const condition = draft.value.conditions[index];
  if (condition) {
    condition.field = field;
    condition.operator = normalizeOperator(field, condition.operator);
  }
}

function setActionType(index: number, type: ActionType) {
  const action = draft.value.actions[index];
  if (action) {
    action.type = type;
    action.saveFolderId = type === 'SAVE' ? (subscriptions.saveFolders[0]?.id ?? null) : null;
    action.priority = null;
  }
}

function addCondition(field: ConditionField, value: string) {
  draft.value.conditions.push({ field, operator: 'CONTAINS', value });
}

async function runTest() {
  testing.value = true;
  error.value = null;
  try {
    testResult.value = await api.testRule(draft.value);
  } catch (e) {
    testResult.value = null;
    error.value = (e as Error).message;
  } finally {
    testing.value = false;
  }
}

async function save() {
  saving.value = true;
  error.value = null;
  try {
    const saved = props.rule
      ? await api.updateRule(props.rule.id, draft.value)
      : await api.createRule(draft.value);
    onDialogOK(saved);
  } catch (e) {
    error.value = (e as Error).message;
  } finally {
    saving.value = false;
  }
}
</script>
