import { useCallback, useEffect, useRef, useState } from 'react';
import { useLocation } from 'react-router';

function signInError(code) {
  switch (code) {
    case 'INVALID_CREDENTIALS':
      return 'The email address or password is incorrect. Please try again.';
    case 'INVALID_CSRF_TOKEN':
      return 'Your session changed. Choose Sign in again to refresh it.';
    case 'AUTHENTICATION_UNAVAILABLE':
      return 'Sign-in is temporarily unavailable. Please try again later.';
    case 'SESSION_BUSY':
      return 'Another request is in progress. Please try again when it finishes.';
    case 'INVALID_REQUEST':
      return 'Check your email and password and try again.';
  }
}

function restored(previous, studentId) {
  if (studentId) {
    const replaced = previous.studentId && previous.studentId !== studentId;
    const changed = replaced || previous.phase === 'guest' || previous.conflict;
    const notice = changed ? 'changed' : previous.notice;
    return { phase: 'active', studentId, notice };
  }
  if (previous.studentId) return { phase: 'guest', notice: 'expired' };
  if (previous.uncertain === 'sign-out' || previous.phase === 'signedOut') return { phase: 'signedOut' };
  return { phase: 'guest', notice: previous.notice };
}

export default function useSession(api, enabled) {
  const { pathname } = useLocation();
  const previousPath = useRef(pathname);
  const [state, setState] = useState({ phase: 'checking' });
  const read = useRef(null);
  const writing = useRef(false);

  const check = useCallback(async () => {
    if (writing.current || read.current) return;
    const controller = new AbortController();
    read.current = controller;
    setState((current) => current.phase === 'unknown' ? { ...current, phase: 'checking' } : current);
    try {
      const { studentId } = await api.getSession(controller.signal);
      if (!controller.signal.aborted) setState((current) => restored(current, studentId));
    } catch (error) {
      if (controller.signal.aborted) return;
      if (error.code === 'AUTHENTICATION_REQUIRED') {
        setState((current) => restored(current, null));
      } else {
        // A lost response tells us nothing about the server's session.
        setState((current) => ({ phase: 'unknown', uncertain: current.uncertain }));
      }
    } finally {
      if (read.current === controller) read.current = null;
    }
  }, [api]);

  useEffect(() => {
    if (!enabled) return;
    function onReturn(event) {
      if (event.type === 'pageshow' && !event.persisted) return;
      if (!document.hidden) void check();
    }
    void check();
    window.addEventListener('focus', onReturn);
    window.addEventListener('pageshow', onReturn);
    document.addEventListener('visibilitychange', onReturn);
    return () => {
      read.current?.abort();
      read.current = null;
      window.removeEventListener('focus', onReturn);
      window.removeEventListener('pageshow', onReturn);
      document.removeEventListener('visibilitychange', onReturn);
    };
  }, [check, enabled]);

  useEffect(() => {
    const moved = previousPath.current !== pathname;
    previousPath.current = pathname;
    // Consume the redirect once. Leaving /login must still allow guest access.
    if (state.phase === 'signedOut' && pathname === '/login') {
      setState((current) => current.phase === 'signedOut' ? { phase: 'guest', notice: 'signedOut' } : current);
      return;
    }
    if (!enabled || !moved) return;
    if (state.phase === 'active') void check();
    if (state.phase === 'guest') {
      setState((current) => current.notice ? { ...current, notice: undefined } : current);
    }
  }, [check, enabled, pathname, state.phase]);

  const invalidate = useCallback((code) => {
    if (writing.current) return;
    read.current?.abort();
    read.current = null;
    if (code === 'SESSION_CHANGED') {
      setState({ phase: 'checking', conflict: true });
      void check();
    } else {
      setState({ phase: 'guest', notice: 'expired' });
    }
  }, [check]);

  async function change(credentials) {
    if (writing.current) return;
    // Even a response already on its way must not undo a newer login or logout.
    writing.current = true;
    read.current?.abort();
    read.current = null;
    setState((current) => ({ ...current, phase: credentials ? 'signingIn' : 'signingOut', notice: undefined }));
    try {
      if (credentials) {
        const { studentId } = await api.signIn(credentials);
        setState({ phase: 'active', studentId });
      } else {
        await api.signOut();
        setState({ phase: 'signedOut' });
      }
      return;
    } catch (error) {
      const message = credentials && signInError(error.code);
      if (message) {
        setState({ phase: 'guest' });
        return message;
      }
      if (!credentials || error.code !== 'ALREADY_SIGNED_IN') {
        setState({ phase: 'unknown', uncertain: credentials ? 'sign-in' : 'sign-out' });
        return;
      }
    } finally {
      writing.current = false;
    }
    // Another tab signed in first. Read the current identity, without another POST.
    setState({ phase: 'checking', conflict: true });
    return check();
  }

  return { ...state, check, invalidate, signIn: change, signOut: () => change() };
}
