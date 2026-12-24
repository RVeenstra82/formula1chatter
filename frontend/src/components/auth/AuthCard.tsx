import React from 'react';

interface AuthCardProps {
  title: string;
  subtitle?: string;
  children: React.ReactNode;
}

/** Shared frame for the login, register and password-recovery pages. */
const AuthCard: React.FC<AuthCardProps> = ({ title, subtitle, children }) => (
  <div className="max-w-md mx-auto py-10 px-4">
    <div className="card">
      <h1 className="text-2xl font-bold text-white mb-2 uppercase tracking-f1">{title}</h1>
      {subtitle && <p className="text-slate-400 mb-6 font-body">{subtitle}</p>}
      {children}
    </div>
  </div>
);

export default AuthCard;
