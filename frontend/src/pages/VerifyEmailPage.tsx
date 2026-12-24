import React, { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../contexts/AuthContext';
import { useLanguage } from '../contexts/LanguageContext';
import { api } from '../api/client';
import AuthCard from '../components/auth/AuthCard';
import { tokenFromHash } from '../utils/authErrors';

type Status = 'verifying' | 'success' | 'failed' | 'missingToken';

const VerifyEmailPage: React.FC = () => {
  const { t } = useLanguage();
  const { applySession } = useAuth();
  const navigate = useNavigate();

  const [status, setStatus] = useState<Status>('verifying');

  // The token is single-use, so the request must fire exactly once. In React's
  // StrictMode the effect runs twice in development, and without this guard
  // the second call would consume an already-spent token and show a failure
  // on a verification that actually succeeded.
  const hasRequested = useRef(false);

  useEffect(() => {
    if (hasRequested.current) return;
    hasRequested.current = true;

    const token = tokenFromHash(window.location.hash);
    if (!token) {
      setStatus('missingToken');
      return;
    }

    // Clear the fragment so the token does not linger in the address bar or
    // get carried into a later history entry.
    window.history.replaceState({}, document.title, window.location.pathname);

    api
      .verifyEmail(token)
      .then((auth) => {
        applySession(auth);
        setStatus('success');
      })
      .catch(() => setStatus('failed'));
  }, [applySession]);

  return (
    <AuthCard title={t('auth.verify.title')}>
      <div aria-live="polite">
        {status === 'verifying' && (
          <p className="text-slate-300 font-body">{t('auth.verify.verifying')}</p>
        )}

        {status === 'success' && (
          <>
            <p className="text-slate-300 font-body mb-6">{t('auth.verify.success')}</p>
            <button type="button" className="btn btn-primary w-full" onClick={() => navigate('/')}>
              {t('auth.verify.continue')}
            </button>
          </>
        )}

        {(status === 'failed' || status === 'missingToken') && (
          <>
            <p className="text-slate-300 font-body mb-2">
              {status === 'failed' ? t('auth.verify.failed') : t('auth.verify.missingToken')}
            </p>
            <p className="text-slate-400 font-body text-sm mb-6">{t('auth.verify.failedHint')}</p>
            <Link to="/login" className="btn btn-primary w-full inline-block text-center">
              {t('auth.backToLogin')}
            </Link>
          </>
        )}
      </div>
    </AuthCard>
  );
};

export default VerifyEmailPage;
