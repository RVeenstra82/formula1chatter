import { test, expect } from './fixtures/test';
import { testUser } from './fixtures/data';

/**
 * Layout regressions are invisible to assertions about text and roles: the copy
 * is all present and correct while sitting outside the box that should hold it.
 * These tests measure boxes instead.
 */

/** Widths where the stats page shows the tab row rather than the dropdown. */
const TAB_WIDTHS = [1280, 1536];
/** Widths too narrow for seven Dutch tab labels, where the dropdown takes over. */
const DROPDOWN_WIDTHS = [900, 1100];

/** Pins the interface language for a test. Runs after the fixture's own default. */
async function useLanguage(page: import('@playwright/test').Page, language: 'en' | 'nl') {
  await page.addInitScript((lang) => localStorage.setItem('language', lang), language);
}

test.describe('Stats tab row', () => {
  test.beforeEach(async ({ loginAs }) => {
    await loginAs(testUser);
  });

  for (const language of ['en', 'nl'] as const) {
    for (const width of TAB_WIDTHS) {
      test(`stays inside its card in ${language} at ${width}px`, async ({ page }) => {
        await useLanguage(page, language);
        await page.setViewportSize({ width, height: 900 });

        await page.goto('/stats');
        await page.waitForLoadState('networkidle');

        const card = page.getByTestId('stats-tabs');
        await expect(card).toBeVisible();

        // The card itself must never be wider than it renders: the tab row has
        // to wrap, scroll or shrink rather than spill past the border.
        const overflow = await card.evaluate((el) => el.scrollWidth - el.clientWidth);
        expect(overflow, 'tab row overflows its card').toBeLessThanOrEqual(1);
      });
    }
  }

  test('every tab is reachable where the row is shown', async ({ page }) => {
    await useLanguage(page, 'nl');
    await page.setViewportSize({ width: 1280, height: 900 });

    await page.goto('/stats');
    await page.waitForLoadState('networkidle');

    const lastTab = page.locator('nav[aria-label="Tabs"] button').last();
    await lastTab.click();
    await expect(lastTab).toHaveClass(/text-f1-red/);
  });

  for (const width of DROPDOWN_WIDTHS) {
    test(`falls back to the dropdown at ${width}px`, async ({ page }) => {
      await useLanguage(page, 'nl');
      await page.setViewportSize({ width, height: 900 });

      await page.goto('/stats');
      await page.waitForLoadState('networkidle');

      // Below the tab breakpoint the labels would be cut off, so the page must
      // offer the select instead of a half-visible row.
      await expect(page.locator('nav[aria-label="Tabs"]')).toBeHidden();
      await expect(page.getByTestId('stats-tabs').locator('select')).toBeVisible();
    });
  }
});

test.describe('No page scrolls sideways', () => {
  const pages = ['/', '/races', '/leaderboard', '/stats', '/profile'];
  const viewports = [
    { width: 390, height: 844, name: 'phone' },
    { width: 768, height: 1024, name: 'tablet' },
    { width: 1280, height: 900, name: 'desktop' },
  ];

  for (const viewport of viewports) {
    test(`on ${viewport.name}`, async ({ page, loginAs }) => {
      await loginAs(testUser);
      await useLanguage(page, 'nl');
      await page.setViewportSize({ width: viewport.width, height: viewport.height });

      for (const path of pages) {
        await page.goto(path);
        await page.waitForLoadState('networkidle');

        const overflow = await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth
        );
        expect(overflow, `${path} scrolls sideways`).toBeLessThanOrEqual(1);
      }
    });
  }
});
