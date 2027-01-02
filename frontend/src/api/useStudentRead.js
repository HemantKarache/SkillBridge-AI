import { useEffect, useState } from 'react';

// Share cancellation, account checks and tab refreshes across read-only views.
export default function useStudentRead(read, { studentId, invalidate }, saving) {
  const [result, setResult] = useState(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (!studentId || saving) return;
    let pending;
    async function refresh(event) {
      if (event && (document.hidden || (event.type === 'pageshow' && !event.persisted))) return;
      pending?.abort();
      pending = new AbortController();
      const { signal } = pending;
      setResult(null);
      try {
        const data = await read(signal, studentId);
        if (!signal.aborted) setResult({ data });
      } catch (error) {
        if (signal.aborted) return;
        if (error.status === 401 || ['ACCOUNT_NOT_FOUND', 'SESSION_CHANGED'].includes(error.code)) return invalidate(error.code);
        setResult({ failed: true });
      }
    }

    void refresh();
    window.addEventListener('focus', refresh);
    window.addEventListener('pageshow', refresh);
    document.addEventListener('visibilitychange', refresh);
    return () => {
      pending?.abort();
      window.removeEventListener('focus', refresh);
      window.removeEventListener('pageshow', refresh);
      document.removeEventListener('visibilitychange', refresh);
    };
  }, [read, studentId, invalidate, saving, attempt]);

  return { result, retry: () => setAttempt((value) => value + 1) };
}
