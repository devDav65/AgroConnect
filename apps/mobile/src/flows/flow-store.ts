import type { SelfAssignableRole } from '@agriconnect/shared';
import { create } from 'zustand';

/**
 * Données des parcours en plusieurs étapes (inscription, mot de passe oublié). En mémoire
 * uniquement — le mot de passe n'est jamais écrit sur le téléphone — et effacées à la fin.
 */
type FlowState = {
  roles: SelfAssignableRole[];
  displayName: string;
  phone: string;
  password: string;
  /** Instant (ms) du dernier envoi de code, pour le compte à rebours de renvoi. */
  otpSentAt: number | null;
  set: (
    patch: Partial<Omit<FlowState, 'set' | 'reset' | 'markOtpSent' | 'ensureOtpSentAt'>>,
  ) => void;
  /** Un code vient d'être envoyé : le compte à rebours repart de 60 s. */
  markOtpSent: () => void;
  /** Code déjà envoyé (renvoi trop tôt) : on garde l'instant connu, sinon maintenant. */
  ensureOtpSentAt: () => void;
  reset: () => void;
};

const initial = {
  roles: [] as SelfAssignableRole[],
  displayName: '',
  phone: '',
  password: '',
  otpSentAt: null,
};

export const useFlowStore = create<FlowState>((set) => ({
  ...initial,
  set: (patch) => set(patch),
  markOtpSent: () => set({ otpSentAt: Date.now() }),
  ensureOtpSentAt: () => set((state) => ({ otpSentAt: state.otpSentAt ?? Date.now() })),
  reset: () => set(initial),
}));
