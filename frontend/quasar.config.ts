// Konfiguration der Quasar CLI (@quasar/app-vite v3)
// https://v2.quasar.dev/quasar-cli-vite/quasar-config-file

import { defineConfig } from '#q-app';

export default defineConfig(() => {
  return {
    boot: [],

    css: ['app.scss'],

    extras: ['roboto-font', 'material-icons'],

    build: {
      target: {
        browser: 'baseline-widely-available',
      },

      typescript: {
        strict: true,
        vueShim: true,
      },

      // History-Modus, damit jede Ansicht eine eigene URL hat (FA-3.3)
      vueRouterMode: 'history',

      vitePlugins: [
        [
          'vite-plugin-checker',
          {
            vueTsc: true,
            eslint: {
              lintCommand: 'eslint -c ./eslint.config.js "./src*/**/*.{ts,js,mjs,cjs,vue}"',
              useFlatConfig: true,
            },
          },
          { server: false },
        ],
      ],
    },

    devServer: {
      port: 9000,
      open: false,
      // Entwicklung: /api an Spring Boot auf Port 8080 weiterleiten
      proxy: {
        '/api': {
          // Backend-Adresse, z. B. API_TARGET=http://127.0.0.1:9090 npm run dev
          target: process.env.API_TARGET ?? 'http://localhost:8080',
          changeOrigin: true,
        },
      },
    },

    framework: {
      config: {
        notify: { position: 'bottom', timeout: 3000 },
      },
      lang: 'de-DE',
      iconSet: 'material-icons',
      plugins: ['Notify', 'Dialog', 'Dark', 'Loading'],
    },

    animations: [],
  };
});
