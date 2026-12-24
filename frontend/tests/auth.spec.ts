import { test, expect } from './fixtures/test';
import { leaderboard, statsOverview, testUser, upcomingRace } from './fixtures/data';

test.describe('Logged-out visitors', () => {
  test('home page offers a way to log in', async ({ page }) => {
    await page.goto('/');

    const loginButton = page
      .locator('nav')
      .getByRole('button')
      .filter({ hasText: /login|facebook/i });

    await expect(loginButton.first()).toBeVisible();
  });

  // These assert the gate by what it must do — offer a login and withhold the
  // data — rather than by its wording, which is free to change.
  test('leaderboard is gated and leaks no standings', async ({ page }) => {
    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');

    await expect(
      page
        .locator('main')
        .getByRole('button')
        .filter({ hasText: /login|facebook/i })
        .first()
    ).toBeVisible();

    // The gate is only worth anything if the data behind it stays hidden.
    for (const entry of leaderboard) {
      await expect(page.getByText(entry.userName)).toHaveCount(0);
    }
  });

  test('prediction page is gated', async ({ page }) => {
    await page.goto(`/races/${upcomingRace.id}/predict`);
    await page.waitForLoadState('networkidle');

    await expect(
      page
        .locator('main')
        .getByRole('button')
        .filter({ hasText: /login|facebook/i })
        .first()
    ).toBeVisible();
    // No prediction form may be reachable without an account.
    await expect(page.getByRole('button', { name: /save prediction/i })).toHaveCount(0);
  });

  test('stats are gated and leak no player data', async ({ page }) => {
    await page.goto('/stats');
    await page.waitForLoadState('networkidle');

    await expect(
      page
        .locator('main')
        .getByRole('button')
        .filter({ hasText: /login|facebook/i })
        .first()
    ).toBeVisible();
    await expect(page.getByText(String(statsOverview.totalPredictions))).toHaveCount(0);
  });

  test('public pages render their real content', async ({ page }) => {
    await page.goto('/races');
    await page.waitForLoadState('networkidle');
    await expect(page.getByText(upcomingRace.raceName).first()).toBeVisible();
  });
});

test.describe('Logged-in users', () => {
  test('leaderboard shows the standings', async ({ page, loginAs }) => {
    await loginAs(testUser);
    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');

    await expect(page.getByText('Login Required')).toHaveCount(0);
    await expect(page.getByText(leaderboard[0].userName).first()).toBeVisible();
    await expect(page.getByText(String(leaderboard[0].totalScore)).first()).toBeVisible();
  });

  test('logout clears the stored token and user', async ({ page, api, loginAs }) => {
    await loginAs(testUser);
    await api.stub('**/api/logout', {});
    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');

    expect(await page.evaluate(() => localStorage.getItem('authToken'))).not.toBeNull();

    await page
      .getByRole('button', { name: /logout|log out|uitloggen/i })
      .first()
      .click();

    // logout() does a hard window.location redirect, so wait for the new
    // document before touching localStorage or the context is torn down.
    await page.waitForURL('**/');
    await page.waitForLoadState('domcontentloaded');
    await expect(
      page
        .locator('nav')
        .getByRole('button')
        .filter({ hasText: /login|facebook/i })
        .first()
    ).toBeVisible();

    expect(await page.evaluate(() => localStorage.getItem('authToken'))).toBeNull();
    expect(await page.evaluate(() => localStorage.getItem('user'))).toBeNull();
  });
});

test.describe('OAuth callback handling', () => {
  test('consumes the token from the URL fragment and scrubs it', async ({ page, api }) => {
    await api.stub('**/api/auth/user', testUser);
    await api.stub('**/api/auth/status', { authenticated: true });

    const userParam = encodeURIComponent(JSON.stringify(testUser));
    await page.goto(`/#token=callback-token&user=${userParam}`);
    await page.waitForLoadState('networkidle');

    expect(await page.evaluate(() => localStorage.getItem('authToken'))).toBe('callback-token');

    // The token must not linger in the address bar.
    await expect(page).toHaveURL((url) => !url.hash.includes('token'));
  });

  test('still accepts a query-string callback during rollout', async ({ page, api }) => {
    await api.stub('**/api/auth/user', testUser);
    await api.stub('**/api/auth/status', { authenticated: true });

    const userParam = encodeURIComponent(JSON.stringify(testUser));
    await page.goto(`/?token=legacy-token&user=${userParam}`);
    await page.waitForLoadState('networkidle');

    expect(await page.evaluate(() => localStorage.getItem('authToken'))).toBe('legacy-token');
    await expect(page).toHaveURL((url) => !url.search.includes('token'));
  });

  test('a malformed user param does not log anyone in', async ({ page }) => {
    await page.goto('/?token=callback-token&user=not-json');
    await page.waitForLoadState('networkidle');

    // Parsing failed, so no session may be established from it.
    const stored = await page.evaluate(() => localStorage.getItem('user'));
    expect(stored).toBeNull();
  });
});
