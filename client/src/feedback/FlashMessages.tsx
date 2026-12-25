import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import { useLocation } from 'react-router';

type Flash = { text: string; tone: 'notice' | 'error-message' };
const FlashContext = createContext<{
  message: Flash | null;
  publish: (text: string, tone?: Flash['tone']) => void;
  dismiss: () => void;
} | null>(null);

/** A flash survives one navigation and is dismissed explicitly or on the following navigation. */
export function FlashMessages({ children }: { children: ReactNode }) {
  const location = useLocation();
  const [message, setMessage] = useState<Flash | null>(null);
  const navigation = useRef({ key: location.key, remaining: 0 });

  useEffect(() => {
    if (navigation.current.key === location.key) return;
    navigation.current.key = location.key;
    if (navigation.current.remaining > 0) navigation.current.remaining--;
    else setMessage(null);
  }, [location.key]);

  const publish = useCallback((text: string, tone: Flash['tone'] = 'notice') => {
    navigation.current = { key: location.key, remaining: 1 };
    setMessage({ text, tone });
  }, [location.key]);

  return <FlashContext.Provider value={{ message, publish, dismiss: () => setMessage(null) }}>
    {children}
  </FlashContext.Provider>;
}

export function FlashMessageHost() {
  const context = useContext(FlashContext);
  if (!context?.message) return null;
  const { message, dismiss } = context;
  return <div className={message.tone} role={message.tone === 'notice' ? 'status' : 'alert'}>
    {message.text} <button className="text-button" onClick={dismiss}>Dismiss</button>
  </div>;
}

export function useFlashMessage() {
  const context = useContext(FlashContext);
  if (!context) throw new Error('useFlashMessage must be used within FlashMessages');
  return context.publish;
}
