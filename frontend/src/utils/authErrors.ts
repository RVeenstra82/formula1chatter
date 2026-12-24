import { authErrorCode } from '../api/client';

/**
 * Turns a rejected auth call into a message the user can read.
 *
 * The backend sends a stable `code` next to its English text, so the UI
 * translates on the code and never matches on prose. Anything without a code
 * we recognise falls back to the generic message rather than showing a raw
 * server string.
 */
export function authErrorMessage(error: unknown, t: (key: string) => string): string {
  switch (authErrorCode(error)) {
    case 'INVALID_CREDENTIALS':
      return t('auth.error.invalidCredentials');
    case 'EMAIL_NOT_VERIFIED':
      return t('auth.error.emailNotVerified');
    case 'INVALID_TOKEN':
      return t('auth.error.invalidToken');
    case 'TOO_MANY_ATTEMPTS':
      return t('auth.error.tooManyAttempts');
    case 'VALIDATION_FAILED':
      return t('auth.error.generic');
    default:
      return t('auth.error.generic');
  }
}

/**
 * Reads the one-time token out of the URL fragment.
 *
 * Verification and reset links carry it after `#`, not in the query string: a
 * fragment is never sent to a server, so the token stays out of access logs,
 * proxy logs and the Referer header of anything the page loads.
 */
export function tokenFromHash(hash: string): string | null {
  const params = new URLSearchParams(hash.replace(/^#/, ''));
  return params.get('token');
}
