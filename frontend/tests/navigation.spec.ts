import { test, expect } from './fixtures/test';
import { completedRace, statsOverview, testUser, upcomingRace } from './fixtures/data';

/**
 * Replaces the old basic/simple/races/pages/components specs, which all
 * asserted little more than "a <main> element exists" and so passed even with
 * no backend reachable. Each route here is checked against content only that
 * route can produce.
 */
test.describe('Routing', () => {
  test('navbar links reach their pages', async ({ page }) => {
    await page.goto('/');

    await page.locator('nav').getByRole('link', { name: 'Races' }).click();
    await expect(page).toHaveURL(/\/races$/);
    await expect(page.getByText(upcomingRace.raceName).first()).toBeVisible();

    await page.locator('nav').getByRole('link', { name: 'Leaderboard' }).click();
    await expect(page).toHaveURL(/\/leaderboard$/);
  });

  test('home page renders the next race', async ({ page }) => {
    await page.goto('/');
    await page.waitForLoadState('networkidle');

    await expect(page).toHaveTitle(/Formula 1 Chatter/);
    await expect(page.getByText(upcomingRace.raceName).first()).toBeVisible();
  });

  test('race calendar lists both upcoming and past races', async ({ page }) => {
    await page.goto('/races');
    await page.waitForLoadState('networkidle');

    await expect(page.getByText(upcomingRace.raceName).first()).toBeVisible();

    await page.getByRole('button', { name: /past races/i }).click();
    await expect(page.getByText(completedRace.raceName).first()).toBeVisible();
  });

  test('race detail page shows that race', async ({ page }) => {
    await page.goto(`/races/${upcomingRace.id}`);
    await page.waitForLoadState('networkidle');

    await expect(page.getByText(upcomingRace.raceName).first()).toBeVisible();
    await expect(page.getByText(upcomingRace.circuitName).first()).toBeVisible();
  });

  test('stats page renders figures from the API', async ({ page, loginAs }) => {
    // Stats are behind a login gate; auth.spec covers the logged-out view.
    await loginAs(testUser);
    await page.goto('/stats');
    await page.waitForLoadState('networkidle');

    await expect(page.getByText(String(statsOverview.totalPredictions)).first()).toBeVisible();
  });

  test('profile page shows the signed-in user', async ({ page, loginAs }) => {
    await loginAs(testUser);
    await page.goto('/profile');
    await page.waitForLoadState('networkidle');

    await expect(page.getByRole('heading', { name: testUser.name })).toBeVisible();
  });

  test('the reminder switch on the profile page reflects what the server stored', async ({
    page,
    api,
    loginAs,
  }) => {
    await loginAs(testUser);
    await api.stub('**/api/users/me/preferences', { raceReminderEmails: false });
    await page.goto('/profile');
    await page.waitForLoadState('networkidle');

    const reminders = page.getByRole('checkbox', { name: /remind me before a deadline/i });
    await expect(reminders).not.toBeChecked();

    // The PUT answer, not the click, is what the box follows — otherwise a
    // failed save would leave a switch that looks flipped but is not.
    await api.stubMethod('PUT', '**/api/users/me/preferences', { raceReminderEmails: true });
    // click(), not check(): the box is controlled by the server's answer, so
    // it does not flip on the click itself and check() would call that a
    // failure. That lag is the point — see the mutation in ProfilePage.
    await reminders.click();

    await expect(reminders).toBeChecked();
  });

  test('static pages render their own content', async ({ page }) => {
    await page.goto('/privacy-policy');
    await expect(page.getByRole('heading', { name: /privacy/i }).first()).toBeVisible();

    await page.goto('/data-deletion');
    await expect(page.getByRole('heading', { name: /deletion|verwijder/i }).first()).toBeVisible();

    await page.goto('/donate');
    await expect(page.locator('main')).toContainText(/donat|support|doneer/i);
  });

  test('an unknown route shows the 404 page', async ({ page }) => {
    await page.goto('/this-route-does-not-exist');

    await expect(page.getByText('This page could not be found.')).toBeVisible();
    await expect(page.getByRole('link', { name: /back to home/i })).toBeVisible();
  });
});

test.describe('Language switching', () => {
  test('switching to Dutch changes the interface copy', async ({ page }) => {
    await page.goto('/leaderboard');
    await page.waitForLoadState('networkidle');
    await expect(page.getByText('Join the Competition')).toBeVisible();

    // The navbar renders a desktop and a mobile switcher; either will do.
    await page
      .locator('nav')
      .getByRole('button', { name: /Nederlands/i })
      .first()
      .click();

    await expect(page.getByText('Doe Mee aan de Competitie')).toBeVisible();
    expect(await page.evaluate(() => localStorage.getItem('language'))).toBe('nl');
  });
});
