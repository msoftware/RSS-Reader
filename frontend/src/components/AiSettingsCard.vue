<template>
  <q-card id="ki" flat bordered class="q-mb-md" data-test="ai-settings">
    <q-card-section>
      <div class="text-subtitle1 text-weight-medium">KI-Funktionen</div>
      <div class="text-caption text-grey-8 q-mb-sm">
        Optional. Nutzt einen OpenAI-kompatiblen Endpunkt, z. B.
        <a href="https://openrouter.ai/" target="_blank" rel="noopener noreferrer">OpenRouter</a>
        oder einen lokalen Server wie Ollama oder LM Studio. Ohne Endpunkt arbeitet der Reader wie
        gewohnt. Volltext nachladen gibt es ohne KI in den Einstellungen jedes Abos.
      </div>
      <q-banner v-if="loadError" dense class="bg-negative text-white">{{ loadError }}</q-banner>
      <q-form v-else class="column q-gutter-sm" @submit="saveForm">
        <q-toggle
          :model-value="form.enabled"
          label="KI-Funktionen einschalten"
          data-test="ai-enabled"
          @update:model-value="toggleEnabled"
        />
        <q-banner
          v-if="current?.authError"
          dense
          rounded
          class="bg-red-1 text-negative"
          data-test="ai-auth-error"
        >
          <template #avatar><q-icon name="key_off" /></template>
          {{ current.authError }} Die KI-Funktionen sind aus, bis du die Einstellungen speicherst.
        </q-banner>
        <q-banner
          v-if="ai.status?.restartRequired"
          dense
          rounded
          class="bg-orange-1 text-orange-10"
        >
          <template #avatar><q-icon name="restart_alt" /></template>
          Neustart erforderlich: Die Embedding-Dimensionen wurden geändert. Bis zum Neustart sind
          Dubletten, Suche nach Bedeutung, ähnliche Artikel und Ordnervorschläge aus.
        </q-banner>

        <div class="text-subtitle2 q-mt-sm">Chat</div>
        <div class="row q-col-gutter-sm">
          <q-input
            v-model="form.chatBaseUrl"
            class="col-12 col-sm-6"
            dense
            outlined
            label="Basis-URL"
            placeholder="https://openrouter.ai/api/v1"
            hint="https, außer für localhost"
            data-test="ai-chat-url"
          />
          <q-input
            v-model="chatKey"
            class="col-12 col-sm-6"
            dense
            outlined
            type="password"
            autocomplete="off"
            label="API-Schlüssel"
            :placeholder="current?.chatApiKeySet ? `gespeichert (${current.chatApiKeyHint})` : ''"
            :hint="current?.chatApiKeySet ? 'Leer lassen = unverändert' : 'Leer für lokale Server'"
            data-test="ai-chat-key"
          />
        </div>
        <q-checkbox
          v-if="current?.chatApiKeySet"
          v-model="removeChatKey"
          dense
          label="Schlüssel entfernen"
        />
        <div class="row q-col-gutter-sm">
          <q-select
            v-model="form.chatModel"
            class="col-12 col-sm-6"
            dense
            outlined
            use-input
            fill-input
            hide-selected
            input-debounce="0"
            new-value-mode="add-unique"
            :options="chatModelOptions"
            label="Chat-Modell"
            hint="Auswahl oder freie Eingabe, z. B. anbieter/modell"
            data-test="ai-chat-model"
            @filter="filterChatModels"
            @input-value="(v: string) => (form.chatModel = v || null)"
          />
          <q-select
            v-model="form.cheapModel"
            class="col-12 col-sm-6"
            dense
            outlined
            use-input
            fill-input
            hide-selected
            input-debounce="0"
            new-value-mode="add-unique"
            :options="chatModelOptions"
            label="Günstiges Modell (optional)"
            hint="Leer = wie Chat-Modell"
            @filter="filterChatModels"
            @input-value="(v: string) => (form.cheapModel = v || null)"
          />
        </div>
        <div>
          <q-btn
            flat
            dense
            no-caps
            icon="list"
            label="Modelle vom Endpunkt laden"
            :loading="loadingModels"
            data-test="ai-load-models"
            @click="loadModels"
          />
          <span v-if="models.length" class="text-caption text-grey-8 q-ml-sm"
            >{{ models.length }} Modelle</span
          >
        </div>

        <div class="text-subtitle2 q-mt-sm">Embeddings</div>
        <q-checkbox
          v-model="ownEmbeddingEndpoint"
          dense
          label="Eigener Endpunkt für Embeddings"
          data-test="ai-own-embedding"
        />
        <div v-if="ownEmbeddingEndpoint" class="row q-col-gutter-sm">
          <q-input
            v-model="form.embeddingBaseUrl"
            class="col-12 col-sm-6"
            dense
            outlined
            label="Basis-URL Embeddings"
          />
          <q-input
            v-model="embeddingKey"
            class="col-12 col-sm-6"
            dense
            outlined
            type="password"
            autocomplete="off"
            label="API-Schlüssel Embeddings"
            :placeholder="
              current?.embeddingApiKeySet ? `gespeichert (${current.embeddingApiKeyHint})` : ''
            "
            :hint="current?.embeddingApiKeySet ? 'Leer lassen = unverändert' : 'Leer = wie Chat'"
          />
        </div>
        <div class="row q-col-gutter-sm">
          <q-input
            v-model="embeddingModel"
            class="col-12 col-sm-8"
            dense
            outlined
            label="Embedding-Modell"
            hint="Ohne Modell sind alle Embedding-Funktionen aus"
            data-test="ai-embedding-model"
          />
          <q-input
            v-model.number="form.embeddingDimensions"
            class="col-12 col-sm-4"
            dense
            outlined
            type="number"
            min="1"
            max="4096"
            label="Dimensionen"
            hint="Änderung braucht einen Neustart"
          />
        </div>

        <div class="text-subtitle2 q-mt-sm">Funktionen</div>
        <div class="column">
          <q-toggle
            v-for="item in FEATURES"
            :key="item.key"
            v-model="form.features[item.key]"
            :label="item.label"
            :disable="item.vector && !form.features.embeddings"
            :data-test="`ai-feature-${item.key}`"
          />
        </div>
        <div class="text-caption text-grey-8">
          Dubletten, Suche nach Bedeutung, ähnliche Artikel und Ordnervorschläge brauchen
          Embeddings.
        </div>

        <q-expansion-item dense dense-toggle label="Weitere Einstellungen" class="q-mt-sm">
          <div class="row q-col-gutter-sm q-pt-sm">
            <q-input
              v-model.number="form.dailyChatLimit"
              class="col-12 col-sm-4"
              dense
              outlined
              type="number"
              min="1"
              label="Tageslimit Chat-Aufrufe"
            />
            <q-input
              v-model="form.language"
              class="col-12 col-sm-4"
              dense
              outlined
              label="Ausgabesprache"
            />
            <q-input
              v-model.number="form.duplicateThreshold"
              class="col-12 col-sm-4"
              dense
              outlined
              type="number"
              step="0.01"
              min="0.5"
              max="0.999"
              label="Schwelle für Dubletten"
              hint="Kosinus-Ähnlichkeit, Standard 0,92"
            />
            <q-input
              v-model.number="form.chatTimeoutSeconds"
              class="col-6 col-sm-3"
              dense
              outlined
              type="number"
              label="Timeout Chat (s)"
            />
            <q-input
              v-model.number="form.embeddingTimeoutSeconds"
              class="col-6 col-sm-3"
              dense
              outlined
              type="number"
              label="Timeout Embeddings (s)"
            />
            <q-input
              v-model="form.referer"
              class="col-12 col-sm-3"
              dense
              outlined
              label="HTTP-Referer"
              hint="Optional, für OpenRouter"
            />
            <q-input
              v-model="form.appTitle"
              class="col-12 col-sm-3"
              dense
              outlined
              label="X-OpenRouter-Title"
              hint="Optional"
            />
          </div>
        </q-expansion-item>

        <div class="row q-gutter-sm q-mt-sm">
          <q-btn
            unelevated
            no-caps
            color="primary"
            type="submit"
            label="Speichern"
            :loading="saving"
            data-test="ai-save"
          />
          <q-btn
            outline
            no-caps
            color="primary"
            icon="network_check"
            label="Speichern und Verbindung testen"
            :loading="testing"
            data-test="ai-test"
            @click="saveAndTest"
          />
        </div>
        <q-list v-if="testResult" dense bordered class="rounded-borders" data-test="ai-test-result">
          <q-item v-for="part in testParts" :key="part.label">
            <q-item-section avatar>
              <q-icon
                :name="part.result.ok ? 'check_circle' : 'error'"
                :color="part.result.ok ? 'positive' : 'negative'"
              />
            </q-item-section>
            <q-item-section>
              <q-item-label>{{ part.label }}: {{ part.result.ok ? 'OK' : 'Fehler' }}</q-item-label>
              <q-item-label caption style="word-break: break-word">{{
                part.result.message
              }}</q-item-label>
            </q-item-section>
          </q-item>
        </q-list>

        <div v-if="ai.status && current?.enabled" class="text-caption text-grey-8 q-mt-sm">
          <div data-test="ai-usage">
            Heute: {{ ai.status.usage.chatRequests }} von
            {{ ai.status.usage.dailyChatLimit }} Chat-Aufrufen,
            {{ ai.status.usage.embeddingRequests }} Embedding-Anfragen,
            {{ formatNumber(ai.status.usage.tokensIn + ai.status.usage.tokensOut) }} Tokens
          </div>
          <div v-if="current.embeddingModel && ai.status.embeddings.total > 0">
            Embeddings: {{ formatNumber(ai.status.embeddings.done) }} von
            {{ formatNumber(ai.status.embeddings.total) }} Artikeln
            <span v-if="ai.status.embeddings.running">(läuft)</span>
          </div>
          <div v-if="ai.status.embeddings.error" class="text-negative">
            {{ ai.status.embeddings.error }}
          </div>
        </div>
      </q-form>
    </q-card-section>
  </q-card>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useQuasar } from 'quasar';
import { api } from '@/api/api';
import type { AiFeatureKey, AiSettings, AiSettingsUpdate, AiTestResult } from '@/api/types';
import { useAiStore } from '@/stores/ai';

const FEATURES: { key: AiFeatureKey; label: string; vector: boolean }[] = [
  { key: 'summary', label: 'Zusammenfassung auf Knopfdruck (Taste z)', vector: false },
  { key: 'digest', label: 'Digest der ungelesenen Artikel nach Themen', vector: false },
  {
    key: 'embeddings',
    label: 'Embeddings für neue Artikel berechnen (im Hintergrund)',
    vector: false,
  },
  { key: 'duplicates', label: 'Dieselbe Meldung aus mehreren Abos bündeln', vector: true },
  { key: 'semanticSearch', label: 'Suche nach Bedeutung', vector: true },
  { key: 'similar', label: 'Ähnliche Artikel unter einem Artikel', vector: true },
  { key: 'folderSuggestions', label: 'Vorschläge für Speicherordner', vector: true },
];

const $q = useQuasar();
const ai = useAiStore();
const current = ref<AiSettings | null>(null);
const form = ref<AiSettingsUpdate>({
  enabled: false,
  chatBaseUrl: 'https://openrouter.ai/api/v1',
  chatModel: null,
  cheapModel: null,
  embeddingBaseUrl: null,
  embeddingModel: null,
  embeddingDimensions: 1024,
  referer: null,
  appTitle: null,
  chatTimeoutSeconds: 60,
  embeddingTimeoutSeconds: 30,
  dailyChatLimit: 200,
  language: 'Deutsch',
  duplicateThreshold: 0.92,
  features: {
    embeddings: false,
    summary: false,
    duplicates: false,
    semanticSearch: false,
    similar: false,
    folderSuggestions: false,
    digest: false,
  },
});
const chatKey = ref('');
const embeddingKey = ref('');
const removeChatKey = ref(false);
const ownEmbeddingEndpoint = ref(false);
const models = ref<string[]>([]);
const chatModelOptions = ref<string[]>([]);
const loadingModels = ref(false);
const loadError = ref<string | null>(null);
const saving = ref(false);
const testing = ref(false);
const testResult = ref<AiTestResult | null>(null);

/** Leeres Feld = kein Modell */
const embeddingModel = computed({
  get: () => form.value.embeddingModel ?? '',
  set: (value: string) => {
    form.value.embeddingModel = value.trim() || null;
  },
});

const testParts = computed(() =>
  testResult.value
    ? [
        { label: 'Modellliste', result: testResult.value.models },
        { label: 'Chat', result: testResult.value.chat },
        { label: 'Embeddings', result: testResult.value.embeddings },
      ]
    : [],
);

function apply(settings: AiSettings) {
  current.value = settings;
  form.value = {
    enabled: settings.enabled,
    chatBaseUrl: settings.chatBaseUrl,
    chatModel: settings.chatModel,
    cheapModel: settings.cheapModel,
    embeddingBaseUrl: settings.embeddingBaseUrl,
    embeddingModel: settings.embeddingModel,
    embeddingDimensions: settings.embeddingDimensions,
    referer: settings.referer,
    appTitle: settings.appTitle,
    chatTimeoutSeconds: settings.chatTimeoutSeconds,
    embeddingTimeoutSeconds: settings.embeddingTimeoutSeconds,
    dailyChatLimit: settings.dailyChatLimit,
    language: settings.language,
    duplicateThreshold: settings.duplicateThreshold,
    features: { ...settings.features },
  };
  ownEmbeddingEndpoint.value = settings.embeddingBaseUrl !== null;
  chatKey.value = '';
  embeddingKey.value = '';
  removeChatKey.value = false;
}

onMounted(async () => {
  try {
    apply(await api.aiSettings());
  } catch (error) {
    loadError.value = (error as Error).message;
  }
});

function formatNumber(value: number) {
  return value.toLocaleString('de-DE');
}

function host(url: string | null) {
  try {
    return url ? new URL(url).host : '';
  } catch {
    return url ?? '';
  }
}

/** Beim Einschalten Hinweis auf die Übertragung an den Anbieter (Abschnitt 9, Datenschutz). */
function toggleEnabled(value: boolean) {
  if (!value) {
    form.value.enabled = false;
    return;
  }
  const target = host(form.value.chatBaseUrl);
  $q.dialog({
    title: 'KI-Funktionen einschalten?',
    message:
      `Für Zusammenfassungen, Digest und Embeddings sendet der Reader Artikeltexte an ${target}. ` +
      'Die Anfragen gehen nur an die eingetragenen Adressen. Lesestatus und andere Daten verlassen den Rechner nicht.',
    cancel: { label: 'Abbrechen', flat: true, noCaps: true },
    ok: { label: 'Einschalten', color: 'primary', unelevated: true, noCaps: true },
    persistent: true,
  }).onOk(() => {
    form.value.enabled = true;
  });
}

function update(): AiSettingsUpdate {
  const result: AiSettingsUpdate = {
    ...form.value,
    features: { ...form.value.features },
    embeddingBaseUrl: ownEmbeddingEndpoint.value ? form.value.embeddingBaseUrl : null,
  };
  if (!form.value.features.embeddings) {
    result.features.duplicates = false;
    result.features.semanticSearch = false;
    result.features.similar = false;
    result.features.folderSuggestions = false;
  }
  if (removeChatKey.value) {
    result.chatApiKey = '';
  } else if (chatKey.value) {
    result.chatApiKey = chatKey.value;
  }
  if (!ownEmbeddingEndpoint.value) {
    result.embeddingApiKey = '';
  } else if (embeddingKey.value) {
    result.embeddingApiKey = embeddingKey.value;
  }
  return result;
}

async function save(): Promise<boolean> {
  saving.value = true;
  try {
    apply(await api.updateAiSettings(update()));
    await ai.load();
    return true;
  } catch (error) {
    $q.notify({ type: 'negative', message: (error as Error).message });
    return false;
  } finally {
    saving.value = false;
  }
}

async function saveForm() {
  testResult.value = null;
  if (await save()) {
    $q.notify({ type: 'positive', message: 'KI-Einstellungen gespeichert', timeout: 1500 });
  }
}

async function saveAndTest() {
  testResult.value = null;
  if (!(await save())) {
    return;
  }
  testing.value = true;
  try {
    testResult.value = await api.aiTest();
    apply(await api.aiSettings());
    await ai.load();
  } catch (error) {
    $q.notify({ type: 'negative', message: (error as Error).message });
  } finally {
    testing.value = false;
  }
}

async function loadModels() {
  loadingModels.value = true;
  try {
    models.value = await api.aiModels('chat');
    chatModelOptions.value = models.value;
  } catch (error) {
    $q.notify({ type: 'negative', message: (error as Error).message });
  } finally {
    loadingModels.value = false;
  }
}

function filterChatModels(value: string, done: (fn: () => void) => void) {
  done(() => {
    const needle = value.toLowerCase();
    chatModelOptions.value = needle
      ? models.value.filter((m) => m.toLowerCase().includes(needle)).slice(0, 200)
      : models.value.slice(0, 200);
  });
}
</script>
