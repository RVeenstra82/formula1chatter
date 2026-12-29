import { test, expect } from './fixtures/test';
import { testUser } from './fixtures/data';

const GENERIC_MESSAGE = 'If this email address can be used, a message is on its way to it.';

test.describe('Registering with an email address', () => {
  test('the privacy checkbox is required and starts unticked', async ({ page, api }) => {
    await api.stub('**/api/auth/register', { message: GENERIC_MESSAGE });
    await page.goto('/register');

    const consent = page.getByRole('checkbox');
    // AVG art. 7: consent is an active choice, so a pre-ticked box would not
    // be consent at all.
    await expect(consent).not.toBeChecked();

    await page.getByLabel('Name').fill('New Player');
    await page.getByLabel('Email address').fill('new@example.com');
    await page.getByLabel('Password', { exact: true }).fill('correct horse battery');
    await page.getByLabel('Repeat password').fill('correct horse battery');
    await page.getByRole('button', { name: 'Create account' }).click();

    await expect(page.getByRole('alert')).toContainText(/privacy statement/i);
    // The request must never leave the browser without consent.
    expect(api.callsTo('/api/auth/register')).toHaveLength(0);
  });

  test('mismatched passwords are caught before anything is sent', async ({ page, api }) => {
    await api.stub('**/api/auth/register', { message: GENERIC_MESSAGE });
    await page.goto('/register');

    await page.getByLabel('Name').fill('New Player');
    await page.getByLabel('Email address').fill('new@example.com');
    await page.getByLabel('Password', { exact: true }).fill('correct horse battery');
    await page.getByLabel('Repeat password').fill('something else entirely');
    await page.getByRole('checkbox').check();
    await page.getByRole('button', { name: 'Create account' }).click();

    await expect(page.getByRole('alert')).toContainText(/not the same/i);
    expect(api.callsTo('/api/auth/register')).toHaveLength(0);
  });

  test('a complete registration lands on the check-your-mailbox screen', async ({ page, api }) => {
    await api.stub('**/api/auth/register', { message: GENERIC_MESSAGE });
    await page.goto('/register');

    await page.getByLabel('Name').fill('New Player');
    await page.getByLabel('Email address').fill('new@example.com');
    await page.getByLabel('Password', { exact: true }).fill('correct horse battery');
    await page.getByLabel('Repeat password').fill('correct horse battery');
    await page.getByRole('checkbox').check();
    await page.getByRole('button', { name: 'Create account' }).click();

    await expect(page.getByRole('heading', { name: /check your mailbox/i })).toBeVisible();
    expect(api.callsTo('/api/auth/register')).toHaveLength(1);

    // No session yet: the password only becomes usable after the link is
    // followed, and the UI must not pretend otherwise.
    expect(await page.evaluate(() => localStorage.getItem('authToken'))).toBeNull();
  });
});

test.describe('Signing in with an email address', () => {
  test('wrong credentials show the translated error and store nothing', async ({ page, api }) => {
    await api.stub(
      '**/api/auth/login',
      { error: 'Email address or password is incorrect', code: 'INVALID_CREDENTIALS' },
      401
    );
    await page.goto('/login');

    await page.getByLabel('Email address').fill('known@example.com');
    await page.getByLabel('Password').fill('wrong password');
    await page.getByRole('button', { name: 'Sign in' }).click();

    await expect(page.getByRole('alert')).toContainText(/incorrect/i);
    expect(await page.evaluate(() => localStorage.getItem('authToken'))).toBeNull();
  });

  test('an unverified account is told to confirm first', async ({ page, api }) => {
    await api.stub(
      '**/api/auth/login',
      { error: 'Confirm your email address before signing in', code: 'EMAIL_NOT_VERIFIED' },
      403
    );
    await page.goto('/login');

    await page.getByLabel('Email address').fill('unverified@example.com');
    await page.getByLabel('Password').fill('correct horse battery');
    await page.getByRole('button', { name: 'Sign in' }).click();

    await expect(page.getByRole('alert')).toContainText(/confirm your email/i);
    expect(await page.evaluate(() => localStorage.getItem('authToken'))).toBeNull();
  });

  test('a successful sign-in stores the session and leaves the login page', async ({
    page,
    api,
  }) => {
    await api.stub('**/api/auth/login', { token: 'email-token', user: testUser });
    await api.stub('**/api/auth/user', testUser);
    await api.stub('**/api/auth/status', { authenticated: true });
    await page.goto('/login');

    await page.getByLabel('Email address').fill('known@example.com');
    await page.getByLabel('Password').fill('correct horse battery');
    await page.getByRole('button', { name: 'Sign in' }).click();

    await page.waitForURL('**/');
    expect(await page.evaluate(() => localStorage.getItem('authToken'))).toBe('email-token');
  });

  test('the Facebook route is still offered', async ({ page }) => {
    await page.goto('/login');
    await expect(page.getByRole('button', { name: /facebook/i })).toBeVisible();
  });
});

test.describe('Confirming an email address', () => {
  test('consumes the token from the fragment, signs in and scrubs the URL', async ({
    page,
    api,
  }) => {
    await api.stub('**/api/auth/verify-email', { token: 'verified-token', user: testUser });
    await api.stub('**/api/auth/user', testUser);
    await api.stub('**/api/auth/status', { authenticated: true });

    await page.goto('/verify-email#token=raw-verification-token');
    await page.waitForLoadState('networkidle');

    await expect(page.getByText(/your email address is confirmed/i)).toBeVisible();
    expect(await page.evaluate(() => localStorage.getItem('authToken'))).toBe('verified-token');

    // The one-time token must not linger in the address bar.
    await expect(page).toHaveURL((url) => !url.hash.includes('token'));
  });

  test('a spent or unknown link fails without signing anyone in', async ({ page, api }) => {
    await api.stub(
      '**/api/auth/verify-email',
      { error: 'This link is invalid or has expired', code: 'INVALID_TOKEN' },
      400
    );

    await page.goto('/verify-email#token=already-used');
    await page.waitForLoadState('networkidle');

    await expect(page.getByText(/invalid or has expired/i)).toBeVisible();
    expect(await page.evaluate(() => localStorage.getItem('authToken'))).toBeNull();
  });

  test('a link without a token asks for the email to be opened again', async ({ page }) => {
    await page.goto('/verify-email');
    await page.waitForLoadState('networkidle');

    await expect(page.getByText(/incomplete/i)).toBeVisible();
  });
});

test.describe('Password recovery', () => {
  test('an unknown address gets the same answer as a known one', async ({ page, api }) => {
    await api.stub('**/api/auth/forgot-password', { message: GENERIC_MESSAGE });
    await page.goto('/forgot-password');

    await page.getByLabel('Email address').fill('nobody@example.com');
    await page.getByRole('button', { name: 'Send link' }).click();

    // The wording must not depend on whether the account exists — that would
    // turn the page into a way to find out who has registered.
    await expect(page.getByText(/if this email address can be used/i)).toBeVisible();
  });

  test('a rejected reset keeps the user on the form with an error', async ({ page, api }) => {
    await api.stub(
      '**/api/auth/reset-password',
      { error: 'This link is invalid or has expired', code: 'INVALID_TOKEN' },
      400
    );
    await page.goto('/reset-password#token=expired-token');

    await page.getByLabel('New password').fill('a brand new password');
    await page.getByLabel('Repeat password').fill('a brand new password');
    await page.getByRole('button', { name: 'Save password' }).click();

    await expect(page.getByRole('alert')).toContainText(/invalid or has expired/i);
  });

  test('a successful reset offers the way back to signing in', async ({ page, api }) => {
    await api.stub('**/api/auth/reset-password', { message: 'Your password has been changed.' });
    await page.goto('/reset-password#token=good-token');

    await page.getByLabel('New password').fill('a brand new password');
    await page.getByLabel('Repeat password').fill('a brand new password');
    await page.getByRole('button', { name: 'Save password' }).click();

    await expect(page.getByText(/your password has been changed/i)).toBeVisible();
    await expect(page.getByRole('link', { name: 'Sign in' })).toBeVisible();
  });
});

test.describe('Unsubscribing from reminder mail', () => {
  test('nothing is switched off until the button is clicked', async ({ page, api }) => {
    await api.stub('**/api/auth/unsubscribe-reminders', { message: 'done' });
    await page.goto('/unsubscribe#token=good-token');
    await page.waitForLoadState('networkidle');

    // Mail clients and security scanners fetch the links in a message. If
    // merely opening the page unsubscribed, they would do it for the reader.
    expect(api.callsTo('/api/auth/unsubscribe-reminders')).toHaveLength(0);

    await page.getByRole('button', { name: 'Turn off reminders' }).click();

    await expect(page.getByText(/no longer receive prediction reminders/i)).toBeVisible();
    expect(api.callsTo('/api/auth/unsubscribe-reminders')).toHaveLength(1);
  });

  test('a spent link points at the profile page instead', async ({ page, api }) => {
    await api.stub(
      '**/api/auth/unsubscribe-reminders',
      { error: 'This link is invalid or has expired', code: 'INVALID_TOKEN' },
      400
    );
    await page.goto('/unsubscribe#token=spent-token');

    await page.getByRole('button', { name: 'Turn off reminders' }).click();

    await expect(page.getByRole('alert')).toContainText(/invalid or has expired/i);
  });

  test('a link without a token offers the profile page', async ({ page }) => {
    await page.goto('/unsubscribe');

    await expect(page.getByRole('link', { name: 'Go to my profile' })).toBeVisible();
  });
});
