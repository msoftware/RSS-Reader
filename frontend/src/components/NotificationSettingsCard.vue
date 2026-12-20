<template>
  <q-card id="benachrichtigungen" flat bordered class="q-mb-md" data-test="ntfy-settings">
    <q-card-section>
      <div class="text-subtitle1 text-weight-medium">Benachrichtigungen (ntfy)</div>
      <div class="text-caption text-grey-8 q-mb-sm">
        Regeln mit der Aktion „Benachrichtigung senden“ schicken eine Push-Nachricht an einen
        <a href="https://ntfy.sh/" target="_blank" rel="noopener noreferrer">ntfy</a>-Server. Die
        ntfy-App auf dem Smartphone zeigt sie an, wenn sie dasselbe Topic abonniert.
      </div>
      <q-banner v-if="loadError" dense class="bg-negative text-white">{{ loadError }}</q-banner>
      <q-form v-else class="column q-gutter-sm" @submit="saveForm">
        <div class="row q-col-gutter-sm">
          <q-input
            v-model="form.serverUrl"
            class="col-12 col-sm-6"
            dense
            outlined
            label="Server-URL"
            placeholder="https://ntfy.sh"
          />
          <q-input
            v-model="form.topic"
            class="col-12 col-sm-6"
            dense
            outlined
            label="Topic"
            maxlength="64"
            data-test="ntfy-topic"
          >
            <template #append>
              <q-btn
                flat
                round
                dense
                icon="casino"
                aria-label="Zufälliges Topic"
                @click="suggestTopic"
              >
                <q-tooltip>Zufälliges Topic vorschlagen</q-tooltip>
              </q-btn>
            </template>
          </q-input>
        </div>
        <div class="text-caption text-grey-8">
          Auf ntfy.sh kann jeder ein Topic lesen, der seinen Namen kennt. Nimm ein zufälliges Topic,
          ein Zugangstoken oder einen eigenen Server.
        </div>

        <div class="row q-col-gutter-sm">
          <q-input
            v-model="token"
            class="col-12 col-sm-4"
            dense
            outlined
            type="password"
            autocomplete="off"
            label="Zugangstoken"
            :placeholder="current?.hasToken ? 'gespeichert' : ''"
            :hint="current?.hasToken ? 'Leer lassen = unverändert' : undefined"
          />
          <q-input
            v-model="form.username"
            class="col-12 col-sm-4"
            dense
            outlined
            autocomplete="off"
            label="oder Benutzername"
          />
          <q-input
            v-model="password"
            class="col-12 col-sm-4"
            dense
            outlined
            type="password"
            autocomplete="new-password"
            label="Passwort"
            :placeholder="current?.hasPassword ? 'gespeichert' : ''"
            :hint="current?.hasPassword ? 'Leer lassen = unverändert' : undefined"
          />
        </div>
        <div v-if="current?.hasToken || current?.hasPassword" class="row q-gutter-sm">
          <q-checkbox
            v-if="current?.hasToken"
            v-model="removeToken"
            label="Token entfernen"
            dense
          />
          <q-checkbox
            v-if="current?.hasPassword"
            v-model="removePassword"
            label="Passwort entfernen"
            dense
          />
        </div>

        <div class="row q-col-gutter-sm">
          <q-select
            v-model="form.defaultPriority"
            class="col-12 col-sm-4"
            dense
            outlined
            emit-value
            map-options
            label="Standard-Priorität"
            :options="[1, 2, 3, 4, 5].map((p) => ({ value: p, label: String(p) }))"
          />
          <q-input
            v-model="form.appUrl"
            class="col-12 col-sm-8"
            dense
            outlined
            label="Adresse der App für Klick-Links (optional)"
            placeholder="http://mein-rechner:8080"
            hint="Ohne Adresse öffnet ein Klick auf die Nachricht den Originalartikel."
          />
        </div>
        <q-option-group
          v-if="form.appUrl"
          v-model="form.clickTarget"
          inline
          dense
          :options="[
            { value: 'original', label: 'Klick öffnet das Original' },
            { value: 'app', label: 'Klick öffnet den Artikel in der App' },
          ]"
        />

        <div class="row items-center q-col-gutter-sm">
          <q-toggle v-model="form.quietHoursEnabled" label="Ruhezeit" class="col-auto" />
          <q-input
            v-model="form.quietStart"
            class="col-auto"
            style="width: 150px"
            dense
            outlined
            type="time"
            label="von"
            :disable="!form.quietHoursEnabled"
          />
          <q-input
            v-model="form.quietEnd"
            class="col-auto"
            style="width: 150px"
            dense
            outlined
            type="time"
            label="bis"
            :disable="!form.quietHoursEnabled"
          />
        </div>
        <div v-if="form.quietHoursEnabled" class="text-caption text-grey-8">
          Nachrichten in der Ruhezeit kommen gesammelt am Ende, außer mit Priorität 5.
        </div>

        <div class="row q-gutter-sm">
          <q-btn
            unelevated
            no-caps
            color="primary"
            type="submit"
            label="Speichern"
            :loading="saving"
            data-test="ntfy-save"
          />
          <q-btn
            outline
            no-caps
            color="primary"
            icon="send"
            label="Testnachricht senden"
            :loading="testing"
            :disable="!current?.topic"
            data-test="ntfy-test"
            @click="sendTest"
          />
        </div>
        <q-banner
          v-if="testResult"
          dense
          :class="testResult.ok ? 'bg-positive text-white' : 'bg-negative text-white'"
          data-test="ntfy-test-result"
        >
          {{ testResult.ok ? 'Gesendet.' : 'Fehlgeschlagen.' }}
          <span v-if="testResult.status">HTTP {{ testResult.status }}:</span>
          <code class="q-ml-xs" style="word-break: break-all">{{ testResult.response }}</code>
        </q-banner>
      </q-form>
    </q-card-section>
  </q-card>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useQuasar } from 'quasar';
import { api } from '@/api/api';
import type {
  NotificationSettings,
  NotificationSettingsUpdate,
  NotificationTestResult,
} from '@/api/types';
import { randomTopic } from '@/utils/rules';

const $q = useQuasar();
const current = ref<NotificationSettings | null>(null);
const form = ref<NotificationSettingsUpdate>({
  serverUrl: 'https://ntfy.sh',
  topic: null,
  username: null,
  defaultPriority: 3,
  appUrl: null,
  clickTarget: 'original',
  quietHoursEnabled: false,
  quietStart: '22:00',
  quietEnd: '07:00',
});
const token = ref('');
const password = ref('');
const removeToken = ref(false);
const removePassword = ref(false);
const loadError = ref<string | null>(null);
const saving = ref(false);
const testing = ref(false);
const testResult = ref<NotificationTestResult | null>(null);

function apply(settings: NotificationSettings) {
  current.value = settings;
  form.value = {
    serverUrl: settings.serverUrl,
    // Vorschlag eines zufälligen Topics, solange keins gespeichert ist (FA-E.3.3)
    topic: settings.topic ?? randomTopic(),
    username: settings.username,
    defaultPriority: settings.defaultPriority,
    appUrl: settings.appUrl,
    clickTarget: settings.clickTarget,
    quietHoursEnabled: settings.quietHoursEnabled,
    quietStart: settings.quietStart.slice(0, 5),
    quietEnd: settings.quietEnd.slice(0, 5),
  };
  token.value = '';
  password.value = '';
  removeToken.value = false;
  removePassword.value = false;
}

onMounted(async () => {
  try {
    apply(await api.notificationSettings());
  } catch (error) {
    loadError.value = (error as Error).message;
  }
});

function suggestTopic() {
  form.value.topic = randomTopic();
}

async function saveForm() {
  saving.value = true;
  testResult.value = null;
  const update: NotificationSettingsUpdate = { ...form.value };
  if (removeToken.value) {
    update.token = '';
  } else if (token.value) {
    update.token = token.value;
  }
  if (removePassword.value) {
    update.password = '';
  } else if (password.value) {
    update.password = password.value;
  }
  try {
    apply(await api.updateNotificationSettings(update));
    $q.notify({ type: 'positive', message: 'Benachrichtigungen gespeichert', timeout: 1500 });
  } catch (error) {
    $q.notify({ type: 'negative', message: (error as Error).message });
  } finally {
    saving.value = false;
  }
}

async function sendTest() {
  testing.value = true;
  try {
    testResult.value = await api.testNotification();
  } catch (error) {
    testResult.value = { ok: false, status: 0, response: (error as Error).message };
  } finally {
    testing.value = false;
  }
}
</script>
