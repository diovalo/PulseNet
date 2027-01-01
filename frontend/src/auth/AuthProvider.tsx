import { useQueryClient } from '@tanstack/react-query';
import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import { onSessionChange, restoreSession, setSession } from '../api/client';
import { auth } from '../api/endpoints';
import type { CurrentUser, TokenResponse } from '../api/types';

interface AuthState {
  user: CurrentUser | null;
  /** True until the first attempt to restore a session has finished. */
  loading: boolean;
  signIn: (session: TokenResponse) => void;
  signOut: () => Promise<void>;
  updateUser: (patch: Partial<CurrentUser>) => void;
}

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const client = useQueryClient();
  const [user, setUser] = useState<CurrentUser | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const unsubscribe = onSessionChange((session) => setUser(session?.user ?? null));
    restoreSession()
      .catch(() => null)
      .finally(() => setLoading(false));
    return unsubscribe;
  }, []);

  const value: AuthState = {
    user,
    loading,
    signIn: (session) => {
      client.clear(); // Cached answers belong to the previous viewer.
      setSession(session);
    },
    signOut: async () => {
      try {
        await auth.logout();
      } finally {
        setSession(null);
        client.clear();
      }
    },
    updateUser: (patch) => setUser((current) => (current ? { ...current, ...patch } : current)),
  };
  return <AuthContext value={value}>{children}</AuthContext>;
}

export function useAuth(): AuthState {
  const state = useContext(AuthContext);
  if (!state) throw new Error('useAuth needs an AuthProvider');
  return state;
}
