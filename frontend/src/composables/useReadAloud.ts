import { ref } from 'vue';
import { speechChunks } from '@/utils/speech';

/** Artikel, der gerade vorgelesen wird; immer nur einer (FA-K.13) */
const speakingId = ref<number | null>(null);
let generation = 0;

export function speechSupported(): boolean {
  return typeof window !== 'undefined' && 'speechSynthesis' in window;
}

function stop() {
  generation++;
  speakingId.value = null;
  if (speechSupported()) {
    window.speechSynthesis.cancel();
  }
}

/**
 * Liest Text über die Web Speech API des Browsers vor, ohne Backend (FA-K.13). Der Text wird in
 * Satzstücken gesprochen; lang wählt die Stimme.
 */
function speak(id: number, text: string, lang: string | null) {
  stop();
  if (!speechSupported()) {
    return;
  }
  const chunks = speechChunks(text);
  if (chunks.length === 0) {
    return;
  }
  const current = generation;
  speakingId.value = id;
  const voice = lang
    ? window.speechSynthesis
        .getVoices()
        .find((v) => v.lang.toLowerCase().startsWith(lang.toLowerCase()))
    : undefined;
  chunks.forEach((chunk, i) => {
    const utterance = new SpeechSynthesisUtterance(chunk);
    if (lang) {
      utterance.lang = lang;
    }
    if (voice) {
      utterance.voice = voice;
    }
    if (i === chunks.length - 1) {
      utterance.onend = () => {
        if (current === generation) {
          speakingId.value = null;
        }
      };
    }
    utterance.onerror = () => {
      if (current === generation) {
        speakingId.value = null;
      }
    };
    window.speechSynthesis.speak(utterance);
  });
}

export function useReadAloud() {
  return { speakingId, speak, stop, supported: speechSupported() };
}
