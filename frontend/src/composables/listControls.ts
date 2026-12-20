/**
 * Verbindung zwischen globalen Aktionen (Kürzel, Ansichtswechsel) und der Artikelliste,
 * die ihren eigenen Scrollbereich hat.
 */
export interface ListControls {
  scrollToArticle: (id: number, behavior?: ScrollBehavior) => void;
  topVisibleId: () => number | null;
  focusList: () => void;
}

const noop: ListControls = {
  scrollToArticle: () => undefined,
  topVisibleId: () => null,
  focusList: () => undefined,
};

let current: ListControls = noop;

export function registerListControls(controls: ListControls): () => void {
  current = controls;
  return () => {
    if (current === controls) {
      current = noop;
    }
  };
}

export function listControls(): ListControls {
  return current;
}
