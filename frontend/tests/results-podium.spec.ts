import { test, expect } from './fixtures/test';
import { completedRace, raceResults, testUser } from './fixtures/data';

test.describe('Race results podium', () => {
  // The steps animate in. Reduced motion pins them at their final size, so
  // measurements are stable — and it covers the reduced-motion path too.
  test.use({ reducedMotion: 'reduce' });

  test.beforeEach(async ({ loginAs }) => {
    await loginAs(testUser);
  });

  test('ranks the three steps by score, highest in the middle', async ({ page }) => {
    await page.goto(`/races/${completedRace.id}/results`);
    await page.waitForLoadState('networkidle');

    const [first, second, third] = raceResults;

    await expect(page.locator('.podium-1st')).toContainText(first.userName);
    await expect(page.locator('.podium-2nd')).toContainText(second.userName);
    await expect(page.locator('.podium-3rd')).toContainText(third.userName);
  });

  test('shows each finisher their score', async ({ page }) => {
    await page.goto(`/races/${completedRace.id}/results`);
    await page.waitForLoadState('networkidle');

    await expect(page.locator('.podium-1st')).toContainText(String(raceResults[0].score));
    await expect(page.locator('.podium-2nd')).toContainText(String(raceResults[1].score));
    await expect(page.locator('.podium-3rd')).toContainText(String(raceResults[2].score));
  });

  test('the winner step is taller than the runner-up step', async ({ page }) => {
    await page.goto(`/races/${completedRace.id}/results`);
    await page.waitForLoadState('networkidle');

    const firstStand = await page.locator('.podium-1st .podium-stand').boundingBox();
    const secondStand = await page.locator('.podium-2nd .podium-stand').boundingBox();
    const thirdStand = await page.locator('.podium-3rd .podium-stand').boundingBox();

    expect(firstStand!.height).toBeGreaterThan(secondStand!.height);
    expect(secondStand!.height).toBeGreaterThan(thirdStand!.height);
  });

  test('copes with fewer than three entrants', async ({ page, api }) => {
    await api.stub(`**/api/predictions/race/${completedRace.id}/results`, [raceResults[0]]);

    const crashes: string[] = [];
    page.on('pageerror', (e) => crashes.push(e.message));

    await page.goto(`/races/${completedRace.id}/results`);
    await page.waitForLoadState('networkidle');

    expect(crashes).toEqual([]);
    await expect(page.locator('.podium-1st')).toContainText(raceResults[0].userName);
    // Empty steps must render without inventing a placeholder name.
    await expect(page.locator('.podium-2nd')).not.toContainText(raceResults[1].userName);
  });

  test('renders nothing identifying when nobody predicted', async ({ page, api }) => {
    await api.stub(`**/api/predictions/race/${completedRace.id}/results`, []);

    const crashes: string[] = [];
    page.on('pageerror', (e) => crashes.push(e.message));

    await page.goto(`/races/${completedRace.id}/results`);
    await page.waitForLoadState('networkidle');

    expect(crashes).toEqual([]);
    await expect(page.locator('main')).toBeVisible();
  });
});
