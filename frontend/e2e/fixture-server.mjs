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

/** Zeitpunkt vor einigen Stunden, damit Digest „seit gestern“ die Artikel findet */
const hoursAgo = (h) => new Date(Date.now() - h * 3_600_000).toISOString();

/** Feed mit festen Einträgen: [Titel, Text, ISO-Datum] */
function fixedRss(title, slug, entries) {
  const items = entries
    .map(
      ([headline, text, date], i) => `<item>
      <title>${headline}</title>
      <link>${BASE}/${slug}/${i + 1}</link>
      <guid>${BASE}/${slug}/${i + 1}</guid>
      <pubDate>${new Date(date).toUTCString()}</pubDate>
      <description><![CDATA[<p>${text}</p>]]></description>
    </item>`,
    )
    .join('\n');
  return `<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0"><channel><title>${title}</title><link>${BASE}/${slug}</link>
  <description>Testfeed ${title}</description>${items}</channel></rss>`;
}

/** Ein Feed wie von YouTube: Atom mit media:group, ohne content */
function youtubeFeed(entries) {
  const items = entries
    .map(
      ([id, title, description, date]) => ` <entry>
  <id>yt:video:${id}</id>
  <title>${title}</title>
  <link rel="alternate" href="https://www.youtube.com/watch?v=${id}"/>
  <author><name>Kaffee-Kanal</name></author>
  <published>${date}</published>
  <updated>${date}</updated>
  <media:group>
   <media:title>${title}</media:title>
   <media:thumbnail url="${BASE}/thumbs/${id}.jpg" width="480" height="360"/>
   <media:description>${description}</media:description>
  </media:group>
 </entry>`,
    )
    .join('\n');
  return `<?xml version="1.0" encoding="UTF-8"?>
<feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/" xmlns="http://www.w3.org/2005/Atom">
 <title>Kaffee-Kanal</title>
 <link rel="alternate" href="https://www.youtube.com/channel/UCaaaaaaaaaaaaaaaaaaaaaa"/>
${items}
</feed>`;
}

// --- Simulierter OpenAI-kompatibler Endpunkt für die KI-Tests (Abschnitt 9) ---
const DIMENSIONS = 1024;
const aiStats = { chat: 0, embeddings: 0 };

function hash(text) {
  let h = 0;
  for (const c of text) h = (h * 31 + c.codePointAt(0)) | 0;
  return Math.abs(h);
}

/** Texte zum selben Thema bekommen fast denselben Vektor. */
function vectorFor(text) {
  const v = new Array(DIMENSIONS).fill(0);
  const h = hash(text);
  const lower = text.toLowerCase();
  if (lower.includes('vulkan') || lower.includes('feuerberg')) {
    v[0] = 1;
    v[10 + (h % 50)] += 0.1;
  } else {
    v[100 + (h % 800)] = 1;
  }
  return v;
}

function aiResponse(path, body, res) {
  if (path === '/v1/models') {
    return json(res, { data: [{ id: 'test/chat' }, { id: 'test/embed' }] });
  }
  if (path === '/v1/_stats') {
    return json(res, aiStats);
  }
  if (path === '/v1/embeddings') {
    aiStats.embeddings++;
    const input = body.input ?? [];
    return json(res, {
      data: input.map((text, index) => ({ index, embedding: vectorFor(text) })),
      usage: { prompt_tokens: input.length * 10 },
    });
  }
  if (path === '/v1/chat/completions') {
    aiStats.chat++;
    const prompt = body.messages?.[1]?.content ?? '';
    if (body.response_format?.type === 'json_object') {
      // KI-Bedingung (FA-E.2.8): getroffen sind Artikel mit „Anzeige“ im Titel
      const content = prompt.startsWith('Schätze ein')
        ? JSON.stringify({
            probability: 72,
            summary: 'Glatter Aufbau mit wenig konkreten Details.',
            aiSignals: ['gleichförmige Sätze'],
            humanSignals: ['konkrete Messwerte'],
          })
        : prompt.includes('<condition>')
          ? filterFor(prompt)
          : digestFor(body);
      return json(res, { choices: [{ message: { content } }] });
    }
    if (!body.stream) {
      // Video-Zusammenfassung aus dem Transkript
      const content = prompt.startsWith('Fasse das folgende Video')
        ? '- Eine Kaffeemaschine im Test\n- Sie ist schnell und **leise**'
        : 'OK';
      return json(res, {
        choices: [{ message: { content } }],
        usage: { prompt_tokens: 5, completion_tokens: 1 },
      });
    }
    res.writeHead(200, { 'Content-Type': 'text/event-stream' });
    let parts = ['- Kernpunkt eins aus dem Artikel\n', '- Kernpunkt zwei mit **Fettdruck**'];
    if (prompt.startsWith('Übersetze')) {
      parts = [
        'Neue Kaffeemaschine im Test\n\n',
        '<p>Die Maschine kocht schnell und leise.</p><table><tr><td>Lautstärke</td>',
        '<td>leise</td></tr></table><ul><li>Schnell</li><li>Leise</li></ul><p><a href="#9">Test</a></p>',
      ];
    } else if (prompt.includes('Frage: ')) {
      parts = ['Auf Island ist ein Vulkan ausgebrochen [1]. ', 'Der Flughafen ist gesperrt [1].'];
    }
    let i = 0;
    const timer = setInterval(() => {
      if (i < parts.length) {
        res.write(`data: ${JSON.stringify({ choices: [{ delta: { content: parts[i++] } }] })}\n\n`);
      } else {
        clearInterval(timer);
        res.end('data: [DONE]\n\n');
      }
    }, 150);
    return undefined;
  }
  res.writeHead(404).end('not found');
  return undefined;
}

/** Antwort auf eine KI-Bedingung: Nummern der Artikel, deren Titel „Anzeige“ enthält. */
function filterFor(prompt) {
  const matches = [...prompt.matchAll(/<article nr="(\d+)">\nTitel: ([^\n]*)/g)]
    .filter((m) => m[2].includes('Anzeige'))
    .map((m) => Number(m[1]));
  return JSON.stringify({ matches });
}

/** Digest aus den Gruppen im Prompt: die erste Gruppe als eigenes Thema, der Rest gesammelt. */
function digestFor(body) {
  const prompt = body.messages?.[1]?.content ?? '';
  const groups = prompt
    .split('</group>')
    .map((g) => [...g.matchAll(/<article id="(\d+)">\nTitel: ([^\n]*)/g)]);
  const topics = groups
    .filter((g) => g.length > 0)
    .map((g, i) => ({
      title: i === 0 ? g[0][2] : `Thema ${i + 1}`,
      text: `${g.length} Artikel zu diesem Thema. Zusammengefasst vom Test-Endpunkt.`,
      articleIds: g.map((m) => Number(m[1])),
    }));
  return JSON.stringify({ topics: topics.slice(0, 4) });
}

function json(res, data) {
  res.writeHead(200, { 'Content-Type': 'application/json' }).end(JSON.stringify(data));
}

const routes = {
  '/agentur.xml': () => [
    'application/rss+xml',
    fixedRss('Agentur', 'agentur', [
      [
        'Vulkanausbruch auf Island',
        'Lava fließt ins Meer, der Flughafen ist gesperrt.',
        hoursAgo(6),
      ],
      [
        'Kernel 7.0 veröffentlicht',
        'Neue Treiber für Grafikkarten und schnellere Dateisysteme.',
        hoursAgo(1),
      ],
    ]),
  ],
  '/zeitung.xml': () => [
    'application/rss+xml',
    fixedRss('Zeitung', 'zeitung', [
      ['Island: Vulkan bricht aus', 'Die Lava erreicht das Meer.', hoursAgo(4)],
    ]),
  ],
  '/blog.xml': () => [
    'application/rss+xml',
    fixedRss('Reiseblog', 'blog', [
      ['Vulkan auf Island ausgebrochen', 'Lava im Meer, Flüge fallen aus.', hoursAgo(2)],
    ]),
  ],
  '/tech.xml': () => [
    'application/rss+xml',
    rss('Technik-Blog', 'tech', 30, (n) =>
      n === 7 ? 'Ein Quantencomputer rechnet schneller.' : '',
    ),
  ],
  '/news.xml': () => ['application/rss+xml', rss('Nachrichten', 'news', 5)],
  '/english.xml': () => [
    'application/rss+xml',
    fixedRss('Coffee Weekly', 'english', [
      [
        'New coffee machine tested',
        'We have tested the new coffee machine for two weeks, and it is one of the best that we have used. ' +
          'The machine is fast and quiet, and the coffee it makes is very good. It is also easy to clean, ' +
          'which is something that many of our readers have asked about. The water tank holds almost two ' +
          'litres, so you do not have to refill it every morning, and the milk system can be taken apart in ' +
          'a few seconds. We also liked the small display, which shows the temperature and the grind size ' +
          'without any menus. The price is high, but the build quality justifies it in our opinion.',
        hoursAgo(3),
      ],
      ['Anzeige: Kaffee im Abo', 'Jetzt bestellen und sparen.', hoursAgo(5)],
    ]),
  ],
  '/youtube.xml': () => [
    'application/atom+xml',
    youtubeFeed([
      [
        'coffee00001',
        'Kaffeemaschine im Test',
        'Jetzt abonnieren! Links zu Sponsoren.',
        hoursAgo(1),
      ],
      ['nosubs00001', 'Livestream ohne Untertitel', 'Live dabei sein.', hoursAgo(2)],
    ]),
  ],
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
    const path = (req.url ?? '').split('?')[0];
    if (path.startsWith('/v1/')) {
      let raw = '';
      req.on('data', (chunk) => (raw += chunk));
      req.on('end', () => aiResponse(path, raw ? JSON.parse(raw) : {}, res));
      return;
    }
    const route = routes[path];
    if (!route) {
      res.writeHead(404).end('not found');
      return;
    }
    const [type, body] = route();
    res.writeHead(200, { 'Content-Type': `${type}; charset=utf-8` }).end(body);
  })
  .listen(PORT, '127.0.0.1', () => console.log(`Fixture-Server auf ${BASE}`));
