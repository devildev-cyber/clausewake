import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: 'e2e',
  fullyParallel: true,
  workers: Number(process.env.JOBS ?? 2),
  timeout: 30_000,
  reporter: 'list',
  use: {
    // The installed Google Chrome, unless BROWSER_CHANNEL names another one ("chromium" is the one that
    // Playwright installs) or BROWSER_PATH points to the program itself.
    ...(process.env.BROWSER_PATH
      ? { launchOptions: { executablePath: process.env.BROWSER_PATH } }
      : { channel: process.env.BROWSER_CHANNEL ?? 'chrome' }),
    viewport: { width: 1500, height: 900 },
  },
});
