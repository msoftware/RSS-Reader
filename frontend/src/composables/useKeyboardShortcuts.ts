import { onBeforeUnmount, onMounted } from 'vue';

/** Aktionen der Tastaturkürzel (Abschnitt 6). */
export type ShortcutAction =
  | 'next'
  | 'prev'
  | 'nextNoOpen'
  | 'prevNoOpen'
  | 'toggleOpen'
  | 'star'
  | 'save'
  | 'toggleRead'
  | 'openOriginal'
  | 'summarize'
  | 'reload'
  | 'markAllRead'
  | 'viewExpanded'
  | 'viewCompact'
  | 'focusSearch'
  | 'goAll'
  | 'goStarred'
  | 'nextSubscription'
  | 'prevSubscription'
  | 'help';

export type ShortcutHandlers = Partial<Record<ShortcutAction, () => void>>;

/** Übersicht für die Hilfe (Taste ?) */
export const SHORTCUT_HELP: { keys: string; action: string }[] = [
  {
    keys: 'j / k',
    action: 'Nächster / vorheriger Artikel, öffnet ihn und markiert ihn als gelesen',
  },
  { keys: 'n / p', action: 'Nächster / vorheriger Artikel ohne Öffnen' },
  { keys: 'o oder Enter', action: 'Ausgewählten Artikel öffnen oder schließen' },
  { keys: 's', action: 'Stern umschalten' },
  { keys: 'b', action: '„Speichern in …“ öffnen' },
  { keys: 'm', action: 'Gelesen / ungelesen umschalten' },
  { keys: 'v', action: 'Original in neuem Tab öffnen' },
  { keys: 'z', action: 'Ausgewählten Artikel zusammenfassen (KI, falls eingeschaltet)' },
  { keys: 'r', action: 'Aktuelle Ansicht aktualisieren' },
  { keys: 'Shift + A', action: 'Alle als gelesen markieren' },
  { keys: '1 / 2', action: 'Erweiterte / kompakte Ansicht' },
  { keys: '/', action: 'Suchfeld fokussieren' },
  { keys: 'g dann a', action: 'Zu „Alle Artikel“' },
  { keys: 'g dann s', action: 'Zu „Mit Stern“' },
  { keys: 'Shift + J / Shift + K', action: 'Nächstes / vorheriges Abo in der Seitenleiste' },
  { keys: '?', action: 'Diese Übersicht' },
  { keys: 'Esc', action: 'Dialog schließen, Suchfeld verlassen' },
];

const SINGLE_KEYS: Record<string, ShortcutAction> = {
  j: 'next',
  k: 'prev',
  n: 'nextNoOpen',
  p: 'prevNoOpen',
  o: 'toggleOpen',
  Enter: 'toggleOpen',
  s: 'star',
  b: 'save',
  m: 'toggleRead',
  v: 'openOriginal',
  z: 'summarize',
  r: 'reload',
  A: 'markAllRead',
  '1': 'viewExpanded',
  '2': 'viewCompact',
  '/': 'focusSearch',
  J: 'nextSubscription',
  K: 'prevSubscription',
  '?': 'help',
};

const SEQUENCE_KEYS: Record<string, ShortcutAction> = {
  a: 'goAll',
  s: 'goStarred',
};

type KeyEventLike = Pick<KeyboardEvent, 'key' | 'shiftKey' | 'ctrlKey' | 'metaKey' | 'altKey'> & {
  target: EventTarget | null;
};

/** Kürzel gelten nur, wenn kein Eingabefeld den Fokus hat. */
export function isEditableTarget(target: EventTarget | null): boolean {
  if (!target || typeof (target as Element).closest !== 'function') {
    return false;
  }
  const element = target as HTMLElement;
  if (element.isContentEditable) {
    return true;
  }
  return element.closest('input, textarea, select, [contenteditable="true"]') !== null;
}

function isInteractiveTarget(target: EventTarget | null): boolean {
  if (!target || typeof (target as Element).closest !== 'function') {
    return false;
  }
  return (
    (target as Element).closest('button, a[href], [role="button"], [role="menuitem"]') !== null
  );
}

export interface ShortcutOptions {
  /** Zeitfenster für die zweite Taste nach „g“ */
  sequenceTimeoutMs?: number;
  /** z. B. ein offener Dialog: dann keine Kürzel */
  isBlocked?: () => boolean;
  now?: () => number;
}

/**
 * Liefert eine Funktion, die ein Tastaturereignis auswertet und die passende Aktion ausführt.
 * Rückgabe {@code true}, wenn das Ereignis behandelt wurde.
 */
export function createShortcutHandler(handlers: ShortcutHandlers, options: ShortcutOptions = {}) {
  const timeout = options.sequenceTimeoutMs ?? 1500;
  const now = options.now ?? (() => Date.now());
  let gPressedAt: number | null = null;

  return (event: KeyEventLike): boolean => {
    if (event.ctrlKey || event.metaKey || event.altKey) {
      return false;
    }
    if (isEditableTarget(event.target) || options.isBlocked?.()) {
      gPressedAt = null;
      return false;
    }
    if (gPressedAt !== null) {
      const fresh = now() - gPressedAt <= timeout;
      gPressedAt = null;
      const sequence = fresh ? SEQUENCE_KEYS[event.key] : undefined;
      if (sequence) {
        handlers[sequence]?.();
        return true;
      }
    }
    if (event.key === 'g' && !event.shiftKey) {
      gPressedAt = now();
      return true;
    }
    const action = SINGLE_KEYS[event.key];
    if (!action) {
      return false;
    }
    if (event.key === 'Enter' && isInteractiveTarget(event.target)) {
      return false;
    }
    const handler = handlers[action];
    if (!handler) {
      return false;
    }
    handler();
    return true;
  };
}

/** Registriert die Kürzel global, solange die Komponente eingebunden ist. */
export function useKeyboardShortcuts(handlers: ShortcutHandlers, options: ShortcutOptions = {}) {
  const handler = createShortcutHandler(handlers, options);
  const listener = (event: KeyboardEvent) => {
    if (handler(event)) {
      event.preventDefault();
    }
  };
  onMounted(() => window.addEventListener('keydown', listener));
  onBeforeUnmount(() => window.removeEventListener('keydown', listener));
  return { handler };
}
