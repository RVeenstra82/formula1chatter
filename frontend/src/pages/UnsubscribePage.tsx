import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useLanguage } from '../contexts/LanguageContext';
import { api } from '../api/client';
import AuthCard from '../components/auth/AuthCard';
import FormError from '../components/auth/FormError';
import { authErrorMessage, tokenFromHash } from '../utils/authErrors';

/**
 * Landing page for the unsubscribe link in a reminder mail.
 *
 * It asks before it acts. Nothing is switched off on load: mail clients and
 * security scanners fetch the links in a message, and an unsubscribe that
 * happened on page load would fire for a reader who never clicked.
 */
const UnsubscribePage: React.FC = () => {
  const { t } = useLanguage();

  // Read during the first render, before the effect below scrubs the address
  // bar — in development React runs effects twice and the second pass would
  // find an empty fragment.
  const [token] = useState<string | null>(() => tokenFromHash(window.location.hash));
  const [error, setError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isDone, setIsDone] = useState(false);

  useEffect(() => {
    window.history.replaceState({}, document.title, window.location.pathname);
  }, []);

  const handleUnsubscribe = async () => {
    setError(null);
    setIsSubmitting(true);
    try {
      await api.unsubscribeReminders(token ?? '');
      setIsDone(true);
    } catch (err) {
      setError(authErrorMessage(err, t));
    } finally {
      setIsSubmitting(false);
    }
  };

  if (isDone) {
    return (
      <AuthCard title={t('unsubscribe.title')}>
        <p className="text-slate-300 font-body mb-6">{t('unsubscribe.success')}</p>
        <Link to="/" className="btn btn-primary w-full inline-block text-center">
          {t('common.backToHome')}
        </Link>
      </AuthCard>
    );
  }

  if (token === null) {
    return (
      <AuthCard title={t('unsubscribe.title')}>
        <p className="text-slate-300 font-body mb-2">{t('auth.verify.missingToken')}</p>
        <p className="text-slate-400 font-body text-sm mb-6">{t('unsubscribe.useProfile')}</p>
        <Link to="/profile" className="btn btn-primary w-full inline-block text-center">
          {t('unsubscribe.toProfile')}
        </Link>
      </AuthCard>
    );
  }

  return (
    <AuthCard title={t('unsubscribe.title')}>
      <p className="text-slate-300 font-body mb-6">{t('unsubscribe.confirm')}</p>

      <FormError message={error} />

      <button
        type="button"
        className="btn btn-primary w-full"
        onClick={handleUnsubscribe}
        disabled={isSubmitting}
      >
        {isSubmitting ? t('unsubscribe.submitting') : t('unsubscribe.submit')}
      </button>

      <p className="text-slate-400 font-body text-sm mt-4">{t('unsubscribe.reEnableHint')}</p>
    </AuthCard>
  );
};

export default UnsubscribePage;
