/**
 * Zerlegt Text für die Web Speech API in Stücke von höchstens maxChars Zeichen, an Satzgrenzen
 * (FA-K.13). Lange Äußerungen brechen in manchen Browsern nach einigen Sekunden ab.
 */
export function speechChunks(text: string, maxChars = 220): string[] {
  const sentences = text
    .split(/\n+|(?<=[.!?…])\s+/)
    .map((s) => s.replace(/\s+/g, ' ').trim())
    .filter((s) => s.length > 0);
  const chunks: string[] = [];
  let current = '';
  const push = () => {
    if (current) {
      chunks.push(current);
      current = '';
    }
  };
  for (const sentence of sentences) {
    if (sentence.length > maxChars) {
      push();
      // Sehr lange Sätze an Kommas oder Leerzeichen teilen
      let rest = sentence;
      while (rest.length > maxChars) {
        const window = rest.slice(0, maxChars);
        const cut = Math.max(window.lastIndexOf(', '), window.lastIndexOf(' '));
        const at = cut > maxChars / 2 ? cut + 1 : maxChars;
        chunks.push(rest.slice(0, at).trim());
        rest = rest.slice(at).trim();
      }
      current = rest;
    } else if (current && current.length + 1 + sentence.length > maxChars) {
      push();
      current = sentence;
    } else {
      current = current ? `${current} ${sentence}` : sentence;
    }
  }
  push();
  return chunks;
}

/** Klartext aus bereinigtem Artikel-HTML, Absätze als Zeilenumbrüche. */
export function htmlToSpeechText(html: string): string {
  const doc = new DOMParser().parseFromString(html, 'text/html');
  doc.querySelectorAll('script, style, pre').forEach((el) => el.remove());
  doc.querySelectorAll('p, div, li, h1, h2, h3, h4, h5, h6, blockquote, br').forEach((el) => {
    el.append('\n');
  });
  return doc.body.textContent ?? '';
}
