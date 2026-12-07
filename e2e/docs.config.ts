import { defineConfig, devices } from '@playwright/test';

/** Screenshots of the manual (docs/manuel): `npx playwright test -c docs.config.ts` against a started stack. */
export default defineConfig({
  testDir: './docs',
  timeout: 600_000,
  workers: 1,
  reporter: [['list']],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:8081',
    locale: 'fr-FR',
    timezoneId: 'Africa/Algiers',
    trace: 'off',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
});
