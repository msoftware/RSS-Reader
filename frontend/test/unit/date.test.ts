import { describe, expect, it } from 'vitest';
import { escapeHtml, relativeDate } from '@/utils/date';

describe('relativeDate', () => {
  const now = new Date(2026, 5, 15, 12, 0, 0);

  it('zeigt Minuten und Stunden', () => {
    expect(relativeDate(new Date(2026, 5, 15, 11, 59, 30).toISOString(), now)).toBe('gerade eben');
    expect(relativeDate(new Date(2026, 5, 15, 11, 55).toISOString(), now)).toBe('vor 5 Min.');
    expect(relativeDate(new Date(2026, 5, 15, 9, 0).toISOString(), now)).toBe('vor 3 Std.');
  });

  it('zeigt gestern und Tage', () => {
    expect(relativeDate(new Date(2026, 5, 14, 23, 0).toISOString(), now)).toBe('gestern');
    expect(relativeDate(new Date(2026, 5, 12, 8, 0).toISOString(), now)).toBe('vor 3 Tagen');
  });

  it('zeigt ältere Daten absolut', () => {
    expect(relativeDate(new Date(2026, 0, 3).toISOString(), now)).toBe('3. Jan.');
    expect(relativeDate(new Date(2024, 0, 3).toISOString(), now)).toBe('03.01.2024');
  });
});

describe('escapeHtml', () => {
  it('maskiert HTML-Zeichen', () => {
    expect(escapeHtml('<b>"A" & \'B\'</b>')).toBe(
      '&lt;b&gt;&quot;A&quot; &amp; &#39;B&#39;&lt;/b&gt;',
    );
    expect(escapeHtml(null)).toBe('');
  });
});
