// Lesezeit und Videolaufzeit (Abschnitt 10.7)

export interface LengthInfo {
  icon: 'schedule' | 'smart_display';
  /** Kurz für die erweiterte Ansicht, z. B. „4 Min.“ oder „12:34“ */
  label: string;
  /** Ausführlich für Tooltips */
  description: string;
}

/** Laufzeit als „m:ss“ oder „h:mm:ss“. */
export function formatDuration(seconds: number): string {
  const h = Math.floor(seconds / 3600);
  const m = Math.floor((seconds % 3600) / 60);
  const s = Math.floor(seconds % 60);
  const pad = (n: number) => String(n).padStart(2, '0');
  return h > 0 ? `${h}:${pad(m)}:${pad(s)}` : `${m}:${pad(s)}`;
}

/**
 * Lesezeit eines Artikels oder, wenn eingeschaltet und bekannt, die Laufzeit des Videos (FA-E.7.3).
 * Liefert null, wenn es nichts anzuzeigen gibt.
 */
export function lengthInfo(
  item: { readingTimeMinutes: number | null; videoDurationSeconds: number | null },
  showVideoDuration: boolean,
): LengthInfo | null {
  if (showVideoDuration && item.videoDurationSeconds != null) {
    if (item.videoDurationSeconds > 0) {
      const label = formatDuration(item.videoDurationSeconds);
      return { icon: 'smart_display', label, description: `Video, Laufzeit ${label}` };
    }
    return { icon: 'smart_display', label: 'Video', description: 'Video, Laufzeit unbekannt' };
  }
  if (item.readingTimeMinutes != null && item.readingTimeMinutes > 0) {
    const label = `${item.readingTimeMinutes} Min.`;
    return { icon: 'schedule', label, description: `Lesezeit etwa ${label}` };
  }
  return null;
}
