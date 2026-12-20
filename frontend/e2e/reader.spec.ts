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

  await page.getByRole('button', { name: 'Kompakte Ansicht' }).click();
  await expect(page.locator('.article-item .q-card')).toHaveCount(0);
  await expect(page.locator('.article-item .q-item').first()).toBeVisible();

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
