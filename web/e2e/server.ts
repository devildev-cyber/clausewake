import { test as base, expect, type Page } from '@playwright/test';
import { spawn, type ChildProcess } from 'node:child_process';
import { join, resolve } from 'node:path';

const root = resolve(import.meta.dirname, '../..');
export const jar = resolve(
  process.env.CLAUSEWAKE_JAR ?? join(root, 'server/target/clausewake.jar'),
);
export const sample = (name: string) => join(root, 'samples/design-services', name);

function start(files: string[]): Promise<{ address: string; process: ChildProcess }> {
  const child = spawn('java', ['-jar', jar, 'serve', ...files], {
    stdio: ['ignore', 'pipe', 'inherit'],
  });
  return new Promise((done, failed) => {
    let text = '';
    child.stdout.on('data', (part: Buffer) => {
      text += part.toString();
      const address = /http:\/\/127\.0\.0\.1:\d+\/\?key=\w+/.exec(text)?.[0];
      if (address) done({ address, process: child });
    });
    child.on('exit', (code) => failed(new Error(`the server ended with status ${code}`)));
  });
}

/** Every test gets its own server, and fails on console errors and on requests to other places. */
export const test = base.extend<{ files: string[]; open: Page }>({
  files: [[], { option: true }],
  open: async ({ page, files }, use) => {
    const server = await start(files);
    const origin = new URL(server.address).origin;
    const problems: string[] = [];
    page.on('request', (r) => {
      if (!r.url().startsWith(origin)) problems.push(`request to ${r.url()}`);
    });
    page.on('pageerror', (e) => problems.push(String(e)));
    page.on('console', (m) => {
      // The browser logs refused uploads by itself.
      if (m.type() === 'error' && !m.text().includes('status of 422')) problems.push(m.text());
    });
    await page.goto(server.address);
    await use(page);
    const found = [...problems]; // Before the server stops and unfinished requests fail.
    await page.close();
    server.process.removeAllListeners('exit');
    server.process.kill('SIGTERM');
    await new Promise((done) => server.process.once('exit', done));
    expect(found).toEqual([]);
  },
});

export { expect };

export function screenshotFolder(): string {
  return process.env.SCREENSHOTS ?? join(root, 'web/test-results/screenshots');
}
