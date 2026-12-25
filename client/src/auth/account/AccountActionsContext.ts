import { createContext, useContext } from 'react';
import type { Credentials, LoginState, RegistrationInput, RegistrationStatus } from '..';

export type SignUpResult =
  | { outcome: 'signed-in' | 'confirmation-required' }
  | { outcome: 'login-required'; error: string };

export interface AccountActions {
  signIn(credentials: Credentials): Promise<LoginState>;
  signUp(registration: RegistrationInput): Promise<SignUpResult>;
  signOut(): Promise<void>;
  confirm(token: string): Promise<void>;
  resend(userId: string): Promise<RegistrationStatus>;
}

export const AccountActionsContext = createContext<AccountActions | null>(null);

export function useAccountActions(): AccountActions {
  const actions = useContext(AccountActionsContext);
  if (!actions) throw new Error('useAccountActions must be used within SessionProvider');
  return actions;
}

export function useSignOut(): AccountActions['signOut'] {
  return useAccountActions().signOut;
}
