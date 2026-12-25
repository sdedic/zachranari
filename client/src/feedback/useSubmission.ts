import { useRef, useState } from 'react';

/** Feedback and duplicate-submit protection belong to one mounted form or workflow. */
export function useSubmission() {
  const active = useRef(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  async function run(action: () => Promise<void>) {
    if (active.current) return;
    active.current = true;
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await action();
    } catch (error) {
      setError(error instanceof Error ? error.message : 'Unable to complete your request. Please try again.');
    } finally {
      active.current = false;
      setBusy(false);
    }
  }

  return { busy, error, notice, setNotice, run };
}
