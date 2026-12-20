import { describe, expect, it, vi } from 'vitest';
import { createShortcutHandler, isEditableTarget } from '@/composables/useKeyboardShortcuts';

function key(
  k: string,
  extra: Partial<KeyboardEvent> = {},
  target: EventTarget | null = document.body,
) {
  return {
    key: k,
    shiftKey: false,
    ctrlKey: false,
    metaKey: false,
    altKey: false,
    target,
    ...extra,
  };
}

describe('Tastaturkürzel', () => {
  it('ruft die passende Aktion auf', () => {
    const next = vi.fn();
    const star = vi.fn();
    const handle = createShortcutHandler({ next, star });

    expect(handle(key('j'))).toBe(true);
    expect(handle(key('s'))).toBe(true);
    expect(next).toHaveBeenCalledTimes(1);
    expect(star).toHaveBeenCalledTimes(1);
  });

  it('unterscheidet Shift-Kürzel', () => {
    const markAllRead = vi.fn();
    const nextSubscription = vi.fn();
    const next = vi.fn();
    const handle = createShortcutHandler({ markAllRead, nextSubscription, next });

    handle(key('A', { shiftKey: true }));
    handle(key('J', { shiftKey: true }));
    expect(markAllRead).toHaveBeenCalled();
    expect(nextSubscription).toHaveBeenCalled();
    expect(next).not.toHaveBeenCalled();
  });

  it('kennt die Folgen g a und g s', () => {
    const goAll = vi.fn();
    const goStarred = vi.fn();
    const star = vi.fn();
    const handle = createShortcutHandler({ goAll, goStarred, star });

    handle(key('g'));
    handle(key('a'));
    handle(key('g'));
    handle(key('s'));

    expect(goAll).toHaveBeenCalledTimes(1);
    expect(goStarred).toHaveBeenCalledTimes(1);
    expect(star).not.toHaveBeenCalled();
  });

  it('verwirft eine abgelaufene g-Folge', () => {
    let time = 0;
    const goStarred = vi.fn();
    const star = vi.fn();
    const handle = createShortcutHandler(
      { goStarred, star },
      { now: () => time, sequenceTimeoutMs: 1000 },
    );

    handle(key('g'));
    time = 2000;
    handle(key('s'));

    expect(goStarred).not.toHaveBeenCalled();
    expect(star).toHaveBeenCalled();
  });

  it('ignoriert Tasten in Eingabefeldern', () => {
    const next = vi.fn();
    const handle = createShortcutHandler({ next });
    const input = document.createElement('input');
    document.body.appendChild(input);

    expect(handle(key('j', {}, input))).toBe(false);
    expect(next).not.toHaveBeenCalled();
    expect(isEditableTarget(input)).toBe(true);
    expect(isEditableTarget(document.body)).toBe(false);
  });

  it('ignoriert Tasten mit Strg, Alt oder Meta', () => {
    const reload = vi.fn();
    const handle = createShortcutHandler({ reload });
    expect(handle(key('r', { ctrlKey: true }))).toBe(false);
    expect(handle(key('r', { metaKey: true }))).toBe(false);
    expect(handle(key('r', { altKey: true }))).toBe(false);
    expect(reload).not.toHaveBeenCalled();
  });

  it('ist blockiert, solange ein Dialog offen ist', () => {
    const next = vi.fn();
    const handle = createShortcutHandler({ next }, { isBlocked: () => true });
    expect(handle(key('j'))).toBe(false);
    expect(next).not.toHaveBeenCalled();
  });

  it('lässt Enter auf Schaltflächen durch', () => {
    const toggleOpen = vi.fn();
    const handle = createShortcutHandler({ toggleOpen });
    const button = document.createElement('button');
    expect(handle(key('Enter', {}, button))).toBe(false);
    expect(handle(key('Enter'))).toBe(true);
    expect(toggleOpen).toHaveBeenCalledTimes(1);
  });

  it('meldet unbekannte Tasten als nicht behandelt', () => {
    const handle = createShortcutHandler({});
    expect(handle(key('x'))).toBe(false);
    expect(handle(key('j'))).toBe(false);
  });
});
