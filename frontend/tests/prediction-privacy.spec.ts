import { test, expect } from './fixtures/test';
import {
  completedRace,
  fullPrediction,
  raceResults,
  startedRace,
  testUser,
  upcomingRace,
} from './fixtures/data';

/**
 * Front-end half of the privacy rules the backend now enforces:
 * nobody may see another player's picks until the prediction window shuts.
 */
test.describe('Prediction privacy', () => {
  test('does not request the field for a race that has not run', async ({ page, api, loginAs }) => {
    await loginAs(testUser);
    await api.stub(`**/api/predictions/user/*/race/${upcomingRace.id}`, fullPrediction);

    await page.goto(`/races/${upcomingRace.id}/results`);
    await page.waitForLoadState('networkidle');

    // The UI must not even ask for everyone's predictions yet.
    expect(api.callsTo(`/predictions/race/${upcomingRace.id}/results`)).toHaveLength(0);
  });

  test('shows the not-available state instead of an empty page', async ({ page, loginAs }) => {
    await loginAs(testUser);

    await page.goto(`/races/${upcomingRace.id}/results`);
    await page.waitForLoadState('networkidle');

    await expect(page.getByRole('heading', { name: /results not available/i })).toBeVisible();
  });

  test('survives a 403 from the backend reveal gate', async ({ page, api, loginAs }) => {
    await loginAs(testUser);
    // A race the frontend believes is done, but the backend still guards —
    // e.g. results synced while predictions were technically still open.
    await api.stub(`**/api/races/${startedRace.id}`, { ...startedRace, completed: true });
    await api.stub(
      `**/api/predictions/race/${startedRace.id}/results`,
      { error: 'Predictions for this race stay hidden until the prediction window closes.' },
      403
    );

    const crashes: string[] = [];
    page.on('pageerror', (e) => crashes.push(e.message));

    await page.goto(`/races/${startedRace.id}/results`);
    await page.waitForLoadState('networkidle');

    // No white screen, and no rival's picks rendered from a rejected response.
    expect(crashes).toEqual([]);
    await expect(page.locator('main')).toBeVisible();
    await expect(page.getByText(raceResults[1].userName)).toHaveCount(0);
  });

  test('reveals the full field once the race is completed', async ({ page, loginAs }) => {
    await loginAs(testUser);

    await page.goto(`/races/${completedRace.id}/results`);
    await page.waitForLoadState('networkidle');

    for (const entry of raceResults) {
      await expect(page.getByText(entry.userName).first()).toBeVisible();
    }
  });

  test('the prediction page only ever asks for your own prediction', async ({
    page,
    api,
    loginAs,
  }) => {
    await loginAs(testUser);
    await api.stub(`**/api/predictions/user/*/race/${upcomingRace.id}`, fullPrediction);

    await page.goto(`/races/${upcomingRace.id}/predict`);
    await page.waitForLoadState('networkidle');

    const predictionCalls = api.callsTo('/predictions/user/');
    expect(predictionCalls.length).toBeGreaterThan(0);
    for (const call of predictionCalls) {
      expect(call.url).toContain(`/predictions/user/${testUser.id}/`);
    }
  });
});
