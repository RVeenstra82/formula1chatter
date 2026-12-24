import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useLanguage } from '../contexts/LanguageContext';
import { api } from '../api/client';
import AuthCard from '../components/auth/AuthCard';
import FormError from '../components/auth/FormError';
import { authErrorMessage, tokenFromHash } from '../utils/authErrors';

const MIN_PASSWORD_LENGTH = 10;

const ResetPasswordPage: React.FC = () => {
  const { t } = useLanguage();

  // Read once, during the first render. Reading it in an effect would race
  // with the scrub below: React runs effects twice in development, and the
  // second pass would find an address bar that the first pass had cleared.
  const [token] = useState<string | null>(() => tokenFromHash(window.location.hash));
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isDone, setIsDone] = useState(false);

  useEffect(() => {
    // The token is a password in disguise; take it out of the address bar as
    // soon as it has been read into state.
    window.history.replaceState({}, document.title, window.location.pathname);
  }, []);

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();

    if (password.length < MIN_PASSWORD_LENGTH) {
      setError(t('auth.error.passwordTooShort'));
      return;
    }
    if (password !== confirmPassword) {
      setError(t('auth.error.passwordMismatch'));
      return;
    }

    setError(null);
    setIsSubmitting(true);
    try {
      await api.resetPassword(token ?? '', password);
      setIsDone(true);
    } catch (err) {
      setError(authErrorMessage(err, t));
    } finally {
      setIsSubmitting(false);
    }
  };

  if (isDone) {
    return (
      <AuthCard title={t('auth.reset.title')}>
        <p className="text-slate-300 font-body mb-6">{t('auth.reset.success')}</p>
        <Link to="/login" className="btn btn-primary w-full inline-block text-center">
          {t('auth.signIn')}
        </Link>
      </AuthCard>
    );
  }

  if (token === null) {
    return (
      <AuthCard title={t('auth.reset.title')}>
        <p className="text-slate-300 font-body mb-2">{t('auth.verify.missingToken')}</p>
        <p className="text-slate-400 font-body text-sm mb-6">{t('auth.verify.failedHint')}</p>
        <Link to="/forgot-password" className="btn btn-primary w-full inline-block text-center">
          {t('auth.forgot.submit')}
        </Link>
      </AuthCard>
    );
  }

  return (
    <AuthCard title={t('auth.reset.title')}>
      <form className="space-y-4" onSubmit={handleSubmit} noValidate>
        <div>
          <label htmlFor="password" className="block mb-1 font-medium text-slate-300">
            {t('auth.reset.newPassword')}
          </label>
          <input
            type="password"
            id="password"
            name="password"
            autoComplete="new-password"
            required
            minLength={MIN_PASSWORD_LENGTH}
            aria-describedby="password-hint"
            className="input w-full"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
          <p id="password-hint" className="mt-1 text-xs text-slate-500 font-body">
            {t('auth.passwordHint')}
          </p>
        </div>

        <div>
          <label htmlFor="confirmPassword" className="block mb-1 font-medium text-slate-300">
            {t('auth.confirmPassword')}
          </label>
          <input
            type="password"
            id="confirmPassword"
            name="confirmPassword"
            autoComplete="new-password"
            required
            className="input w-full"
            value={confirmPassword}
            onChange={(e) => setConfirmPassword(e.target.value)}
          />
        </div>

        <FormError message={error} />

        <button type="submit" className="btn btn-primary w-full" disabled={isSubmitting}>
          {isSubmitting ? t('auth.reset.saving') : t('auth.reset.submit')}
        </button>
      </form>
    </AuthCard>
  );
};

export default ResetPasswordPage;
