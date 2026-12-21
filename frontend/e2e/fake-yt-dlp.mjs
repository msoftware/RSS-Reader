// Ersatz für yt-dlp in den E2E-Tests: schreibt Untertitel, außer bei Video-IDs, die mit „nosubs“ beginnen
import { writeFileSync } from 'node:fs';

const args = process.argv.slice(2);
if (args.includes('--version')) {
  console.log('2026.12.01');
  process.exit(0);
}
const template = args[args.indexOf('-o') + 1];
const id = new URL(args[args.length - 1]).searchParams.get('v') ?? '';
if (!id.startsWith('nosubs')) {
  const base = template.replace('%(id)s', id).replace('.%(ext)s', '');
  writeFileSync(
    `${base}.en-orig.vtt`,
    'WEBVTT\n\n00:00:00.000 --> 00:00:02.000\ntoday we test<00:00:01.000><c> a coffee machine</c>\n\n' +
      '00:00:02.000 --> 00:00:04.000\ntoday we test a coffee machine\nit is fast and quiet\n',
  );
}
