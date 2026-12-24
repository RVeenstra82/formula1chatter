import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useLanguage } from '../contexts/LanguageContext';
import { api } from '../api/client';
import AuthCard from '../components/auth/AuthCard';
import FormError from '../components/auth/FormError';
import { authErrorMessage } from '../utils/authErrors';

const MIN_PASSWORD_LENGTH = 10;

const RegisterPage: React.FC = () => {
  const { t } = useLanguage();

  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [acceptedPrivacyPolicy, setAcceptedPrivacyPolicy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isSubmitted, setIsSubmitted] = useState(false);
  const [resendState, setResendState] = useState<'idle' | 'sending' | 'sent'>('idle');

  const validate = (): string | null => {
    if (password.length < MIN_PASSWORD_LENGTH) return t('auth.error.passwordTooShort');
    if (password !== confirmPassword) return t('auth.error.passwordMismatch');
    if (!acceptedPrivacyPolicy) return t('auth.error.acceptPrivacy');
    return null;
  };

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    const validationError = validate();
    if (validationError) {
      setError(validationError);
      return;
    }

    setError(null);
    setIsSubmitting(true);
    try {
      await api.register({ name, email, password, acceptedPrivacyPolicy });
      setIsSubmitted(true);
    } catch (err) {
      setError(authErrorMessage(err, t));
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleResend = async () => {
    setResendState('sending');
    try {
      await api.resendVerification(email);
    } catch {
      // Swallowed on purpose: whether the address exists, is rate-limited or
      // failed is exactly what this screen must not reveal. The confirmation
      // text below is the same either way.
    }
    setResendState('sent');
  };

  if (isSubmitted) {
    return (
      <AuthCard title={t('auth.checkMailbox.title')}>
        <p className="text-slate-300 font-body mb-6">{t('auth.checkMailbox.body')}</p>
        {resendState === 'sent' ? (
          <p className="text-slate-400 font-body text-sm mb-6">{t('auth.resent')}</p>
        ) : (
          <button
            type="button"
            className="btn btn-secondary w-full mb-6"
            onClick={handleResend}
            disabled={resendState === 'sending'}
          >
            {resendState === 'sending' ? t('auth.resending') : t('auth.resend')}
          </button>
        )}
        <Link to="/login" className="text-f1-red hover:underline font-body text-sm">
          {t('auth.backToLogin')}
        </Link>
      </AuthCard>
    );
  }

  return (
    <AuthCard title={t('auth.register.title')} subtitle={t('auth.register.subtitle')}>
      <form className="space-y-4" onSubmit={handleSubmit} noValidate>
        <div>
          <label htmlFor="name" className="block mb-1 font-medium text-slate-300">
            {t('auth.name')}
          </label>
          <input
            type="text"
            id="name"
            name="name"
            autoComplete="name"
            required
            maxLength={100}
            placeholder={t('auth.namePlaceholder')}
            className="input w-full"
            value={name}
            onChange={(e) => setName(e.target.value)}
          />
        </div>

        <div>
          <label htmlFor="email" className="block mb-1 font-medium text-slate-300">
            {t('auth.email')}
          </label>
          <input
            type="email"
            id="email"
            name="email"
            autoComplete="email"
            required
            className="input w-full"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
          />
        </div>

        <div>
          <label htmlFor="password" className="block mb-1 font-medium text-slate-300">
            {t('auth.password')}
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

        {/*
          AVG art. 7: consent is an active choice, so the box starts unticked
          and the backend refuses the registration without it. The note below
          states what is stored, so the choice is an informed one.
        */}
        <div className="rounded-md border border-f1-border bg-f1-bg p-3">
          <label htmlFor="acceptedPrivacyPolicy" className="flex items-start gap-3 text-slate-300">
            <input
              type="checkbox"
              id="acceptedPrivacyPolicy"
              name="acceptedPrivacyPolicy"
              className="mt-1 h-4 w-4 accent-f1-red"
              checked={acceptedPrivacyPolicy}
              onChange={(e) => setAcceptedPrivacyPolicy(e.target.checked)}
            />
            <span className="font-body text-sm">
              {t('auth.acceptPrivacyBefore')}
              <Link to="/privacy-policy" className="text-f1-red hover:underline">
                {t('auth.acceptPrivacyLink')}
              </Link>
              {t('auth.acceptPrivacyAfter')}
            </span>
          </label>
          <p className="mt-2 text-xs text-slate-500 font-body">{t('auth.privacyNote')}</p>
        </div>

        <FormError message={error} />

        <button type="submit" className="btn btn-primary w-full" disabled={isSubmitting}>
          {isSubmitting ? t('auth.registering') : t('auth.submitRegister')}
        </button>
      </form>

      <p className="mt-4 text-sm text-slate-400 font-body">
        {t('auth.haveAccount')}{' '}
        <Link to="/login" className="text-f1-red hover:underline">
          {t('auth.signIn')}
        </Link>
      </p>
    </AuthCard>
  );
};

export default RegisterPage;
