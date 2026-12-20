import { computed } from 'vue';
import { useQuasar } from 'quasar';
import { useArticlesStore } from '@/stores/articles';
import SaveToDialog from '@/components/SaveToDialog.vue';

/** Aktionen an einem Artikel, die Dialoge oder Meldungen brauchen. */
export function useArticleActions() {
  const $q = useQuasar();
  const articles = useArticlesStore();

  function openSaveDialog(articleId: number) {
    $q.dialog({ component: SaveToDialog, componentProps: { articleId } });
  }

  /** In der Ansicht eines Speicherordners: Artikel daraus entfernen (FA-6.4). */
  const currentSaveFolderId = computed(() =>
    articles.view?.kind === 'saved' ? articles.view.id : null,
  );

  async function removeFromCurrentFolder(articleId: number) {
    const folderId = currentSaveFolderId.value;
    if (folderId === null) return;
    try {
      await articles.removeFromSaveFolder(articleId, folderId);
      $q.notify({ type: 'positive', message: 'Aus dem Speicherordner entfernt', timeout: 1500 });
    } catch (error) {
      $q.notify({ type: 'negative', message: (error as Error).message });
    }
  }

  function openOriginal(link: string | null) {
    if (link) {
      window.open(link, '_blank', 'noopener,noreferrer');
    }
  }

  async function markAllRead() {
    const count = articles.unreadInView;
    const run = async () => {
      try {
        const updated = await articles.markAllRead();
        $q.notify({ type: 'positive', message: `${updated} Artikel als gelesen markiert` });
      } catch (error) {
        $q.notify({ type: 'negative', message: (error as Error).message });
      }
    };
    if (count >= 100) {
      $q.dialog({
        title: 'Alle als gelesen markieren?',
        message: `${count} Artikel in dieser Ansicht werden als gelesen markiert.`,
        cancel: { label: 'Abbrechen', flat: true, noCaps: true },
        ok: { label: 'Als gelesen markieren', color: 'primary', unelevated: true, noCaps: true },
        persistent: false,
      }).onOk(() => void run());
    } else {
      await run();
    }
  }

  return {
    openSaveDialog,
    openOriginal,
    markAllRead,
    currentSaveFolderId,
    removeFromCurrentFolder,
  };
}
