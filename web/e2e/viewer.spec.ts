import type { Page } from '@playwright/test';
import { join } from 'node:path';
import { expect, sample, screenshotFolder, test } from './server';

const shots = screenshotFolder();

function side(page: Page, name: 'Old' | 'New') {
  return page.getByRole('region', { name: `${name} version` });
}

/** The highlight is inside the visible part of its document, on a page whose picture has arrived. */
async function expectVisible(page: Page, name: 'Old' | 'New', pageNumber: number) {
  const region = side(page, name);
  const sheet = region.locator(`[data-page="${pageNumber}"]`);
  await expect(sheet.locator('.words').first()).toBeInViewport();
  await expect
    .poll(() => sheet.locator('img').evaluate((img: HTMLImageElement) => img.naturalWidth))
    .toBeGreaterThan(500);
}

/** Scrolling has ended and every page picture that can be seen has arrived. */
async function settled(page: Page) {
  await page.waitForTimeout(600);
  await expect
    .poll(() =>
      page.locator('.page img').evaluateAll((all) =>
        (all as HTMLImageElement[]).every((img) => {
          const { top, bottom } = img.getBoundingClientRect();
          return bottom < 0 || top > innerHeight || (img.complete && img.naturalWidth > 0);
        }),
      ),
    )
    .toBe(true);
}

test.describe('with the sample contract', () => {
  test.use({ files: [sample('agreed.pdf'), sample('final.pdf')] });

  test('the wrong reference comes first and is shown in both files', async ({ open: page }) => {
    const first = page.locator('.findings > li').first();
    await expect(first).toContainText(
      '4.2 still says "clause 5.1", but that is a different clause now',
    );
    await expect(first).toContainText('The new 5.1 was inserted before it.');
    await expectVisible(page, 'Old', 1);
    await expectVisible(page, 'New', 2);
    await settled(page);
    await page.screenshot({ path: join(shots, 'reference.png') });

    // Each version of the clause can be opened from the explanation.
    const highlight = side(page, 'New').locator('.words');
    const before = (await highlight.getAttribute('style'))!;
    await first.getByRole('button', { name: /5\.1 The Supplier will return/ }).click();
    await expect(highlight).not.toHaveAttribute('style', before);
    await expect(highlight).toBeInViewport();
  });

  test('an effect shows the path from the changed definition', async ({ open: page }) => {
    await page.getByRole('button', { name: /The meaning of "Fees" changed/ }).click();
    const effects = page.getByRole('region', { name: 'Effects through Fees' });
    await expect(effects.getByRole('heading')).toHaveText('Affects 6 other clauses through “Fees”');
    await effects.getByRole('button', { name: /^3\.2 Interest/ }).click();
    const path = effects.getByRole('list', { name: 'Path' });
    await expect(path.getByRole('listitem')).toHaveText([
      '“Fees” is defined in 1.4, and that changed',
      '“Late Amount” is defined in 1.5 and uses “Fees”',
      '3.2 uses “Late Amount”',
    ]);
    await expect(side(page, 'New').locator('.words.effect').first()).toBeInViewport();
    await settled(page);
    await page.screenshot({ path: join(shots, 'effect.png') });
    await path.getByRole('button', { name: '“Late Amount”' }).click();
    await expect(side(page, 'New').locator('.words.attention').first()).toBeInViewport();
    await page.getByRole('button', { name: 'Back to the change itself' }).click();
    await expect(side(page, 'New').locator('.words.added').first()).toBeInViewport();
  });

  test('highlights lie on the words of the report', async ({ open: page }) => {
    const report = await page.evaluate(async () => (await fetch('/api/comparison')).json());
    const finding = report.findings.find((f: { title: string }) => f.title === '4.3 was reworded');
    await page.getByRole('button', { name: /4\.3 was reworded/ }).click();
    const box = finding.now.highlights[0];
    const size = report.now.pages[box.page - 1];
    const sheet = side(page, 'New').locator(`[data-page="${box.page}"]`);
    const word = sheet.locator('.words').first();
    await expect(word).toBeInViewport();
    await settled(page);
    const outer = (await sheet.boundingBox())!;
    const inner = (await word.boundingBox())!;
    const scale = outer.width / size.width;
    expect(
      Math.abs(inner.x + inner.width / 2 - outer.x - (box.x + box.width / 2) * scale),
    ).toBeLessThan(1);
    expect(
      Math.abs(inner.y + inner.height / 2 - outer.y - (box.y + box.height / 2) * scale),
    ).toBeLessThan(1);
  });

  test('findings can be filtered and visited with the keyboard', async ({ open: page }) => {
    await expect(page.locator('.findings > li')).toHaveCount(6);
    await page.keyboard.press('j');
    await expect(page.locator('.findings > li.open')).toContainText(
      'The meaning of "Fees" changed',
    );
    await page.keyboard.press('k');
    await expect(page.locator('.findings > li.open')).toContainText('4.2 still says');
    await page.getByRole('button', { name: 'Removed 1' }).click();
    await expect(page.locator('.findings > li')).toHaveCount(1);
    await page.getByRole('button', { name: /2\.4 was removed/ }).click();
    await expect(side(page, 'Old').locator('.words.removed').first()).toBeInViewport();
    await expect(side(page, 'New')).toContainText('nothing to show for this finding');
  });

  test('what was not compared is listed', async ({ open: page }) => {
    await page.getByText(/pieces of text in the old version not compared/).click();
    await expect(
      page.getByText(/Page 1, repeated at the edge of the pages: “Page 1”/),
    ).toBeVisible();
  });
});

test('files are chosen, checked and compared', async ({ open: page }) => {
  await expect(page.getByRole('button', { name: 'Compare' })).toBeDisabled();
  await page.getByLabel('Old version').setInputFiles(sample('agreed.pdf'));
  await page.getByLabel('New version').setInputFiles({
    name: 'notes.pdf',
    mimeType: 'application/pdf',
    buffer: Buffer.from('these are only notes'),
  });
  await page.screenshot({ path: join(shots, 'start.png') });
  await page.getByRole('button', { name: 'Compare' }).click();
  await expect(page.getByRole('alert')).toContainText('notes.pdf could not be opened as a PDF');

  await page.getByLabel('New version').setInputFiles(sample('agreed.pdf'));
  await page.getByRole('button', { name: 'Compare' }).click();
  await expect(page.getByText('The two files say the same.')).toBeVisible();

  await page.getByRole('button', { name: 'Compare other files' }).click();
  await page.getByLabel('Old version').setInputFiles(sample('agreed.pdf'));
  await page.getByLabel('New version').setInputFiles(sample('final.pdf'));
  await page.getByRole('button', { name: 'Compare', exact: true }).click();
  await expect(page.locator('.findings > li')).toHaveCount(6);

  // A reload keeps the result.
  await page.reload();
  await expect(page.locator('.findings > li')).toHaveCount(6);
});
