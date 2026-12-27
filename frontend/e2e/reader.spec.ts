import { expect, test, type Page } from '@playwright/test';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

// Die Tests bauen aufeinander auf: Sie teilen sich eine frisch gestartete Instanz mit leerem Datenordner.
test.describe.configure({ mode: 'serial' });

const FIXTURES = 'http://127.0.0.1:18181';
const here = path.dirname(fileURLToPath(import.meta.url));

interface FeedInfo {
  id: number;
  title: string;
}

async function feeds(page: Page): Promise<FeedInfo[]> {
  const response = await page.request.get('/api/subscriptions');
  const data = (await response.json()) as { feeds: FeedInfo[]; folders: { feeds: FeedInfo[] }[] };
  return [...data.folders.flatMap((f) => f.feeds), ...data.feeds];
}

async function totalUnread(page: Page): Promise<number> {
  const response = await page.request.get('/api/counts');
  return ((await response.json()) as { total: number }).total;
}

test('zeigt ohne Abos einen Hinweis', async ({ page }) => {
  await page.goto('/');
  await expect(
    page.getByText('Noch keine Abos. Füge eins hinzu oder importiere eine OPML-Datei.'),
  ).toBeVisible();
});

test('Abo hinzufügen zeigt die Artikel ohne Neuladen', async ({ page }) => {
  await page.goto('/');
  await page.getByTestId('add-feed').click();
  await page.getByTestId('add-feed-url').fill(`${FIXTURES}/tech.xml`);
  await page.getByTestId('add-feed-submit').click();

  await expect(page).toHaveURL(/\/feed\/\d+$/);
  await expect(page.getByTestId('view-title')).toContainText('Technik-Blog');
  await expect(page.getByTestId('view-title')).toContainText('(30 ungelesen)');
  await expect(page.locator('.article-item')).toHaveCount(30);
  await expect(
    page.getByRole('navigation').or(page.locator('.nav-tree')).getByText('Technik-Blog'),
  ).toBeVisible();
});

test('Abo über eine Website mit verlinktem Feed', async ({ page }) => {
  await page.goto('/');
  await page.getByTestId('add-feed').click();
  await page.getByTestId('add-feed-url').fill(`${FIXTURES}/site.html`);
  await page.getByTestId('add-feed-submit').click();
  await expect(page.getByTestId('view-title')).toContainText('Nachrichten');
  await expect(page.locator('.article-item')).toHaveCount(5);
});

test('Scrollen markiert Artikel als gelesen', async ({ page }) => {
  const tech = (await feeds(page)).find((f) => f.title === 'Technik-Blog')!;
  const before = await totalUnread(page);
  await page.goto(`/feed/${tech.id}`);
  await expect(page.locator('.article-item')).toHaveCount(30);

  const firstItem = page.locator('.article-item').first();
  await expect(firstItem).toHaveClass(/is-unread/);
  await page.locator('.article-scroll').evaluate((el) => el.scrollTo({ top: 1500 }));

  await expect(firstItem).toHaveClass(/is-read/);
  await expect(page.getByTestId('view-title')).not.toContainText('(30 ungelesen)');
  // Gesendet wird gebündelt höchstens einmal pro Sekunde
  await expect.poll(() => totalUnread(page), { timeout: 5000 }).toBeLessThan(before);
  // Gelesene Artikel bleiben bis zum Neuladen in der Liste
  await expect(page.locator('.article-item')).toHaveCount(30);
});

test('Stern setzen und in „Mit Stern“ wiederfinden', async ({ page }) => {
  await page.goto('/');
  const first = page.locator('.article-item').first();
  const title = (await first.locator('.article-title').first().innerText()).trim();
  await first.getByRole('button', { name: 'Stern setzen' }).click();
  await expect(first.getByRole('button', { name: 'Stern entfernen' })).toBeVisible();

  await page.getByTestId('nav-starred').click();
  await expect(page).toHaveURL(/\/starred$/);
  await expect(page.locator('.article-item')).toHaveCount(1);
  await expect(page.locator('.article-item').first()).toContainText(title);
});

test('Artikel in zwei Speicherordnern ablegen', async ({ page }) => {
  await page.goto('/starred');
  const first = page.locator('.article-item').first();
  const title = (await first.locator('.article-title').first().innerText()).trim();
  await first.getByRole('button', { name: 'Speichern in …' }).click();

  const newFolder = page.getByTestId('new-save-folder');
  for (const name of ['Lesen', 'Archiv']) {
    await newFolder.fill(name);
    await page.getByRole('button', { name: 'Anlegen', exact: true }).click();
    await expect(page.getByTestId(`save-folder-${name}`)).toBeVisible();
  }
  await expect(page.getByTestId('save-folder-Lesen')).toHaveAttribute('aria-checked', 'true');
  await expect(page.getByTestId('save-folder-Archiv')).toHaveAttribute('aria-checked', 'true');
  await page.getByTestId('save-to-submit').click();
  await expect(page.locator('.q-dialog')).toHaveCount(0);

  for (const name of ['Lesen', 'Archiv']) {
    await page.locator('.nav-tree').getByText(name, { exact: true }).click();
    await expect(page.getByTestId('view-title')).toContainText(name);
    await expect(page.locator('.article-item')).toHaveCount(1);
    await expect(page.locator('.article-item').first()).toContainText(title);
  }

  // FA-6.4: In der Ordneransicht lässt sich der Artikel wieder entfernen
  await page
    .locator('.article-item')
    .first()
    .getByRole('button', { name: 'Aus Ordner entfernen' })
    .click();
  await expect(page.locator('.article-item')).toHaveCount(0);
  await page.locator('.nav-tree').getByText('Lesen', { exact: true }).click();
  await expect(page.locator('.article-item')).toHaveCount(1);
});

test('Suche findet Artikel und hebt den Begriff hervor', async ({ page }) => {
  await page.goto('/');
  const search = page.getByTestId('search-input');
  await search.fill('Quantencomputer');
  await search.press('Enter');

  await expect(page).toHaveURL(/\/search\?q=Quantencomputer/);
  await expect(page.getByTestId('view-title')).toContainText('1 Treffer');
  await expect(page.locator('.article-item')).toHaveCount(1);
  await expect(page.locator('.article-item mark').first()).toHaveText(/Quantencomputer/i);
  await expect(page.locator('.article-item').first()).toContainText('Technik-Blog Artikel 7');
});

test('Ansicht wechseln bleibt nach dem Neuladen erhalten', async ({ page }) => {
  await page.goto('/');
  await expect(page.locator('.article-item .q-card').first()).toBeVisible();
  // Icon des Abos links neben dem Titel, mit dem Namen des Abos im Tooltip
  const cardIcon = page.locator('.article-item .q-card').first().getByTestId('article-feed-icon');
  await expect(cardIcon).toBeVisible();
  await cardIcon.hover();
  await expect(page.locator('.q-tooltip')).toContainText(/\S/);

  await page.getByRole('button', { name: 'Kompakte Ansicht' }).click();
  await expect(page.locator('.article-item .q-card')).toHaveCount(0);
  await expect(page.locator('.article-item .q-item').first()).toBeVisible();
  await expect(
    page.locator('.article-item .q-item').first().getByTestId('article-feed-icon'),
  ).toBeVisible();

  await page.reload();
  await expect(page.locator('.article-item .q-item').first()).toBeVisible();
  await expect(page.locator('.article-item .q-card')).toHaveCount(0);

  // Tastaturkürzel 1 schaltet zurück auf „Erweitert“
  await page.locator('body').click({ position: { x: 5, y: 790 } });
  await page.keyboard.press('1');
  await expect(page.locator('.article-item .q-card').first()).toBeVisible();
});

test('Tastaturkürzel j öffnet den nächsten Artikel', async ({ page }) => {
  await page.goto('/');
  await expect(page.locator('.article-item').first()).toBeVisible();
  await page.keyboard.press('j');
  const first = page.locator('.article-item').first();
  await expect(first).toHaveClass(/is-selected/);
  await expect(first).toHaveClass(/is-read/);
  await expect(first.locator('.article-content')).toBeVisible();
});

test('Weiterlesen zeigt den Titel des Artikels ganz oben', async ({ page }) => {
  const tech = (await feeds(page)).find((f) => f.title === 'Technik-Blog')!;
  await page.goto(`/feed/${tech.id}`);
  const items = page.locator('.article-item');
  await expect(items.nth(5)).toBeVisible();
  // Abstand zwischen Oberkante des Artikels und Oberkante der Liste
  const offset = (index: number) =>
    items.nth(index).evaluate((el) => {
      const list = el.closest('.article-scroll')!;
      return Math.abs(
        Math.round(el.getBoundingClientRect().top - list.getBoundingClientRect().top),
      );
    });

  await items.nth(2).getByRole('button', { name: 'Weiterlesen' }).click();
  await expect(items.nth(2).locator('.article-content')).toBeVisible();
  await expect.poll(() => offset(2)).toBe(0);

  // Der offene Artikel darüber klappt zu; der neue rutscht trotzdem nicht aus dem Bild
  await items.nth(3).getByRole('button', { name: 'Weiterlesen' }).click();
  await expect(items.nth(3).locator('.article-content')).toBeVisible();
  await expect(items.nth(2).locator('.article-content')).toHaveCount(0);
  await expect.poll(() => offset(3)).toBe(0);
});

test('OPML-Import mit Bericht', async ({ page }) => {
  await page.goto('/');
  await page.getByRole('button', { name: 'Menü' }).click();
  await page.getByTestId('menu-opml-import').click();
  await page.getByTestId('opml-file').setInputFiles(path.join(here, 'fixtures', 'import.opml'));
  await page.getByTestId('opml-submit').click();

  const report = page.getByTestId('opml-report');
  await expect(report).toContainText('2 neue Abos importiert, 1 übersprungen, 0 fehlerhaft.');
  await expect(report).toContainText('Import-Ordner');
  await page.getByRole('button', { name: 'Schließen' }).click();

  await expect(page.locator('.nav-tree').getByText('Import-Ordner')).toBeVisible();
  await expect.poll(async () => (await feeds(page)).length).toBe(4);
});

test('Regel anlegen, testen und auf vorhandene Artikel anwenden', async ({ page }) => {
  const tech = (await feeds(page)).find((f) => f.title === 'Technik-Blog');
  expect(tech).toBeDefined();
  const visible = async (includeHidden: boolean) => {
    const response = await page.request.get(
      `/api/articles?feedId=${tech!.id}&size=200${includeHidden ? '&includeHidden=true' : ''}`,
    );
    const data = (await response.json()) as { items: { summary: string | null }[] };
    return data.items.filter((a) => a.summary?.includes('Quantencomputer')).length;
  };
  expect(await visible(false)).toBe(1);

  await page.goto('/settings');
  await page.getByTestId('open-rules').click();
  await expect(page).toHaveURL(/\/rules$/);
  await expect(page.getByTestId('rules-empty')).toBeVisible();

  await page.getByTestId('rule-new').click();
  const editor = page.getByTestId('rule-editor');
  await page.getByTestId('rule-name').fill('Quanten ausblenden');
  await page.getByTestId('rule-condition-field').click();
  await page.getByRole('option', { name: 'Inhalt' }).click();
  await page.getByTestId('rule-condition-value').fill('QUANTENCOMPUTER');
  await page.getByTestId('rule-action-type').click();
  await page.getByRole('option', { name: 'Ausblenden' }).click();
  await page.getByTestId('rule-test').click();
  await expect(page.getByTestId('rule-test-result')).toContainText('Trifft 1 von');
  await page.getByTestId('rule-save').click();
  await expect(editor).toBeHidden();
  await expect(page.getByTestId('rule-item')).toHaveCount(1);
  await expect(page.getByTestId('rule-item')).toContainText('Inhalt enthält „QUANTENCOMPUTER“');

  await page.getByTestId('rule-menu').click();
  await page.getByTestId('rule-apply').click();
  await page.getByRole('button', { name: 'Auf 1 Artikel anwenden' }).click();
  await expect(page.getByText('Auf 1 Artikel angewendet.')).toBeVisible();

  // Ausgeblendete Artikel erscheinen nur mit „Ausgeblendete zeigen“
  expect(await visible(false)).toBe(0);
  expect(await visible(true)).toBe(1);
  await page.goto(`/feed/${tech!.id}`);
  await page.getByTestId('toggle-hidden').click();
  await expect(page).toHaveURL(/hidden=1/);

  // Benachrichtigung je Abo über das Kontextmenü
  await page.locator('.nav-tree').getByText('Technik-Blog').click({ button: 'right' });
  await page.getByTestId('feed-notify').click();
  await expect(page.getByText('Benachrichtigung für „Technik-Blog“ eingeschaltet')).toBeVisible();
  await page.goto('/rules');
  await expect(page.getByTestId('rule-item')).toHaveCount(2);
  await expect(page.getByTestId('rule-item').nth(1)).toContainText('Neue Artikel: Technik-Blog');
});

test('Web-Feed mit Vorschau anlegen und Feed-Einstellungen anwenden', async ({ page }) => {
  await page.goto('/');
  await page.getByTestId('add-feed').click();
  await page.getByTestId('add-feed-source').getByText('Webseite ohne Feed').click();
  await page.getByTestId('add-feed-url').fill(`${FIXTURES}/stadtwerke/`);
  await page.getByTestId('scraper-item').fill('article.teaser');
  await page.getByTestId('scraper-title').fill('h2');
  await page.getByTestId('scraper-link').fill('a');
  await page.getByTestId('scraper-date').fill('time, .datum');
  await page.getByTestId('scraper-date-format').fill('dd.MM.yyyy');
  await page.getByLabel('Zusammenfassung').fill('p.lead');
  await page.getByTestId('add-feed-preview').click();
  const preview = page.getByTestId('web-preview');
  await expect(preview).toContainText('2 von 3 Einträgen vollständig');
  await expect(preview).toContainText(`${FIXTURES}/stadtwerke/wasser`);
  await expect(preview).toContainText('Übersprungen, es fehlt: Link');
  await page.getByTestId('add-feed-submit').click();

  await expect(page).toHaveURL(/\/feed\/\d+$/);
  await expect(page.getByTestId('view-title')).toContainText('Stadtwerke');
  await expect(page.locator('.article-item')).toHaveCount(2);
  await expect(page.getByTestId('article-length').first()).toContainText('1 Min.');

  // Feed-Einstellungen: Umschreib-Regel mit Vorschau, dann auf vorhandene Artikel anwenden
  await page.locator('.nav-tree').getByText('Stadtwerke').click({ button: 'right' });
  await page.getByTestId('feed-settings').click();
  await page.getByTestId('feed-settings-tab-rewrite').click();
  await page.getByTestId('rewrite-rule-add').click();
  await page.getByTestId('rewrite-rule-type').click();
  await page.getByRole('option', { name: 'Text ersetzen' }).click();
  await page.getByTestId('rewrite-rule-pattern').fill(' ?Anzeige: [^<]*');
  await page.getByTestId('rewrite-rule-replacement').fill('');
  await page.getByTestId('feed-settings-preview-btn').click();
  await expect(page.getByTestId('preview-before')).toContainText('Anzeige: Strom sparen!');
  await expect(page.getByTestId('preview-after')).toContainText('Vier weitere Ladepunkte.');
  await expect(page.getByTestId('preview-after')).not.toContainText('Anzeige');
  await page.getByTestId('feed-settings-reprocess').click();
  await page.getByRole('button', { name: 'Anwenden', exact: true }).click();
  await expect(page.getByText('2 Artikel neu verarbeitet')).toBeVisible();

  const web = (await feeds(page)).find((f) => f.title === 'Stadtwerke')!;
  const response = await page.request.get(`/api/articles?feedId=${web.id}`);
  const data = (await response.json()) as { items: { summary: string | null }[] };
  expect(data.items.every((a) => !a.summary?.includes('Anzeige'))).toBe(true);
  expect(data.items.some((a) => a.summary === 'Vier weitere Ladepunkte.')).toBe(true);
});

test('Seite über das Bookmarklet-Ziel speichern', async ({ page }) => {
  const target = `${FIXTURES}/magazin/artikel`;
  await page.goto(`/save?url=${encodeURIComponent(target)}&title=${encodeURIComponent('Ersatz')}`);
  await expect(page.getByTestId('save-page-url')).toHaveValue(target);
  await expect(page.getByTestId('save-page-title')).toHaveValue('Ersatz');
  const folder = page.locator('[data-test^="save-page-folder-"]').first();
  const folderName = ((await folder.getAttribute('data-test')) ?? '').replace(
    'save-page-folder-',
    '',
  );
  await folder.click();
  await page.getByTestId('save-page-submit').click();

  const result = page.getByTestId('save-page-result');
  await expect(result).toContainText('Gespeichert:');
  await expect(result).toContainText('Wärmepumpen im Altbau');
  await expect(page.getByTestId('save-page-feeds')).toContainText('Magazin-Feed');
  await page.getByRole('button', { name: 'Gespeicherte Seiten' }).click();

  await expect(page).toHaveURL(/\/pages$/);
  await expect(page.getByTestId('view-title')).toContainText('Gespeicherte Seiten');
  await expect(page.locator('.article-item')).toHaveCount(1);
  await expect(page.getByTestId('nav-pages')).toContainText('1');
  await page.keyboard.press('j');
  const item = page.locator('.article-item').first();
  await expect(item.locator('.article-content')).toContainText('Heizlastberechnung');
  await expect(item.locator('.article-content')).not.toContainText('Impressum');
  await expect(item.getByTestId('page-refetch')).toBeVisible();

  // Liegt auch im gewählten Speicherordner
  await page.locator('.nav-tree').getByText(folderName, { exact: true }).click();
  await expect(
    page.locator('.article-item').filter({ hasText: 'Wärmepumpen im Altbau' }),
  ).toHaveCount(1);
});

test('Statistik zeigt inaktive Abos und bestellt sie ab', async ({ page }) => {
  await page.goto('/');
  await page.getByRole('button', { name: 'Menü' }).click();
  await page.getByTestId('menu-stats').click();
  await expect(page).toHaveURL(/\/stats$/);
  await expect(page.getByTestId('daily-chart')).toBeVisible();
  const table = page.getByTestId('stats-table');
  await expect(table).toContainText('Technik-Blog');

  // Die Test-Feeds sind vom Juni 2026: länger als 90 Tage ohne neuen Artikel
  await page.getByTestId('filter-inactive').click();
  const row = table.locator('tbody tr').filter({ hasText: 'Import B' });
  await expect(row).toContainText('Inaktiv');
  const before = (await feeds(page)).length;
  await row.getByRole('checkbox').click();
  await page.getByTestId('stats-unsubscribe').click();
  await page.getByRole('button', { name: 'Abbestellen', exact: true }).click();
  await expect(page.getByText('„Import B“ abbestellt')).toBeVisible();
  await expect(row).toHaveCount(0);
  expect((await feeds(page)).length).toBe(before - 1);
});

test('KI: Verbindungstest, Dubletten mit „+2 Quellen“ und gespeicherte Zusammenfassung', async ({
  page,
}) => {
  test.setTimeout(90_000);
  await page.goto('/settings');
  const card = page.getByTestId('ai-settings');
  await card.getByTestId('ai-chat-url').fill(`${FIXTURES}/v1`);
  await card.getByTestId('ai-chat-model').fill('test/chat');
  await card.getByTestId('ai-embedding-model').fill('test/embed');
  for (const feature of ['summary', 'embeddings', 'duplicates']) {
    await card.getByTestId(`ai-feature-${feature}`).click();
  }
  await card.getByTestId('ai-enabled').click();
  // Hinweis auf die Übertragung an den Anbieter
  await expect(page.getByText('sendet der Reader Artikeltexte an 127.0.0.1:18181')).toBeVisible();
  await page.getByRole('button', { name: 'Einschalten' }).click();
  await card.getByTestId('ai-test').click();
  const result = card.getByTestId('ai-test-result');
  await expect(result).toContainText('Modellliste: OK');
  await expect(result).toContainText('Chat: OK');
  await expect(result).toContainText('Embeddings: OK');
  await expect(result).toContainText('Vektorlänge 1024');

  for (const feed of ['agentur', 'zeitung', 'blog']) {
    const response = await page.request.post('/api/feeds', {
      data: { url: `${FIXTURES}/${feed}.xml` },
    });
    expect(response.ok()).toBe(true);
  }
  // Der Hintergrund-Job berechnet die Vektoren und bündelt die Dubletten
  await expect
    .poll(
      async () => {
        const status = (await (await page.request.get('/api/ai/status')).json()) as {
          embeddings: { done: number; total: number; running: boolean };
        };
        return (
          status.embeddings.total > 0 &&
          status.embeddings.done === status.embeddings.total &&
          !status.embeddings.running
        );
      },
      { timeout: 60_000 },
    )
    .toBe(true);

  await page.goto('/');
  const volcano = page.locator('.article-item').filter({ hasText: /Vulkan/ });
  await expect(volcano).toHaveCount(1);
  await expect(volcano).toContainText('Vulkanausbruch auf Island');
  await expect(volcano.getByTestId('cluster-badge')).toHaveText(/\+2 Quellen/);
  await volcano.getByTestId('cluster-badge').click();
  await expect(page.getByRole('menu').or(page.locator('.q-menu'))).toContainText('Zeitung');
  await page.keyboard.press('Escape');

  // Zusammenfassung gestreamt, beim zweiten Öffnen ohne neuen Aufruf
  const kernel = page.locator('.article-item').filter({ hasText: 'Kernel 7.0 veröffentlicht' });
  await kernel.getByRole('button', { name: 'Weiterlesen' }).click();
  await kernel.getByTestId('ai-summarize').click();
  const summary = kernel.getByTestId('ai-summary');
  await expect(summary).toContainText('Kernpunkt eins aus dem Artikel');
  await expect(summary.locator('strong')).toHaveText('Fettdruck');
  const chatCalls = (
    (await (await page.request.get(`${FIXTURES}/v1/_stats`)).json()) as { chat: number }
  ).chat;

  await page.reload();
  // Der Artikel ist jetzt gelesen
  await page.getByTestId('filter-toggle').getByText('Alle').click();
  const again = page.locator('.article-item').filter({ hasText: 'Kernel 7.0 veröffentlicht' });
  await again.getByRole('button', { name: 'Weiterlesen' }).click();
  await expect(again.getByTestId('ai-summary')).toContainText('(gespeichert)');
  await expect(again.getByTestId('ai-summary')).toContainText('Kernpunkt zwei');
  const after = (
    (await (await page.request.get(`${FIXTURES}/v1/_stats`)).json()) as { chat: number }
  ).chat;
  expect(after).toBe(chatCalls);
});

test('KI Stufe 3: KI-Bedingung, Übersetzen, Vorlesen und Frage stellen', async ({ page }) => {
  test.setTimeout(90_000);
  const settings = await page.request.put('/api/ai/settings', {
    data: {
      enabled: true,
      chatBaseUrl: `${FIXTURES}/v1`,
      chatModel: 'test/chat',
      embeddingModel: 'test/embed',
      features: {
        summary: true,
        embeddings: true,
        duplicates: true,
        translation: true,
        ask: true,
        filterRules: true,
        readAloud: true,
        authorship: true,
      },
    },
  });
  expect(settings.ok()).toBe(true);
  expect(
    (await page.request.post('/api/feeds', { data: { url: `${FIXTURES}/english.xml` } })).ok(),
  ).toBe(true);

  // KI-Bedingung: testen und auf vorhandene Artikel anwenden (FA-E.2.8)
  const rule = {
    name: 'Werbung',
    conditions: [{ field: 'AI', operator: 'MATCHES', value: 'Werbung' }],
    actions: [{ type: 'HIDE' }],
  };
  const tested = (await (await page.request.post('/api/rules/test', { data: rule })).json()) as {
    matches: { title: string }[];
    ai: { checked: number; unchecked: number };
  };
  expect(tested.matches.map((m) => m.title)).toEqual(['Anzeige: Kaffee im Abo']);
  expect(tested.ai.unchecked).toBe(0);
  const created = (await (await page.request.post('/api/rules', { data: rule })).json()) as {
    id: number;
  };
  const applied = await page.request.post(`/api/rules/${created.id}/apply?dryRun=false`);
  expect(((await applied.json()) as { updated: number }).updated).toBe(1);

  await page.goto('/');
  await expect(page.locator('.article-item').filter({ hasText: 'Anzeige: Kaffee' })).toHaveCount(0);

  // Übersetzen und zurück zum Original (FA-K.12), Vorlesen im Browser (FA-K.13)
  const coffee = page.locator('.article-item').filter({ hasText: 'New coffee machine tested' });
  await coffee.getByRole('button', { name: 'Weiterlesen' }).click();
  await expect(coffee.getByTestId('read-aloud')).toBeVisible();
  await coffee.getByTestId('ai-translate').click();
  const translation = coffee.getByTestId('ai-translation');
  await expect(translation).toContainText('Neue Kaffeemaschine im Test');
  await expect(translation).toContainText('Die Maschine kocht schnell und leise.');
  // Struktur bleibt erhalten: Tabelle und Liste, der Platzhalter-Link ohne Adresse wird zu Text
  const translatedHtml = translation.getByTestId('ai-translation-html');
  await expect(translatedHtml.locator('table td')).toHaveText(['Lautstärke', 'leise']);
  await expect(translatedHtml.locator('ul li')).toHaveText(['Schnell', 'Leise']);
  await expect(translatedHtml.locator('a')).toHaveCount(0);
  await expect(coffee.getByText('fast and quiet')).toHaveCount(0);
  await coffee.getByTestId('ai-show-original').click();
  await expect(coffee.locator('.article-content')).toContainText('fast and quiet');

  // KI-Einschätzung auf Knopfdruck, mit Begründung und Hinweis auf die Unsicherheit
  await coffee.getByTestId('ai-authorship').click();
  const assessment = coffee.getByTestId('ai-authorship-result');
  await expect(assessment.getByTestId('ai-authorship-level')).toContainText('Eher KI · 72 %');
  await expect(assessment).toContainText('Glatter Aufbau mit wenig konkreten Details.');
  await expect(assessment).toContainText('gleichförmige Sätze');
  await expect(assessment).toContainText('konkrete Messwerte');
  await expect(assessment).toContainText('Solche Einschätzungen sind unsicher');
  await expect(coffee.getByTestId('ai-authorship')).toHaveCount(0);

  // Frage an die eigenen Artikel mit nummerierter Quelle (FA-K.10)
  const list = (await (await page.request.get('/api/articles?size=100')).json()) as {
    items: { id: number; title: string }[];
  };
  const volcano = list.items.find((a) => a.title === 'Vulkanausbruch auf Island');
  expect(volcano).toBeDefined();
  await page.request.put(`/api/articles/${volcano?.id}/star`);
  await page.getByTestId('ask-open').click();
  const dialog = page.getByTestId('ask-dialog');
  await dialog.getByTestId('ask-input').fill('Was ist mit dem Vulkan auf Island?');
  await dialog.getByTestId('ask-submit').click();
  await expect(dialog.getByTestId('ask-answer')).toContainText('Vulkan ausgebrochen');
  await expect(dialog.getByTestId('ask-sources')).toContainText('Vulkanausbruch auf Island');
  await dialog.locator('a.citation').first().click();
  await expect(page).toHaveURL(new RegExp(`/article/${volcano?.id}$`));
});

test('YouTube: Video-Zusammenfassung aus dem Transkript', async ({ page }) => {
  test.setTimeout(60_000);
  const settings = await page.request.put('/api/ai/settings', {
    data: {
      enabled: true,
      chatBaseUrl: `${FIXTURES}/v1`,
      chatModel: 'test/chat',
      features: { videoSummaries: true },
    },
  });
  expect(settings.ok()).toBe(true);

  // Bei YouTube-Adressen bietet der Dialog „Shorts weglassen“ an
  await page.goto('/');
  await page.getByTestId('add-feed').click();
  await expect(page.getByTestId('add-feed-no-shorts')).toHaveCount(0);
  await page.getByTestId('add-feed-url').fill('https://www.youtube.com/@kaffee');
  await expect(page.getByTestId('add-feed-no-shorts')).toBeVisible();
  await page.keyboard.press('Escape');

  const feed = (await (
    await page.request.post('/api/feeds', { data: { url: `${FIXTURES}/youtube.xml` } })
  ).json()) as { id: number };
  // Der Hintergrundjob holt das Transkript und fasst es zusammen
  await expect
    .poll(
      async () => {
        const list = (await (await page.request.get(`/api/articles?feedId=${feed.id}`)).json()) as {
          items: { title: string; videoSummary: boolean }[];
        };
        return list.items.filter((a) => a.videoSummary).map((a) => a.title);
      },
      { timeout: 20_000 },
    )
    .toEqual(['Kaffeemaschine im Test']);

  await page.reload();
  const video = page.locator('.article-item').filter({ hasText: 'Kaffeemaschine im Test' });
  await expect(video).toContainText('Eine Kaffeemaschine im Test · Sie ist schnell und leise');
  await expect(video).not.toContainText('Jetzt abonnieren');
  await video.getByRole('button', { name: 'Weiterlesen' }).click();
  const summary = video.getByTestId('video-summary');
  await expect(summary).toContainText('Video-Zusammenfassung');
  await expect(summary).toContainText('(aus dem Transkript)');
  await expect(summary.locator('strong')).toHaveText('leise');
  await expect(video.getByTestId('ai-summarize')).toHaveCount(0);

  // Abspielen im Reader: der Player lädt erst auf Klick, ohne Cookies; YouTube selbst bleibt im Test außen vor
  await page.route('https://www.youtube-nocookie.com/**', (route) =>
    route.fulfill({ contentType: 'text/html', body: '<p>Player</p>' }),
  );
  await expect(video.getByTestId('video-player')).toHaveCount(0);
  await video.getByTestId('video-play').click();
  await expect(video.getByTestId('video-player').locator('iframe')).toHaveAttribute(
    'src',
    'https://www.youtube-nocookie.com/embed/coffee00001?autoplay=1&rel=0&playsinline=1',
  );
  await expect(
    video.getByTestId('video-player').frameLocator('iframe').getByText('Player'),
  ).toBeVisible();
  await expect(video.getByTestId('video-play')).toContainText('Video schließen');
  await video.getByTestId('video-play').click();
  await expect(video.getByTestId('video-player')).toHaveCount(0);
  await video.getByTestId('video-transcript').click();
  await expect(video.getByTestId('video-transcript-text')).toContainText(
    'today we test a coffee machine it is fast and quiet',
  );

  // Ohne Untertitel: Hinweis und Knopf für einen neuen Versuch
  const live = page.locator('.article-item').filter({ hasText: 'Livestream ohne Untertitel' });
  await live.getByRole('button', { name: 'Weiterlesen' }).click();
  await expect(live.getByTestId('video-summary')).toContainText(
    'Das Video hat (noch) keine Untertitel.',
  );
  await live.getByTestId('video-summarize').click();
  await expect(live.getByTestId('video-summary')).toContainText('keine Untertitel');
});
