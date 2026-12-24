import { createContext } from 'react';
import type { Dispatch, SetStateAction } from 'react';
import type { useAuthentication } from './useAuthentication';

export type Session = ReturnType<typeof useAuthentication> & {
  setPageBusy: Dispatch<SetStateAction<boolean>>;
};

export const SessionContext = createContext<Session | null>(null);
