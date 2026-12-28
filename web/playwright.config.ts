import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: 'e2e',
  fullyParallel: true,
  workers: 2,
  timeout: 30_000,
  reporter: 'list',
  use: {
    // Uses the installed Google Chrome. Set BROWSER_CHANNEL=chromium for the one that Playwright installs.
    channel: process.env.BROWSER_CHANNEL ?? 'chrome',
    viewport: { width: 1500, height: 900 },
  },
});
