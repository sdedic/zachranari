import { useEffect, useState } from 'react';
import { AccountError } from '..';
import { getRegistrationStatus } from './restApi';
import type { RegistrationStatus } from '..';
import { useAccountActions } from './AccountActionsContext';
import { useSession } from '..';
import { useSubmission } from '../../feedback/useSubmission';

export function useRegistrationConfirmation() {
  const { auth, refresh } = useSession();
  const actions = useAccountActions();
  const [registration, setRegistration] = useState<RegistrationStatus | null>(null);
  const [loadingError, setLoadingError] = useState('');
  const [attempt, setAttempt] = useState(0);
  const submission = useSubmission();
  const userId = auth?.state === 'REGISTRATION_PENDING' ? auth.userId : undefined;

  useEffect(() => {
    setRegistration(null);
    setLoadingError('');
    if (!userId) return;
    let active = true;
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 10000);
    void getRegistrationStatus(userId, controller.signal).then(status => {
      if (active) setRegistration(status);
    }).catch(error => {
      if (!active) return;
      setLoadingError(error instanceof Error ? error.message : 'Unable to load confirmation details.');
      if (error instanceof AccountError && error.status === 401) void refresh();
    }).finally(() => clearTimeout(timer));
    return () => { active = false; controller.abort(); clearTimeout(timer); };
  }, [userId, attempt, refresh]);

  async function perform(action: () => Promise<void>) {
    await submission.run(async () => {
      try {
        await action();
      } catch (error) {
        if (error instanceof AccountError && error.registration) {
          setRegistration(error.registration);
          setLoadingError('');
        }
        throw error;
      }
    });
  }

  return {
    registration, loadingError,
    busy: submission.busy, error: submission.error, notice: submission.notice,
    retry: () => setAttempt(value => value + 1),
    confirm: (token: string, onSuccess: () => void) => perform(async () => {
      await actions.confirm(token);
      onSuccess();
    }),
    resend: () => perform(async () => {
      if (!userId) return;
      setRegistration(await actions.resend(userId));
      setLoadingError('');
      submission.setNotice('A new confirmation email is queued. Use the latest code.');
    }),
  };
}
