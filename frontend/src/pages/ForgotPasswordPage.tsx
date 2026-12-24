import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useLanguage } from '../contexts/LanguageContext';
import { api } from '../api/client';
import AuthCard from '../components/auth/AuthCard';
import FormError from '../components/auth/FormError';
import { authErrorMessage } from '../utils/authErrors';
import { authErrorCode } from '../api/client';

const ForgotPasswordPage: React.FC = () => {
  const { t } = useLanguage();

  const [email, setEmail] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isSent, setIsSent] = useState(false);

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    setError(null);
    setIsSubmitting(true);
    try {
      await api.forgotPassword(email);
      setIsSent(true);
    } catch (err) {
      // Only a rate-limit or a malformed address is worth reporting. Anything
      // else gets the same confirmation as a success, because telling the two
      // apart would reveal whether the address has an account.
      const code = authErrorCode(err);
      if (code === 'TOO_MANY_ATTEMPTS' || code === 'VALIDATION_FAILED') {
        setError(authErrorMessage(err, t));
      } else {
        setIsSent(true);
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  if (isSent) {
    return (
      <AuthCard title={t('auth.forgot.title')}>
        <p className="text-slate-300 font-body mb-6">{t('auth.forgot.sent')}</p>
        <Link to="/login" className="text-f1-red hover:underline font-body text-sm">
          {t('auth.backToLogin')}
        </Link>
      </AuthCard>
    );
  }

  return (
    <AuthCard title={t('auth.forgot.title')} subtitle={t('auth.forgot.subtitle')}>
      <form className="space-y-4" onSubmit={handleSubmit} noValidate>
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

        <FormError message={error} />

        <button type="submit" className="btn btn-primary w-full" disabled={isSubmitting}>
          {isSubmitting ? t('auth.resending') : t('auth.forgot.submit')}
        </button>
      </form>

      <p className="mt-4 text-sm font-body">
        <Link to="/login" className="text-slate-400 hover:text-f1-red transition-colors">
          {t('auth.backToLogin')}
        </Link>
      </p>
    </AuthCard>
  );
};

export default ForgotPasswordPage;
