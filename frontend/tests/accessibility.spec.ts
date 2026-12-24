import { test, expect } from './fixtures/test';
import { completedRace, fullPrediction, testUser, upcomingRace } from './fixtures/data';

/**
 * Real accessibility assertions. The previous version of this file checked
 * only that <main> was visible, which told us nothing about labels, alt text
 * or keyboard access.
 */
test.describe('Accessibility', () => {
  test('every page has exactly one h1', async ({ page }) => {
    for (const path of ['/races', '/privacy-policy', '/data-deletion']) {
      await page.goto(path);
      await page.waitForLoadState('networkidle');
      await expect(page.locator('h1'), `h1 count on ${path}`).toHaveCount(1);
    }
  });

  test('landmarks are present and unique', async ({ page }) => {
    await page.goto('/');
    await page.waitForLoadState('networkidle');

    await expect(page.locator('nav')).toHaveCount(1);
    await expect(page.locator('main')).toHaveCount(1);
    await expect(page.locator('footer')).toHaveCount(1);
  });

  test('every button exposes an accessible name', async ({ page }) => {
    await page.goto('/');
    await page.waitForLoadState('networkidle');

    const buttons = page.getByRole('button');
    const count = await buttons.count();
    expect(count).toBeGreaterThan(0);

    for (let i = 0; i < count; i++) {
      const button = buttons.nth(i);
      const name = (await button.getAttribute('aria-label')) ?? (await button.innerText()).trim();
      expect(name, `button #${i} has no accessible name`).not.toBe('');
    }
  });

  test('every link exposes an accessible name', async ({ page }) => {
    await page.goto('/races');
    await page.waitForLoadState('networkidle');

    const links = page.getByRole('link');
    const count = await links.count();

    for (let i = 0; i < count; i++) {
      const link = links.nth(i);
      const name = (await link.getAttribute('aria-label')) ?? (await link.innerText()).trim();
      expect(name, `link #${i} has no accessible name`).not.toBe('');
    }
  });

  test('prediction form controls are all labelled', async ({ page, api, loginAs }) => {
    await loginAs(testUser);
    await api.stub(`**/api/predictions/user/*/race/${upcomingRace.id}`, fullPrediction);

    await page.goto(`/races/${upcomingRace.id}/predict`);
    await page.waitForLoadState('networkidle');

    // Hidden inputs (react-select's internal value carrier) are not exposed to
    // assistive technology, so they need no label.
    const inputs = page.locator(
      'main input:not([type="hidden"]):not([aria-hidden="true"]), main select, main textarea'
    );
    const count = await inputs.count();
    expect(count, 'prediction page rendered no form controls').toBeGreaterThan(0);

    for (let i = 0; i < count; i++) {
      const input = inputs.nth(i);
      const id = await input.getAttribute('id');
      const ariaLabel = await input.getAttribute('aria-label');
      const ariaLabelledBy = await input.getAttribute('aria-labelledby');

      const hasLabelElement = id ? (await page.locator(`label[for="${id}"]`).count()) > 0 : false;

      expect(
        hasLabelElement || !!ariaLabel || !!ariaLabelledBy,
        `form control #${i} (id=${id}) has no label, aria-label or aria-labelledby`
      ).toBe(true);
    }
  });

  test('result avatars carry alt text', async ({ page, loginAs }) => {
    await loginAs(testUser);
    await page.goto(`/races/${completedRace.id}/results`);
    await page.waitForLoadState('networkidle');

    const images = page.locator('main img');
    const count = await images.count();

    for (let i = 0; i < count; i++) {
      const alt = await images.nth(i).getAttribute('alt');
      expect(alt, `image #${i} is missing an alt attribute`).not.toBeNull();
    }
  });

  test('the language switcher reports its pressed state', async ({ page }) => {
    await page.goto('/');
    await page.waitForLoadState('networkidle');

    const nlButton = page
      .locator('nav')
      .getByRole('button', { name: /Nederlands/i })
      .first();
    await expect(nlButton).toHaveAttribute('aria-pressed', 'false');

    await nlButton.click();
    await expect(nlButton).toHaveAttribute('aria-pressed', 'true');
  });

  test('keyboard focus reaches the navigation', async ({ page, browserName }) => {
    // Headless WebKit does not move focus on Tab at all — probing six presses
    // in a row leaves document.activeElement on <body>. Safari gates tabbing
    // to anything but form controls behind the "Full Keyboard Access" setting,
    // which Playwright cannot switch on, so on WebKit this asserts the
    // browser's preferences rather than our markup. CI runs chromium.
    test.skip(browserName === 'webkit', 'WebKit needs Full Keyboard Access for Tab navigation');

    await page.goto('/');
    await page.waitForLoadState('networkidle');

    await page.keyboard.press('Tab');
    const focused = await page.evaluate(() => {
      const el = document.activeElement;
      return el ? { tag: el.tagName, text: (el as HTMLElement).innerText?.trim() } : null;
    });

    expect(focused).not.toBeNull();
    expect(['A', 'BUTTON']).toContain(focused!.tag);
  });
});
