// Startet das gebaute JAR mit leerem Datenordner für die E2E-Tests (vorher: ./mvnw package)
import { spawn } from 'node:child_process';
import { existsSync, rmSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const here = path.dirname(fileURLToPath(import.meta.url));
const jar = path.resolve(here, '../../target/rss-reader.jar');
const dataDir = path.resolve(here, '.data');
const port = process.env.E2E_PORT ?? '18080';

if (!existsSync(jar)) {
  console.error(`${jar} fehlt. Bitte zuerst im Projektordner "./mvnw package" ausführen.`);
  process.exit(1);
}
rmSync(dataDir, { recursive: true, force: true });

const child = spawn(
  'java',
  [
    '-jar',
    jar,
    `--server.port=${port}`,
    `--reader.data-dir=${dataDir}`,
    '--reader.fetch.scheduler-enabled=false',
    // Embeddings für die KI-Tests schnell berechnen (Abschnitt 9)
    '--reader.ai.initial-delay=1s',
    '--reader.ai.embedding-interval=2s',
    // YouTube-Transkripte kommen von einem Ersatz für yt-dlp
    `--reader.video.yt-dlp-command=node,${path.resolve(here, 'fake-yt-dlp.mjs')}`,
    '--reader.video.initial-delay=1s',
    '--reader.video.interval=2s',
  ],
  { stdio: 'inherit' },
);
const stop = () => child.kill();
process.on('SIGINT', stop);
process.on('SIGTERM', stop);
process.on('exit', stop);
child.on('exit', (code) => process.exit(code ?? 0));
