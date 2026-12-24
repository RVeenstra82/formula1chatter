import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../contexts/AuthContext';
import { useLanguage } from '../contexts/LanguageContext';
import AuthCard from '../components/auth/AuthCard';
import FormError from '../components/auth/FormError';
import FacebookIcon from '../components/common/FacebookIcon';
import { authErrorMessage } from '../utils/authErrors';

const LoginPage: React.FC = () => {
  const { t } = useLanguage();
  const { loginWithEmail, loginWithFacebook } = useAuth();
  const navigate = useNavigate();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    setError(null);
    setIsSubmitting(true);
    try {
      await loginWithEmail(email, password);
      navigate('/');
    } catch (err) {
      setError(authErrorMessage(err, t));
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <AuthCard title={t('auth.login.title')} subtitle={t('auth.login.subtitle')}>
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

        <div>
          <label htmlFor="password" className="block mb-1 font-medium text-slate-300">
            {t('auth.password')}
          </label>
          <input
            type="password"
            id="password"
            name="password"
            autoComplete="current-password"
            required
            className="input w-full"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </div>

        <FormError message={error} />

        <button type="submit" className="btn btn-primary w-full" disabled={isSubmitting}>
          {isSubmitting ? t('auth.signingIn') : t('auth.signIn')}
        </button>
      </form>

      <div className="mt-4 flex flex-col gap-2 text-sm font-body">
        <Link to="/forgot-password" className="text-slate-400 hover:text-f1-red transition-colors">
          {t('auth.forgotPassword')}
        </Link>
        <p className="text-slate-400">
          {t('auth.noAccount')}{' '}
          <Link to="/register" className="text-f1-red hover:underline">
            {t('auth.createAccount')}
          </Link>
        </p>
      </div>

      <div className="flex items-center gap-3 my-6" aria-hidden="true">
        <span className="h-px flex-1 bg-f1-border" />
        <span className="text-xs uppercase tracking-f1 text-slate-500">{t('auth.or')}</span>
        <span className="h-px flex-1 bg-f1-border" />
      </div>

      <button
        type="button"
        onClick={loginWithFacebook}
        className="btn btn-secondary w-full flex items-center justify-center"
      >
        <FacebookIcon className="w-4 h-4 mr-2" />
        {t('nav.loginWithFacebook')}
      </button>
    </AuthCard>
  );
};

export default LoginPage;
