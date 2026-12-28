import { useCallback, useEffect, useRef, useState } from 'react';
import { useMatch } from 'react-router';

function sessionError(error) {
  return error.status === 401 || error.code === 'SESSION_CHANGED';
}

// This hook lives with the identity-keyed screens. A draft survives in-app
// navigation but cannot be reused by the next signed-in student.
export default function useSavedEditor(session, {
  read, write, editable, isDirty, readError, saveError, success, path = '/profile',
}) {
  const { studentId, invalidate } = session;
  const viewing = Boolean(useMatch(path)) && session.phase === 'active';
  const [state, setState] = useState({ phase: 'loading' });
  const saving = useRef(false);
  const mounted = useRef(false);
  const { phase, saved } = state;
  const dirty = Boolean(saved && isDirty(state));

  useEffect(() => {
    mounted.current = true;
    return () => { mounted.current = false; };
  }, []);

  useEffect(() => {
    if (!viewing) {
      if (phase === 'ready' && !dirty) setState({ phase: 'loading' });
      return;
    }
    if (phase !== 'loading' && phase !== 'reviewing') return;
    const controller = new AbortController();
    const { signal } = controller;
    async function load() {
      try {
        const latest = await read(signal, studentId);
        if (signal.aborted) return;
        if (phase === 'reviewing') {
          setState((current) => ({ ...current, phase: 'compare', latest, issue: '' }));
        } else {
          setState(editable(latest));
        }
      } catch (error) {
        if (signal.aborted) return;
        if (sessionError(error)) return invalidate(error.code);
        const next = phase === 'loading' ? 'failed' : 'blocked';
        setState((current) => ({ ...current, phase: next, issue: readError(error) }));
      }
    }
    void load();
    return () => controller.abort();
  }, [dirty, editable, invalidate, phase, read, readError, studentId, viewing]);

  const edit = useCallback((changes) => {
    setState((current) => ({
      ...current, note: '', issue: '', errors: {},
      ...(typeof changes === 'function' ? changes(current) : changes),
    }));
  }, []);

  async function save(payload, pending = {}) {
    if (saving.current || phase !== 'ready') return;
    saving.current = true;
    edit({ phase: 'saving', ...pending });
    try {
      const result = await write(payload, studentId);
      if (mounted.current) setState({ ...editable(result), note: success });
    } catch (error) {
      if (!mounted.current) return;
      if (sessionError(error)) return invalidate(error.code);
      edit({ phase: 'ready', ...saveError(error) });
    } finally {
      saving.current = false;
    }
  }

  return {
    state, dirty, edit, save,
    discard: () => setState(editable(saved)),
    useLatest: () => setState(editable(state.latest)),
    keepDraft: () => edit({ saved: state.latest, latest: undefined, phase: 'ready' }),
  };
}
