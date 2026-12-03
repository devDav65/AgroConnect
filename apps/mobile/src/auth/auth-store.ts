import { create } from 'zustand';

export type SignOutReason = 'sessionExpired' | 'loggedOut';

type AuthState = {
  status: 'loading' | 'signedOut' | 'signedIn';
  /** Pourquoi l'utilisateur a été déconnecté (message sur l'écran de connexion). */
  signOutReason: SignOutReason | null;
  signedIn: () => void;
  signedOut: (reason?: SignOutReason | null) => void;
  clearReason: () => void;
};

/** État d'authentification (en mémoire uniquement ; les jetons sont dans le stockage sécurisé). */
export const useAuthStore = create<AuthState>((set) => ({
  status: 'loading',
  signOutReason: null,
  signedIn: () => set({ status: 'signedIn', signOutReason: null }),
  signedOut: (reason = null) => set({ status: 'signedOut', signOutReason: reason }),
  clearReason: () => set({ signOutReason: null }),
}));
