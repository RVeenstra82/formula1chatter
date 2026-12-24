import { test, expect } from './fixtures/test';
import { leaderboard, testUser } from './fixtures/data';

test.describe('Dashboard home page', () => {
  test.describe('logged in', () => {
    test.beforeEach(async ({ loginAs }) => {
      await loginAs(testUser);
    });

    test('shows the standings first, with your own row marked', async ({ page }) => {
      await page.goto('/');
      await page.waitForLoadState('networkidle');

      const standings = page.getByRole('table');
      await expect(standings).toBeVisible();

      for (const entry of leaderboard) {
        await expect(standings).toContainText(entry.userName);
        await expect(standings).toContainText(String(entry.totalScore));
      }

      // Your own row carries a "you" marker so you can find yourself at a glance.
      const yourRow = standings.locator('tr', { hasText: testUser.name });
      await expect(yourRow).toContainText('You');
    });

    test('summarises your position, points and gap to the leader', async ({ page }) => {
      await page.goto('/');
      await page.waitForLoadState('networkidle');

      const main = page.locator('main');
      // testUser leads the fixture leaderboard with 42 points.
      await expect(main.getByText('P1', { exact: false }).first()).toBeVisible();
      await expect(main.getByText('42').first()).toBeVisible();
    });

    test('shows the next race country as a flag image, not a text glyph', async ({ page }) => {
      await page.goto('/');
      await page.waitForLoadState('networkidle');

      // upcomingRace is in Australia; the flag must be a real SVG with an
      // accessible name, since nothing else on the panel names the country.
      const flag = page.getByRole('img', { name: 'Australia' }).first();
      await expect(flag).toBeVisible();
      expect(await flag.evaluate((el) => el.tagName.toLowerCase())).toBe('svg');

      const box = await flag.boundingBox();
      expect(box?.width ?? 0).toBeGreaterThan(8);
    });

    test('labels the standings when the season is over', async ({ page, api }) => {
      await api.stub('**/api/races/season-info', { season: 2026, isOffSeason: true });

      await page.goto('/');
      await page.waitForLoadState('networkidle');

      const banner = page.getByTestId('off-season-banner');
      await expect(banner).toBeVisible();
      await expect(banner).toContainText('2026');
      await expect(banner).not.toContainText('{season}');
    });

    test('shows no off-season banner during a running season', async ({ page }) => {
      await page.goto('/');
      await page.waitForLoadState('networkidle');

      await expect(page.getByTestId('off-season-banner')).toHaveCount(0);
    });

    test('a failing leaderboard request does not blank the page', async ({ page, api }) => {
      await api.stub('**/api/predictions/leaderboard*', { error: 'boom' }, 500);

      const crashes: string[] = [];
      page.on('pageerror', (e) => crashes.push(e.message));

      await page.goto('/');
      await page.waitForLoadState('networkidle');

      expect(crashes).toEqual([]);
      await expect(page.locator('main')).toBeVisible();
    });
  });

  test.describe('logged out', () => {
    test('never shows participant names', async ({ page, api }) => {
      await page.goto('/');
      await page.waitForLoadState('networkidle');

      for (const entry of leaderboard) {
        await expect(page.locator('main')).not.toContainText(entry.userName);
      }
      // The standings must not even be requested before login.
      expect(api.callsTo('/predictions/leaderboard')).toHaveLength(0);
    });
  });
});
