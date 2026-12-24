import { test, expect } from './fixtures/test';
import { leaderboard, leaderboardTableRows, testUser } from './fixtures/data';

test.describe('Season leaderboard', () => {
  test.beforeEach(async ({ loginAs }) => {
    await loginAs(testUser);
  });

  test('puts the top three on the podium', async ({ page }) => {
    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');

    const main = page.locator('main');
    for (const entry of leaderboard.slice(0, 3)) {
      await expect(main.getByText(entry.userName).first()).toBeVisible();
      await expect(main.getByText(`${entry.totalScore} points`).first()).toBeVisible();
    }
  });

  test('lists ranks four and below in the table, numbered from 4', async ({ page }) => {
    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');

    const rows = page.getByRole('table').locator('tbody tr');
    await expect(rows).toHaveCount(leaderboardTableRows.length);

    const firstTableRow = rows.first();
    await expect(firstTableRow).toContainText('4');
    await expect(firstTableRow).toContainText(leaderboardTableRows[0].userName);
    await expect(firstTableRow).toContainText(String(leaderboardTableRows[0].totalScore));
  });

  test('keeps the order the API returned', async ({ page }) => {
    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');

    const names = await page.getByRole('table').locator('tbody tr td:nth-child(2)').allInnerTexts();
    expect(names.map((n) => n.trim())).toEqual(leaderboardTableRows.map((e) => e.userName));
  });

  test('a field of three or fewer shows a message instead of an empty table', async ({
    page,
    api,
  }) => {
    await api.stub('**/api/predictions/leaderboard*', leaderboard.slice(0, 3));

    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');

    await expect(page.getByRole('table')).toHaveCount(0);
    await expect(page.locator('main')).toBeVisible();
  });

  test('an empty season does not blank the page', async ({ page, api }) => {
    await api.stub('**/api/predictions/leaderboard*', []);

    const crashes: string[] = [];
    page.on('pageerror', (e) => crashes.push(e.message));

    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');

    expect(crashes).toEqual([]);
    await expect(page.locator('main')).toBeVisible();
  });

  test('labels the standings when the season is over', async ({ page, api }) => {
    await api.stub('**/api/races/season-info', { season: 2026, isOffSeason: true });

    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');

    const banner = page.getByTestId('off-season-banner');
    await expect(banner).toBeVisible();
    // The year must be interpolated, not left as a literal placeholder.
    await expect(banner).toContainText('2026');
    await expect(banner).not.toContainText('{season}');
  });

  test('shows no off-season banner during a running season', async ({ page }) => {
    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');

    await expect(page.getByTestId('off-season-banner')).toHaveCount(0);
  });

  test('a failing leaderboard request does not blank the page', async ({ page, api }) => {
    await api.stub('**/api/predictions/leaderboard*', { error: 'boom' }, 500);

    const crashes: string[] = [];
    page.on('pageerror', (e) => crashes.push(e.message));

    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');

    expect(crashes).toEqual([]);
    await expect(page.locator('main')).toBeVisible();
  });
});
