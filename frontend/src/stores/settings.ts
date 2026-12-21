import { defineStore, acceptHMRUpdate } from 'pinia';
import { ref } from 'vue';
import { Dark } from 'quasar';
import { api } from '@/api/api';
import type { Settings } from '@/api/types';

export const DEFAULT_SETTINGS: Settings = {
  viewMode: 'expanded',
  autoMarkRead: true,
  unreadOnly: true,
  sortOrder: 'newest',
  refreshIntervalMinutes: 30,
  retentionDays: 90,
  darkMode: false,
  showVideoDuration: false,
};

function applyDark(enabled: boolean) {
  try {
    Dark.set(enabled);
  } catch {
    // Außerhalb einer Quasar-App (z. B. in Unit-Tests) gibt es kein Dark-Plugin
  }
}

/** Einstellungen, im Backend gespeichert (viewMode, unreadOnly, sortOrder, autoMarkRead, …). */
export const useSettingsStore = defineStore('settings', () => {
  const settings = ref<Settings>({ ...DEFAULT_SETTINGS });
  const loaded = ref(false);

  async function load() {
    settings.value = await api.settings();
    loaded.value = true;
    applyDark(settings.value.darkMode);
  }

  /** Übernimmt die Änderung sofort in der Oberfläche und speichert sie im Backend. */
  async function update(changes: Partial<Settings>) {
    const previous = { ...settings.value };
    settings.value = { ...settings.value, ...changes };
    applyDark(settings.value.darkMode);
    try {
      settings.value = await api.updateSettings(changes);
    } catch (error) {
      settings.value = previous;
      applyDark(previous.darkMode);
      throw error;
    }
  }

  return { settings, loaded, load, update };
});

if (import.meta.hot) {
  import.meta.hot.accept(acceptHMRUpdate(useSettingsStore, import.meta.hot));
}
