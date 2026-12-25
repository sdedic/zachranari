import { useEffect, useState, useSyncExternalStore } from 'react';
import type { ReactNode, ReactElement } from 'react';
import * as api from './account/restApi';
import type { Credentials, LoginState, RegistrationStatus } from '.';
import { SessionController, SessionContext } from './sessionController';
import { AccountActionsContext } from './account/AccountActionsContext';
import type { AccountActions, SignUpResult } from './account/AccountActionsContext';

/**
 * Provides session state and account actions to the application subtree.
 * Mount once above routes and components that use useSession or useSignOut.
 * Checks the server on mount and whenever the document becomes visible again.
 *
 * @param children Application content sharing this session.
 */
export function SessionProvider({ children }: { children: ReactNode }): ReactElement {
  const [controller] = useState(() => new SessionController(api.getLoginState));
  const [actions] = useState<AccountActions>(() => {
    async function login(credentials: Credentials, setIdentity: (state: LoginState) => void): Promise<LoginState> {
      await api.login(credentials);
      const state = await api.getLoginState();
      if (state.state === 'ANONYMOUS') throw new Error('Unable to confirm your sign-in. Please log in again.');
      setIdentity(state);
      return state;
    }

    return {
      signIn: (credentials): Promise<LoginState> => controller.mutate(setIdentity => login(credentials, setIdentity)),
      signUp: (registration): Promise<SignUpResult> => controller.mutate(async setIdentity => {
        await api.registerAccount(registration);
        try {
          const state = await login(registration, setIdentity);
          return { outcome: state.state === 'REGISTRATION_PENDING' ? 'confirmation-required' : 'signed-in' };
        } catch (error) {
          return { outcome: 'login-required', error: error instanceof Error ? error.message : 'Unable to sign in.' };
        }
      }),
      signOut: (): Promise<void> => controller.mutate(async setIdentity => {
        await api.logout();
        setIdentity({ state: 'ANONYMOUS' });
      }),
      confirm: (token): Promise<void> => controller.mutate(async setIdentity => {
        setIdentity(await api.confirmRegistration(token));
      }),
      resend: (userId): Promise<RegistrationStatus> => controller.mutate(() => api.resendConfirmation(userId)),
    };
  });
  const session = useSyncExternalStore(controller.subscribe, controller.getSnapshot, controller.getSnapshot);

  useEffect(() => {
    void controller.refresh();
    function refreshOnVisible() {
      if (document.visibilityState === 'visible') void controller.refresh();
    }
    document.addEventListener('visibilitychange', refreshOnVisible);
    return () => {
      controller.cancelRefresh();
      document.removeEventListener('visibilitychange', refreshOnVisible);
    };
  }, [controller]);

  return <SessionContext.Provider value={session}>
    <AccountActionsContext.Provider value={actions}>
      {children}
    </AccountActionsContext.Provider>
  </SessionContext.Provider>;
}
