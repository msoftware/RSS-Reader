import { describe, expect, it } from 'vitest';
import { youtubeEmbedUrl } from '@/utils/youtube';

describe('youtubeEmbedUrl', () => {
  it('bettet nur gültige Video-IDs ohne Cookies ein', () => {
    expect(youtubeEmbedUrl('coffee00001')).toBe(
      'https://www.youtube-nocookie.com/embed/coffee00001?autoplay=1&rel=0&playsinline=1',
    );
    expect(youtubeEmbedUrl('dQw4w9WgXcQ')).toContain('/embed/dQw4w9WgXcQ?');
  });

  it('lehnt alles andere ab', () => {
    expect(youtubeEmbedUrl(null)).toBeNull();
    expect(youtubeEmbedUrl('')).toBeNull();
    expect(youtubeEmbedUrl('zu-kurz')).toBeNull();
    expect(youtubeEmbedUrl('abc"onload=x')).toBeNull();
    expect(youtubeEmbedUrl('../../evil1')).toBeNull();
  });
});
