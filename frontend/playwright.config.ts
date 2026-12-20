import { defineConfig, devices } from '@playwright/test';

// E2E-Tests gegen das gebaute JAR (vorher im Projektordner: ./mvnw package)
const PORT = 18080;

export default defineConfig({
  testDir: './e2e',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  timeout: 30_000,
  reporter: [['list']],
  use: {
    baseURL: `http://127.0.0.1:${PORT}`,
    locale: 'de-DE',
    viewport: { width: 1280, height: 800 },
    trace: 'retain-on-failure',
    testIdAttribute: 'data-test',
  },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'], viewport: { width: 1280, height: 800 } },
    },
  ],
  webServer: [
    {
      command: 'node e2e/fixture-server.mjs',
      url: 'http://127.0.0.1:18181/tech.xml',
      reuseExistingServer: false,
    },
    {
      command: 'node e2e/start-backend.mjs',
      url: `http://127.0.0.1:${PORT}/api/settings`,
      reuseExistingServer: false,
      timeout: 90_000,
    },
  ],
});
