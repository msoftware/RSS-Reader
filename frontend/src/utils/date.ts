// Relative Datumsangaben („vor 5 Min.“, „gestern“) und absolute Angabe für Tooltips

const MINUTE = 60_000;
const HOUR = 60 * MINUTE;
const DAY = 24 * HOUR;

const absoluteFormat = new Intl.DateTimeFormat('de-DE', {
  weekday: 'long',
  day: 'numeric',
  month: 'long',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
});

const shortDate = new Intl.DateTimeFormat('de-DE', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
});
const dayMonth = new Intl.DateTimeFormat('de-DE', { day: 'numeric', month: 'short' });

function startOfDay(date: Date): number {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime();
}

export function relativeDate(iso: string, now: Date = new Date()): string {
  const date = new Date(iso);
  const diff = now.getTime() - date.getTime();
  if (diff < MINUTE) {
    return 'gerade eben';
  }
  if (diff < HOUR) {
    return `vor ${Math.floor(diff / MINUTE)} Min.`;
  }
  const days = Math.round((startOfDay(now) - startOfDay(date)) / DAY);
  if (days <= 0) {
    return `vor ${Math.floor(diff / HOUR)} Std.`;
  }
  if (days === 1) {
    return 'gestern';
  }
  if (days < 7) {
    return `vor ${days} Tagen`;
  }
  if (date.getFullYear() === now.getFullYear()) {
    return dayMonth.format(date);
  }
  return shortDate.format(date);
}

export function absoluteDate(iso: string): string {
  return absoluteFormat.format(new Date(iso));
}

/** Escaped Text für v-html, falls keine Hervorhebung vom Server vorliegt. */
export function escapeHtml(text: string | null | undefined): string {
  return (text ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}
