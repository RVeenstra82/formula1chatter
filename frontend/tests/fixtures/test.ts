import { test as base, expect, type Page, type Route } from '@playwright/test';
import type { User } from '../../src/api/client';
import {
  completedRace,
  drivers,
  leaderboard,
  raceResults,
  seasonProgress,
  sprintRace,
  statsOverview,
  upcomingRace,
} from './data';

type JsonBody = unknown;

export interface ApiMock {
  /**
   * Stub an endpoint. Registered after the catch-all, so it takes priority.
   * Must be called before the page navigates.
   */
  stub(urlGlob: string, body: JsonBody, status?: number): Promise<void>;
  /** Stub a single HTTP method; other methods fall through to the catch-all. */
  stubMethod(method: string, urlGlob: string, body: JsonBody, status?: number): Promise<void>;
  /** Every /api request the page made, in order. */
  readonly calls: { method: string; url: string }[];
  /** Requests that hit no stub. Fails the test on teardown unless strictApi is off. */
  readonly unmocked: { method: string; url: string }[];
  /** Requests to a given glob-free substring. */
  callsTo(substring: string): { method: string; url: string }[];
}

interface Fixtures {
  api: ApiMock;
  /** Seeds localStorage so the app boots logged in as `user`. */
  loginAs: (user: User, token?: string) => Promise<void>;
}

interface WorkerOptions {
  /** Fail a test if the page called an /api endpoint nothing stubbed. */
  strictApi: boolean;
  /** Seed the common endpoints every page needs (races, drivers, leaderboard). */
  seedDefaultWorld: boolean;
}

function json(route: Route, body: JsonBody, status = 200) {
  return route.fulfill({
    status,
    contentType: 'application/json',
    body: JSON.stringify(body),
  });
}

export const test = base.extend<Fixtures & WorkerOptions>({
  strictApi: [true, { option: true }],
  seedDefaultWorld: [true, { option: true }],

  // auto: true is essential. Playwright instantiates fixtures lazily, so a
  // test declaring only { page } would never install these stubs and would
  // silently fall through to a real backend — the exact failure mode this
  // harness exists to prevent.
  api: [
    async ({ page, strictApi, seedDefaultWorld }, use) => {
      const calls: { method: string; url: string }[] = [];
      const unmocked: { method: string; url: string }[] = [];

      // Pin the language so text assertions are deterministic regardless of
      // whatever a previous run left in localStorage.
      await page.addInitScript(() => localStorage.setItem('language', 'en'));

      // Catch-all first: later routes win in Playwright, so every stub added
      // below overrides this. Anything still landing here was never stubbed,
      // which is a hole in the test, not a pass.
      //
      // Matched by pathname rather than a '**/api/**' glob, which would also
      // swallow Vite's own module requests such as /src/api/client.ts.
      await page.route(
        (url) => url.pathname.startsWith('/api/'),
        (route) => {
          const req = route.request();
          const entry = { method: req.method(), url: req.url() };
          calls.push(entry);
          unmocked.push(entry);
          return route.fulfill({
            status: 599,
            contentType: 'application/json',
            body: JSON.stringify({ error: 'Unmocked endpoint', url: entry.url }),
          });
        }
      );

      const record = (route: Route) => {
        const req = route.request();
        calls.push({ method: req.method(), url: req.url() });
      };

      const api: ApiMock = {
        calls,
        unmocked,
        callsTo(substring) {
          return calls.filter((c) => c.url.includes(substring));
        },
        async stub(urlGlob, body, status = 200) {
          await page.route(urlGlob, (route) => {
            record(route);
            return json(route, body, status);
          });
        },
        async stubMethod(method, urlGlob, body, status = 200) {
          await page.route(urlGlob, (route) => {
            if (route.request().method() !== method.toUpperCase()) return route.fallback();
            record(route);
            return json(route, body, status);
          });
        },
      };

      if (seedDefaultWorld) {
        // The handful of endpoints almost every page touches. Individual tests
        // override whichever of these they actually care about.
        await api.stub('**/api/auth/user', { error: 'Not authenticated' }, 401);
        await api.stub('**/api/auth/status', { authenticated: false });
        await api.stub('**/api/races/current-season', [completedRace, upcomingRace]);
        await api.stub('**/api/races/upcoming', [upcomingRace]);
        await api.stub('**/api/races/next', upcomingRace);
        await api.stub('**/api/races/season-info', {
          season: upcomingRace.season,
          isOffSeason: false,
        });
        await api.stub(`**/api/races/${upcomingRace.id}`, upcomingRace);
        await api.stub(`**/api/races/${completedRace.id}`, completedRace);
        await api.stub('**/api/drivers', drivers);
        await api.stub('**/api/drivers/active/*', drivers);
        await api.stub('**/api/sprint-races/current-season', [sprintRace]);
        await api.stub('**/api/sprint-races/upcoming', []);
        // Playwright gives the last matching route the win, and `*` does not cross a `/`,
        // so `leaderboard*` leaves `leaderboard/history` alone. Widen either glob to `**`
        // and the leaderboard stub silently swallows the history one.
        await api.stub('**/api/predictions/leaderboard/history*', seasonProgress);
        await api.stub('**/api/predictions/leaderboard*', leaderboard);
        // The dashboard asks whether you already predicted the next race; the
        // real API answers 404 when you have not.
        await api.stub('**/api/predictions/user/*/race/*', { error: 'Not found' }, 404);
        await api.stub(`**/api/predictions/race/${completedRace.id}/results`, raceResults);
        // The profile page reads the mail switches on load.
        await api.stub('**/api/users/me/preferences', { raceReminderEmails: true });
        await api.stub('**/api/stats/overview', statsOverview);
        await api.stub('**/api/stats/driver-performance', { driverStats: [] });
        await api.stub('**/api/stats/constructor-performance', { constructorStats: [] });
        await api.stub('**/api/stats/prediction-accuracy', { accuracyByType: {} });
        await api.stub('**/api/stats/circuit-difficulty', { circuitStats: [] });
        await api.stub('**/api/stats/user-comparison', { userStats: [] });
        await api.stub('**/api/stats/season-progress', { raceProgress: [] });
      }

      await use(api);

      if (strictApi && unmocked.length > 0) {
        const list = [...new Set(unmocked.map((u) => `${u.method} ${new URL(u.url).pathname}`))];
        throw new Error(
          `The page called ${list.length} endpoint(s) that no stub covered:\n  ${list.join('\n  ')}\n` +
            `Stub them with api.stub(), or set test.use({ strictApi: false }) if that is deliberate.`
        );
      }
    },
    { auto: true },
  ],

  loginAs: async ({ page, api }, use) => {
    await use(async (user: User, token = 'e2e-test-token') => {
      // Seed once per tab. addInitScript runs on every navigation, so an
      // unguarded version would silently restore the session straight after
      // a logout redirect and make logout look broken.
      await page.addInitScript(
        ([t, u]) => {
          if (sessionStorage.getItem('e2e-session-seeded')) return;
          sessionStorage.setItem('e2e-session-seeded', '1');
          localStorage.setItem('authToken', t as string);
          localStorage.setItem('user', u as string);
        },
        [token, JSON.stringify(user)] as const
      );
      // AuthContext re-validates the stored token against /auth/user on boot.
      await api.stub('**/api/auth/user', user);
      await api.stub('**/api/auth/status', { authenticated: true });
    });
  },
});

export { expect };
export type { Page };
