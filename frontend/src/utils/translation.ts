/**
 * Übersetzungen (FA-K.12): erste Zeile Titel, danach HTML. Während des Streamings kommt das HTML
 * ungeprüft vom Modell, deshalb baut {@link safeHtml} es aus einer Allowlist neu auf. Der Server bereinigt
 * die fertige Übersetzung zusätzlich und setzt die Links ein.
 */

const ALLOWED = new Set([
  'p',
  'h1',
  'h2',
  'h3',
  'h4',
  'h5',
  'h6',
  'ul',
  'ol',
  'li',
  'dl',
  'dt',
  'dd',
  'table',
  'caption',
  'thead',
  'tbody',
  'tfoot',
  'tr',
  'th',
  'td',
  'blockquote',
  'pre',
  'code',
  'strong',
  'em',
  'b',
  'i',
  'u',
  's',
  'del',
  'ins',
  'mark',
  'sub',
  'sup',
  'small',
  'a',
  'br',
  'hr',
  'figcaption',
]);

/** Elemente, deren Inhalt auch nicht als Text erscheinen soll. */
const DROPPED = new Set([
  'script',
  'style',
  'template',
  'iframe',
  'object',
  'embed',
  'svg',
  'math',
  'noscript',
]);

const SAFE_URL = /^(https?:|mailto:)/i;
const SPAN = /^\d{1,3}$/;

function copyChildren(from: Node, to: Node) {
  for (const node of Array.from(from.childNodes)) {
    if (node.nodeType === Node.TEXT_NODE) {
      to.appendChild(document.createTextNode(node.textContent ?? ''));
      continue;
    }
    if (node.nodeType !== Node.ELEMENT_NODE) {
      continue;
    }
    const element = node as Element;
    const tag = element.tagName.toLowerCase();
    if (DROPPED.has(tag)) {
      continue;
    }
    if (!ALLOWED.has(tag)) {
      copyChildren(element, to);
      continue;
    }
    const clean = document.createElement(tag);
    if (tag === 'a') {
      const href = element.getAttribute('href') ?? '';
      if (SAFE_URL.test(href)) {
        clean.setAttribute('href', href);
        clean.setAttribute('target', '_blank');
        clean.setAttribute('rel', 'noopener noreferrer');
      }
    } else if (tag === 'td' || tag === 'th') {
      for (const name of ['colspan', 'rowspan']) {
        const value = element.getAttribute(name) ?? '';
        if (SPAN.test(value)) {
          clean.setAttribute(name, value);
        }
      }
    }
    copyChildren(element, clean);
    to.appendChild(clean);
  }
}

/** HTML nur aus erlaubten Tags und Attributen, ohne Ereignisse, Bilder oder Skripte. */
export function safeHtml(html: string): string {
  // DOMParser führt nichts aus und lädt nichts; übernommen werden nur neu erzeugte Knoten.
  const parsed = new DOMParser().parseFromString(`<body>${html}</body>`, 'text/html');
  const out = document.createElement('div');
  copyChildren(parsed.body, out);
  return out.innerHTML;
}

export interface TranslatedText {
  title: string;
  /** Bereinigtes HTML; leer, wenn die Übersetzung reiner Text ist */
  html: string;
  /** Absätze, wenn die Übersetzung kein HTML enthält (ältere Übersetzungen) */
  paragraphs: string[];
}

/** Zerlegt die Übersetzung in Titel und Text. */
export function splitTranslation(text: string): TranslatedText {
  const [first = '', ...rest] = text.split('\n');
  const body = rest.join('\n');
  if (/<[a-z][^>]*>/i.test(body)) {
    return { title: first.trim(), html: safeHtml(body.trim()), paragraphs: [] };
  }
  return {
    title: first.trim(),
    html: '',
    paragraphs: body
      .split(/\n\s*\n/)
      .map((p) => p.trim())
      .filter((p) => p.length > 0),
  };
}
