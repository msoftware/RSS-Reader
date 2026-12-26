import { ref } from 'vue';

const VIDEO_ID = /^[A-Za-z0-9_-]{11}$/;

/** Eingebetteter Player ohne Cookies; die Video-ID wird vorher geprüft, sonst null. */
export function youtubeEmbedUrl(videoId: string | null | undefined): string | null {
  if (!videoId || !VIDEO_ID.test(videoId)) {
    return null;
  }
  return `https://www.youtube-nocookie.com/embed/${videoId}?autoplay=1&rel=0&playsinline=1`;
}

/** Artikel, dessen Video gerade läuft; es läuft immer höchstens eines. */
export const playingVideoArticleId = ref<number | null>(null);
