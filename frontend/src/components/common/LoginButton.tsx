import React from 'react';
import { Link } from 'react-router-dom';
import { useLanguage } from '../../contexts/LanguageContext';

interface LoginButtonProps {
  className?: string;
  onClick?: () => void;
}

/**
 * The single entry point into signing in.
 *
 * Every "you need to be logged in" screen links here rather than kicking the
 * visitor straight into the Facebook handshake, so that choosing email instead
 * is always available — and nobody is pushed towards handing a third party
 * their visit to this site.
 */
const LoginButton: React.FC<LoginButtonProps> = ({ className = 'btn btn-primary', onClick }) => {
  const { t } = useLanguage();

  return (
    <Link to="/login" className={className} onClick={onClick}>
      {t('auth.loginOrRegister')}
    </Link>
  );
};

export default LoginButton;
