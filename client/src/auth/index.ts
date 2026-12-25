import { useContext } from 'react';
import { SessionContext } from './sessionController';
import type { LoginFailure, LoginState, RegistrationStatus } from './account/restApi';

export { verifyEmail } from './account/restApi';
export type {
  AccountErrorResponse, AuthenticationState, ConfirmationInput, Credentials,
  LoginFailure, LoginFailureResponse, LoginState, RegistrationInput, RegistrationStatus,
} from './account/restApi';
export { useSignOut } from './account/AccountActionsContext';
export { SessionProvider } from './SessionProvider';
export { SessionConnectionStatus } from './SessionConnectionStatus';
export { AccountRoute } from './AccountRoute';
export { authRoutes } from './routes';
export { AccountPanel } from './account/AccountPanel';

export type RouteAccess = 'public' | 'anonymous' | 'pending' | 'confirmed';

export class AccountError extends Error {
  constructor(message: string, public readonly status: number, public readonly registration?: RegistrationStatus | null,
    public readonly loginFailure?: LoginFailure) {
    super(message);
  }
}

export type Session = {
  readonly auth: LoginState | null;
  readonly loading: boolean;
  readonly error: string;
  refresh: () => Promise<void>;
};

export function useSession(): Session {
  const session = useContext(SessionContext);
  if (!session) throw new Error('useSession must be used within SessionProvider');
  return session;
}
