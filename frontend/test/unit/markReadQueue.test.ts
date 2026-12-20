import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createMarkReadQueue } from '@/composables/useMarkReadOnScroll';

describe('createMarkReadQueue', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('sendet gesammelte IDs gebündelt in einem Aufruf', async () => {
    const send = vi.fn().mockResolvedValue(undefined);
    const queue = createMarkReadQueue({ send });

    queue.add(1);
    queue.add(2);
    queue.add(3);
    expect(send).not.toHaveBeenCalled();

    await vi.advanceTimersByTimeAsync(0);
    expect(send).toHaveBeenCalledTimes(1);
    expect(send).toHaveBeenCalledWith([1, 2, 3]);
  });

  it('sendet höchstens einmal pro Sekunde', async () => {
    const send = vi.fn().mockResolvedValue(undefined);
    const queue = createMarkReadQueue({ send });

    queue.add(1);
    await vi.advanceTimersByTimeAsync(0);
    expect(send).toHaveBeenCalledTimes(1);

    queue.add(2);
    queue.add(3);
    await vi.advanceTimersByTimeAsync(500);
    expect(send).toHaveBeenCalledTimes(1);

    await vi.advanceTimersByTimeAsync(500);
    expect(send).toHaveBeenCalledTimes(2);
    expect(send).toHaveBeenLastCalledWith([2, 3]);
  });

  it('sendet doppelte IDs nur einmal', async () => {
    const send = vi.fn().mockResolvedValue(undefined);
    const queue = createMarkReadQueue({ send });
    queue.add(7);
    queue.add(7);
    await vi.advanceTimersByTimeAsync(0);
    expect(send).toHaveBeenCalledWith([7]);
  });

  it('wiederholt fehlgeschlagene Aufrufe bis zu dreimal', async () => {
    const send = vi
      .fn()
      .mockRejectedValueOnce(new Error('Netz'))
      .mockRejectedValueOnce(new Error('Netz'))
      .mockResolvedValue(undefined);
    const onError = vi.fn();
    const queue = createMarkReadQueue({ send, onError });

    queue.add(5);
    await vi.advanceTimersByTimeAsync(10_000);

    expect(send).toHaveBeenCalledTimes(3);
    expect(onError).not.toHaveBeenCalled();
  });

  it('meldet einen Fehler nach dem dritten erfolglosen Wiederholen', async () => {
    const send = vi.fn().mockRejectedValue(new Error('Netz'));
    const onError = vi.fn();
    const queue = createMarkReadQueue({ send, onError });

    queue.add(5);
    await vi.advanceTimersByTimeAsync(20_000);

    expect(send).toHaveBeenCalledTimes(4);
    expect(onError).toHaveBeenCalledTimes(1);
    expect(onError.mock.calls[0]?.[1]).toEqual([5]);
  });

  it('nimmt als ungelesen markierte Artikel aus der Warteschlange und merkt sie sich', async () => {
    const send = vi.fn().mockResolvedValue(undefined);
    const queue = createMarkReadQueue({ send });

    queue.add(1);
    queue.add(2);
    queue.exclude(2);

    expect(queue.isExcluded(2)).toBe(true);
    expect(queue.isExcluded(1)).toBe(false);
    await vi.advanceTimersByTimeAsync(0);
    expect(send).toHaveBeenCalledWith([1]);
  });

  it('sendet beim Verlassen der Seite den Rest per Beacon', () => {
    const send = vi.fn().mockResolvedValue(undefined);
    const beacon = vi.fn().mockReturnValue(true);
    const queue = createMarkReadQueue({ send, beacon });

    queue.add(1);
    queue.add(2);
    queue.flushWithBeacon();

    expect(beacon).toHaveBeenCalledWith([1, 2]);
    expect(send).not.toHaveBeenCalled();
    expect(queue.pendingIds()).toEqual([]);
  });

  it('weicht auf einen normalen Aufruf aus, wenn sendBeacon fehlschlägt', () => {
    const send = vi.fn().mockResolvedValue(undefined);
    const queue = createMarkReadQueue({ send, beacon: () => false });

    queue.add(3);
    queue.flushWithBeacon();

    expect(send).toHaveBeenCalledWith([3]);
  });

  it('flush sendet sofort', async () => {
    const send = vi.fn().mockResolvedValue(undefined);
    const queue = createMarkReadQueue({ send });
    queue.add(9);
    await queue.flush();
    expect(send).toHaveBeenCalledWith([9]);
  });
});
