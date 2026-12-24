import { createContext, useContext, useState, useEffect, useMemo, useCallback } from 'react';
import type { ReactNode } from 'react';
import { apiClient } from '../api/client';
import type { AuthResponse, User } from '../api/client';
import { api } from '../api/client';

interface AuthContextType {
  user: User | null;
  isLoading: boolean;
  error: Error | null;
  /** Starts the Facebook OAuth handshake by leaving the SPA. */
  loginWithFacebook: () => void;
  /** Signs in with an email address and password. Throws on bad credentials. */
  loginWithEmail: (email: string, password: string) => Promise<void>;
  /** Stores a session the backend handed back (e.g. after email verification). */
  applySession: (auth: AuthResponse) => void;
  logout: () => void;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error] = useState<Error | null>(null);

  useEffect(() => {
    // Check if user is already logged in via JWT token
    const checkUserStatus = async () => {
      try {
        setIsLoading(true);

        // The backend returns the OAuth result in the URL fragment, which no
        // browser sends to a server. The query string is still read so a
        // frontend deploy that lands before the backend one keeps working;
        // it can go once both sides are out.
        const hashParams = new URLSearchParams(window.location.hash.replace(/^#/, ''));
        const queryParams = new URLSearchParams(window.location.search);
        const tokenParam = hashParams.get('token') ?? queryParams.get('token');
        const userParam = hashParams.get('user') ?? queryParams.get('user');

        if (tokenParam && userParam) {
          try {
            // Support both plain JSON and URL-encoded JSON for the user param
            let userJsonString = userParam;
            try {
              userJsonString = decodeURIComponent(userParam);
            } catch {
              // Not URL-encoded; proceed with original string
            }
            const userData = JSON.parse(userJsonString);
            localStorage.setItem('authToken', tokenParam);
            localStorage.setItem('user', JSON.stringify(userData));
            setUser(userData);

            // Strip both the fragment and the query so the token does not sit
            // in the address bar or get captured by a later history entry.
            window.history.replaceState({}, document.title, window.location.pathname);
            return;
          } catch (err) {
            if (import.meta.env.DEV) console.error('Failed to parse user data from URL:', err);
          }
        }

        // First check localStorage for stored user and token
        const storedToken = localStorage.getItem('authToken');
        const storedUser = localStorage.getItem('user');

        if (storedToken && storedUser) {
          try {
            // Verify token is still valid by making API call
            const currentUserData = await api.getCurrentUser();
            setUser(currentUserData);
          } catch {
            // Token invalid, clear storage
            localStorage.removeItem('authToken');
            localStorage.removeItem('user');
            setUser(null);
          }
        } else {
          // No stored data, user is not logged in
          setUser(null);
        }
      } catch (err) {
        setUser(null);
        if (import.meta.env.DEV) console.error('Not logged in', err);
      } finally {
        setIsLoading(false);
      }
    };

    checkUserStatus();
  }, []);

  const loginWithFacebook = useCallback(() => {
    // Redirect to Facebook login
    window.location.href = `${apiClient.defaults.baseURL}/oauth2/authorization/facebook`;
  }, []);

  const applySession = useCallback((auth: AuthResponse) => {
    localStorage.setItem('authToken', auth.token);
    localStorage.setItem('user', JSON.stringify(auth.user));
    setUser(auth.user);
  }, []);

  const loginWithEmail = useCallback(
    async (email: string, password: string) => {
      // Deliberately not wrapped in try/catch: the form needs the rejection to
      // tell "wrong password" apart from "address not confirmed yet".
      const auth = await api.loginWithEmail(email, password);
      applySession(auth);
    },
    [applySession]
  );

  const logout = useCallback(async () => {
    try {
      // Call backend logout endpoint first
      await apiClient.post('/logout');
    } catch {
      // Logout API call failed, but continuing with local cleanup
    }

    // Clear JWT token and user data
    localStorage.removeItem('authToken');
    localStorage.removeItem('user');
    // Clean up any onboarding-related localStorage items
    localStorage.removeItem('f1chatter_onboarding_completed');
    localStorage.removeItem('f1chatter_first_time_user');
    setUser(null);

    // Redirect to home page
    window.location.href = '/';
  }, []);

  const value = useMemo<AuthContextType>(
    () => ({
      user,
      isLoading,
      error,
      loginWithFacebook,
      loginWithEmail,
      applySession,
      logout,
    }),
    [user, isLoading, error, loginWithFacebook, loginWithEmail, applySession, logout]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (context === undefined) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
}
