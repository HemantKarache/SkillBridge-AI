import { useEffect, useRef, useState } from 'react';
import { useMatch } from 'react-router';
import { educationText, sameProfile, skillText } from './profileRules.js';

function editable(saved) {
  return {
    phase: 'ready', saved, education: saved.education ?? '', skills: saved.skills,
    input: '', editing: null, errors: {},
  };
}

function sessionError(error) {
  return error.status === 401 || error.code === 'SESSION_CHANGED';
}

function readError(error) {
  if (error.code === 'PROFILE_NOT_FOUND') return 'Your account has no profile. Please contact support.';
  return 'We couldn’t load your profile. Check your connection and try again.';
}

function saveError(error) {
  switch (error.code) {
    case 'PROFILE_CONFLICT':
    case 'INVALID_REVISION':
      return { phase: 'blocked', issue: 'Your saved profile changed. Review the latest version before saving again.' };
    case 'INVALID_CSRF_TOKEN':
      return { issue: 'Your session changed. Save again to refresh it.' };
    case 'INVALID_EDUCATION':
      return { errors: { education: 'Enter a single line of up to 400 characters.' } };
    case 'INVALID_SKILLS':
      return { issue: 'Check your skill names. Use up to 100 skills with 160 characters each.' };
    case 'SESSION_BUSY':
      return { issue: 'A session change is in progress. Try again when it finishes.' };
    case 'PROFILE_NOT_FOUND':
      return { issue: readError(error) };
    default:
      return { phase: 'blocked', issue: 'We couldn’t confirm the save. Review the latest version before trying again.' };
  }
}

// This hook lives with the identity-keyed screens. A draft survives in-app
// navigation but cannot be reused by the next signed-in student.
export default function useStudentProfile(api, session) {
  const { studentId, invalidate } = session;
  const viewing = Boolean(useMatch('/profile')) && session.phase === 'active';
  const [state, setState] = useState({ phase: 'loading' });
  const saving = useRef(false);
  const mounted = useRef(false);
  const { phase, saved, education, skills, input, editing } = state;
  const dirty = Boolean(saved && (editing !== null || skillText(input) || !sameProfile(saved, education, skills)));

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
        const latest = await api.getProfile(signal, studentId);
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
  }, [api, dirty, invalidate, phase, studentId, viewing]);

  function edit(changes) {
    setState((current) => ({ ...current, note: '', issue: '', errors: {}, ...changes }));
  }

  async function save(names) {
    if (saving.current || phase !== 'ready') return;
    saving.current = true;
    edit({ phase: 'saving', skills: names, input: '', editing: null });
    try {
      const result = await api.saveProfile({
        education: educationText(education) || null, skills: names, profileRev: saved.profileRev,
      }, studentId);
      if (mounted.current) setState({ ...editable(result), note: 'Profile saved.' });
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
