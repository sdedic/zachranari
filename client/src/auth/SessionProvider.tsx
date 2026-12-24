import { useState } from 'react';
import type { ReactNode } from 'react';
import { useAuthentication } from './useAuthentication';
import { SessionContext } from './SessionContext';

export function SessionProvider({ children }: { children: ReactNode }) {
  const session = useAuthentication();
  const [pageBusy, setPageBusy] = useState(false);

  return <SessionContext.Provider value={{ ...session, busy: session.busy || pageBusy, setPageBusy }}>
    {children}
  </SessionContext.Provider>;
}
