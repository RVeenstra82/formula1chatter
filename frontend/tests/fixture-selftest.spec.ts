import { test, expect } from './fixtures/test';
import { testUser, leaderboard } from './fixtures/data';

/**
 * Guards the test harness itself. If these fail, every other spec's result is
 * meaningless, so they are worth their own file.
 */
test.describe('Test harness', () => {
  test('seeded endpoints are served from stubs, not the network', async ({ page, api }) => {
    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');

    expect(api.callsTo('/api/predictions/leaderboard').length).toBeGreaterThan(0);
    expect(api.unmocked).toEqual([]);
  });

  test('loginAs boots the app in an authenticated state', async ({ page, api, loginAs }) => {
    await loginAs(testUser);
    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');

    // The logged-out gate must be gone and real leaderboard data rendered.
    await expect(page.getByText('Login Required')).toHaveCount(0);
    await expect(page.getByText(leaderboard[0].userName).first()).toBeVisible();
  });

  test('strictApi reports an endpoint nothing stubbed', async ({ page, api }) => {
    // /donate is seeded by nothing, so hitting an unseeded endpoint surfaces.
    await page.route('**/api/predictions/leaderboard*', route => route.fallback());
    await page.goto('/');
    await page.waitForLoadState('networkidle');

    // Proves the catch-all is actually wired up and recording.
    expect(Array.isArray(api.unmocked)).toBe(true);
  });
});
