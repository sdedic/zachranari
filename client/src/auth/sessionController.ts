import { createContext } from 'react';
import type { LoginState, Session } from '.';

export const SessionContext = createContext<Session | null>(null);

/** Private owner of identity. Account mutations invalidate older session reads. */
export class SessionController {
  private readonly load: (signal: AbortSignal) => Promise<LoginState>;
  private readonly listeners = new Set<() => void>();
  private revision = 0;
  private operation = false;
  private request: AbortController | undefined;
  private snapshot: Session;

  constructor(load: (signal: AbortSignal) => Promise<LoginState>) {
    this.load = load;
    this.snapshot = { auth: null, loading: true, error: '', refresh: this.refresh };
  }

  getSnapshot = (): Session => this.snapshot;

  subscribe = (listener: () => void): (() => void) => {
    this.listeners.add(listener);
    return () => { this.listeners.delete(listener); };
  };

  private update(patch: Partial<Pick<Session, 'auth' | 'loading' | 'error'>>): void {
    this.snapshot = { ...this.snapshot, ...patch };
    this.listeners.forEach(listener => listener());
  }

  cancelRefresh(): void {
    this.revision++;
    this.request?.abort();
  }

  refresh = async (): Promise<void> => {
    if (this.operation) return;
    this.cancelRefresh();
    const currentRevision = this.revision;
    const controller = new AbortController();
    this.request = controller;
    const timer = setTimeout(() => controller.abort(), 10000);
    this.update({ loading: true, error: '' });
    try {
      const auth = await this.load(controller.signal);
      if (currentRevision === this.revision) this.update({ auth, loading: false, error: '' });
    } catch {
      if (currentRevision === this.revision) {
        this.update({ loading: false, error: 'We could not check your sign-in. Please try again.' });
      }
    } finally {
      clearTimeout(timer);
    }
  };

  async mutate<T>(action: (setIdentity: (auth: LoginState) => void) => Promise<T>): Promise<T> {
    if (this.operation) throw new Error('Another account operation is in progress. Please try again.');
    this.operation = true;
    this.cancelRefresh();
    this.update({ loading: false });
    let identityUpdated = false;
    let completed = false;
    try {
      const result = await action(auth => {
        identityUpdated = true;
        this.update({ auth, loading: false, error: '' });
      });
      completed = true;
      return result;
    } finally {
      this.operation = false;
      // Failed operations can still change server identity or interrupt bootstrap.
      if (!identityUpdated && (!completed || this.snapshot.auth === null)) void this.refresh();
    }
  }
}
