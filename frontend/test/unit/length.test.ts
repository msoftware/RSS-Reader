import { describe, expect, it } from 'vitest';
import { formatDuration, lengthInfo } from '@/utils/length';

describe('Lesezeit und Laufzeit', () => {
  it('formatiert Laufzeiten', () => {
    expect(formatDuration(5)).toBe('0:05');
    expect(formatDuration(754)).toBe('12:34');
    expect(formatDuration(3723)).toBe('1:02:03');
  });

  it('zeigt die Lesezeit und bei Videos nur auf Wunsch die Laufzeit', () => {
    const text = { readingTimeMinutes: 4, videoDurationSeconds: null };
    const video = { readingTimeMinutes: 1, videoDurationSeconds: 754 };
    expect(lengthInfo(text, true)).toEqual({
      icon: 'schedule',
      label: '4 Min.',
      description: 'Lesezeit etwa 4 Min.',
    });
    expect(lengthInfo(video, false)?.label).toBe('1 Min.');
    expect(lengthInfo(video, true)).toMatchObject({ icon: 'smart_display', label: '12:34' });
    expect(lengthInfo({ readingTimeMinutes: null, videoDurationSeconds: 0 }, true)?.label).toBe(
      'Video',
    );
    expect(lengthInfo({ readingTimeMinutes: null, videoDurationSeconds: null }, true)).toBeNull();
  });
});
