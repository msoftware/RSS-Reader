import { describe, expect, it, vi } from 'vitest';
import { defineComponent, h, ref } from 'vue';
import { mount } from '@vue/test-utils';
import { useMarkReadOnScroll } from '@/composables/useMarkReadOnScroll';

type Callback = (entries: IntersectionObserverEntry[]) => void;

class FakeObserver {
  static last: FakeObserver | null = null;
  observed: Element[] = [];
  constructor(
    public callback: Callback,
    public options: IntersectionObserverInit,
  ) {
    FakeObserver.last = this;
  }
  observe(el: Element) {
    this.observed.push(el);
  }
  unobserve(el: Element) {
    this.observed = this.observed.filter((e) => e !== el);
  }
  disconnect() {
    this.observed = [];
  }
}

function entry(id: number, top: number, intersecting = false): IntersectionObserverEntry {
  const target = document.createElement('div');
  target.dataset.articleId = String(id);
  return {
    target,
    isIntersecting: intersecting,
    boundingClientRect: { top } as DOMRectReadOnly,
    rootBounds: { top: 100 } as DOMRectReadOnly,
  } as unknown as IntersectionObserverEntry;
}

function setup(options: { enabled?: boolean; skip?: number[] } = {}) {
  vi.stubGlobal('IntersectionObserver', FakeObserver);
  const onScrolledPast = vi.fn();
  let api!: ReturnType<typeof useMarkReadOnScroll>;
  const root = ref<HTMLElement | null>(document.createElement('div'));
  mount(
    defineComponent({
      setup() {
        api = useMarkReadOnScroll(root, {
          enabled: () => options.enabled ?? true,
          shouldSkip: (id) => (options.skip ?? []).includes(id),
          onScrolledPast,
        });
        return () => h('div');
      },
    }),
  );
  return { api, onScrolledPast, root };
}

describe('useMarkReadOnScroll', () => {
  it('beobachtet am Listencontainer als Wurzel', () => {
    const { api, root } = setup();
    const el = document.createElement('div');
    api.observe(el);
    expect(FakeObserver.last?.options.root).toBe(root.value);
    expect(FakeObserver.last?.observed).toContain(el);
  });

  it('markiert Artikel, deren Oberkante über die Oberkante der Liste gescrollt wurde', () => {
    const { api, onScrolledPast } = setup();
    api.handle([entry(1, 40), entry(2, 300), entry(3, 150, true)]);
    expect(onScrolledPast).toHaveBeenCalledTimes(1);
    expect(onScrolledPast).toHaveBeenCalledWith(1);
  });

  it('überspringt gelesene oder ausgenommene Artikel', () => {
    const { api, onScrolledPast } = setup({ skip: [1] });
    api.handle([entry(1, 40), entry(2, 50)]);
    expect(onScrolledPast).toHaveBeenCalledWith(2);
    expect(onScrolledPast).not.toHaveBeenCalledWith(1);
  });

  it('macht nichts, wenn automatisches Markieren abgeschaltet ist', () => {
    const { api, onScrolledPast } = setup({ enabled: false });
    api.handle([entry(1, 40)]);
    expect(onScrolledPast).not.toHaveBeenCalled();
  });
});
