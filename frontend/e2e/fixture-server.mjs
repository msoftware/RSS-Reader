// Liefert Test-Feeds für die E2E-Tests auf http://127.0.0.1:18181
import http from 'node:http';

const PORT = Number(process.env.FIXTURE_PORT ?? 18181);
const BASE = `http://127.0.0.1:${PORT}`;

function rss(title, slug, count, extra = () => '') {
  const now = Date.UTC(2026, 5, 1, 12, 0, 0);
  const items = Array.from({ length: count }, (_, i) => {
    const n = i + 1;
    const date = new Date(now - n * 3_600_000).toUTCString();
    return `<item>
      <title>${title} Artikel ${n}</title>
      <link>${BASE}/${slug}/${n}</link>
      <guid>${BASE}/${slug}/${n}</guid>
      <pubDate>${date}</pubDate>
      <description><![CDATA[<p>Inhalt von Artikel ${n} aus ${title}. ${extra(n)}</p>
        <p>Lorem ipsum dolor sit amet, consectetur adipiscing elit, sed do eiusmod tempor incididunt ut labore.</p>
        <p>Ut enim ad minim veniam, quis nostrud exercitation ullamco laboris nisi ut aliquip ex ea commodo.</p>]]></description>
    </item>`;
  }).join('\n');
  return `<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0"><channel>
  <title>${title}</title>
  <link>${BASE}/${slug}</link>
  <description>Testfeed ${title}</description>
  ${items}
</channel></rss>`;
}

const routes = {
  '/tech.xml': () => [
    'application/rss+xml',
    rss('Technik-Blog', 'tech', 30, (n) =>
      n === 7 ? 'Ein Quantencomputer rechnet schneller.' : '',
    ),
  ],
  '/news.xml': () => ['application/rss+xml', rss('Nachrichten', 'news', 5)],
  '/opml-a.xml': () => ['application/rss+xml', rss('Import A', 'a', 3)],
  '/opml-b.xml': () => ['application/rss+xml', rss('Import B', 'b', 3)],
  '/stadtwerke/': () => [
    'text/html',
    `<!doctype html><html><head><title>Stadtwerke</title></head><body>
     <article class="teaser"><h2>Neue Ladesäulen</h2><time datetime="2026-06-01T10:00:00Z">1.6.2026</time>
       <p class="lead">Vier weitere Ladepunkte. Anzeige: Strom sparen!</p><a href="/stadtwerke/ladesaeulen">mehr</a></article>
     <article class="teaser"><h2>Wasserzähler</h2><span class="datum">28.05.2026</span>
       <p class="lead">Tausch im Juni.</p><a href="wasser">mehr</a></article>
     <article class="teaser"><h2>Ohne Link</h2></article>
     </body></html>`,
  ],
  '/magazin/artikel': () => [
    'text/html',
    `<!doctype html><html lang="de"><head><title>Wärmepumpen | Magazin</title>
     <meta property="og:title" content="Wärmepumpen im Altbau">
     <meta name="author" content="Erika Beispiel">
     <link rel="alternate" type="application/rss+xml" title="Magazin-Feed" href="/news.xml"></head>
     <body><nav><a href="/">Start</a> <a href="/themen">Themen</a></nav>
     <article><h1>Wärmepumpen im Altbau</h1>
     <p>Viele Hausbesitzer fragen sich, ob eine Wärmepumpe auch im unsanierten Altbau sinnvoll ist, oder ob erst gedämmt werden muss.</p>
     <p>Feldtests zeigen gute Werte, wenn die Vorlauftemperatur sorgfältig eingestellt wird und einzelne Räume größere Heizkörper bekommen.</p>
     <p>Entscheidend ist eine ehrliche Heizlastberechnung, denn sie zeigt, welche Leistung wirklich gebraucht wird.</p>
     </article><footer>Impressum</footer></body></html>`,
  ],
  '/site.html': () => [
    'text/html',
    `<!doctype html><html><head><title>Seite</title>
     <link rel="alternate" type="application/rss+xml" title="Nachrichten" href="/news.xml"></head>
     <body>Hallo</body></html>`,
  ],
};

http
  .createServer((req, res) => {
    const route = routes[(req.url ?? '').split('?')[0]];
    if (!route) {
      res.writeHead(404).end('not found');
      return;
    }
    const [type, body] = route();
    res.writeHead(200, { 'Content-Type': `${type}; charset=utf-8` }).end(body);
  })
  .listen(PORT, '127.0.0.1', () => console.log(`Fixture-Server auf ${BASE}`));
