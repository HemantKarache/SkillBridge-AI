import { useCallback, useEffect, useRef, useState } from 'react';
import { useLocation } from 'react-router';
import { localDay } from '../../calendar.js';

function sessionLost(error, invalidate) {
  if (error.status !== 401 && !['ACCOUNT_NOT_FOUND', 'SESSION_CHANGED'].includes(error.code)) return false;
  invalidate(error.code);
  return true;
}

function recovery(error, approving) {
  if (error.code === 'CATALOGUE_UNAVAILABLE') {
    return approving
      ? 'The exercise catalogue is unavailable. Your changes weren’t saved. Open a new preview later.'
      : 'The exercise catalogue is unavailable. Check your progress before trying again.';
  }
  if (error.code === 'PLAN_CONFLICT' || error.code === 'TASK_NOT_FOUND') {
    return 'Your plan changed or the preview expired. Review the latest plan before trying again.';
  }
  if (error.code === 'INVALID_CSRF_TOKEN') return 'Your session changed. Please try again.';
  return approving
    ? 'We couldn’t confirm the save. Check the latest plan before creating another preview.'
    : 'We couldn’t confirm completion. Check your completed exercises before trying again.';
}

export default function usePlan({ api, session, goalEditor, waiting, saving, setSaving, autoReview = true }) {
  const { studentId, invalidate } = session;
  const { hash } = useLocation();
  const [data, setData] = useState(null);
  const [dialog, setDialog] = useState(null);
  const [message, setMessage] = useState(null);
  const [attempt, setAttempt] = useState(0);
  const writing = useRef(false);
  const mounted = useRef(false);
  const firstVisit = useRef(true);
  const draftRevision = autoReview && hash === '#review-goal' && goalEditor.dirty && goalEditor.state.needsPlan
    ? goalEditor.state.saved.goalRev : null;
  const reload = useCallback(() => setAttempt((n) => n + 1), []);
  const close = () => setDialog(null);

  useEffect(() => {
    mounted.current = true;
    return () => { mounted.current = false; };
  }, []);

  // Keep reads separate from proposals. Visibility events must never replace an open review.
  useEffect(() => {
    if (!studentId || waiting || saving) return;
    const controller = new AbortController();
    const { signal } = controller;
    async function load() {
      setData(null);
      try {
        const plan = await api.getPlan(signal, studentId);
        if (signal.aborted) return;
        const goal = plan?.goal ?? await api.getGoal(signal, studentId);
        if (signal.aborted) return;
        setData({ plan, goal });
        if (autoReview && firstVisit.current) {
          firstVisit.current = false;
          if (draftRevision !== null && plan) {
            if (draftRevision === goal.goalRev) setDialog({ review: true, useDraft: true });
            else setMessage({ passive: true, warning: 'The saved goal changed. Return to My profile to review your edits.' });
          } else if (plan?.missed.length && plan.today <= goal.deadline) setDialog({ review: true });
        }
      } catch (error) {
        if (!signal.aborted && !sessionLost(error, invalidate)) {
          setData({ failed: true, catalogueUnavailable: error.code === 'CATALOGUE_UNAVAILABLE' });
        }
      }
    }
    void load();
    return () => controller.abort();
  }, [api, studentId, invalidate, waiting, saving, attempt, draftRevision, autoReview]);

  // A second tab can change the goal between the profile save and the plan read.
  // Preserve this tab's edits and use the profile's existing comparison flow.
  const { state: draft, edit } = goalEditor;
  const latest = data?.goal;
  useEffect(() => {
    if (autoReview && !saving && !waiting && latest && draft.needsPlan && draft.saved.goalRev !== latest.goalRev) {
      edit({ phase: 'compare', latest, needsPlan: false });
    }
  }, [latest, draft.needsPlan, draft.saved, edit, saving, waiting, autoReview]);

  const zone = data?.goal?.timeZone;
  useEffect(() => {
    if (dialog || !zone || saving) return;
    function refresh(event) {
      if (!document.hidden && (event.type !== 'pageshow' || event.persisted)) reload();
    }
    let lastDay = localDay(zone);
    const timer = setInterval(() => {
      const date = localDay(zone);
      if (date && date !== lastDay) {
        lastDay = date;
        firstVisit.current = true;
        reload();
      }
    }, 60_000);
    window.addEventListener('focus', refresh);
    window.addEventListener('pageshow', refresh);
    document.addEventListener('visibilitychange', refresh);
    return () => {
      clearInterval(timer);
      window.removeEventListener('focus', refresh);
      window.removeEventListener('pageshow', refresh);
      document.removeEventListener('visibilitychange', refresh);
    };
  }, [dialog, zone, saving, reload]);

  function conflict() {
    close();
    setMessage({ warning: 'Your inputs changed. Review the latest plan and open a fresh preview.' });
    reload();
  }

  // A receipt is not a new schedule. Re-read after each write, including an uncertain outcome.
  async function save(proposal) {
    if (writing.current || saving) return;
    writing.current = true;
    setSaving(true);
    setMessage(null);
    try {
      if (proposal) {
        const saved = await api.approvePlan(proposal, studentId);
        if (dialog.useDraft) goalEditor.acceptApproved(saved.goal);
        if (mounted.current) setMessage({ note: 'Study plan saved.' });
      } else {
        await api.completeTask(dialog.task.taskId, studentId);
        if (mounted.current) setMessage({ note: 'Exercise completed. Your profile skills are unchanged.' });
      }
    } catch (error) {
      if (mounted.current && !sessionLost(error, invalidate)) {
        setMessage({ warning: recovery(error, Boolean(proposal)) });
      }
    } finally {
      writing.current = false;
      setSaving(false);
      if (mounted.current) {
        close();
        setData(null);
        reload();
      }
    }
  }

  const onSessionError = useCallback((error) => sessionLost(error, invalidate), [invalidate]);
  return { data, dialog, message, open: setDialog, close, save, reload, conflict, onSessionError };
}
