import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { Check } from 'lucide-react';
import { Link } from 'react-router';
import Alert from '../../components/ui/Alert.jsx';
import Button from '../../components/ui/Button.jsx';
import Dialog from '../../components/ui/Dialog.jsx';
import GoalFields, { useToday } from '../profile/GoalFields.jsx';
import { fieldMessages, goalErrors, goalPayload } from '../profile/goalRules.js';
import { dateLabel, ProposedSchedule, scheduleSummary } from './Exercises.jsx';

function PreviewIssue({ issue, hasPlan, reset, retry, conflict }) {
  const { code, blockedExercises = [] } = issue;
  if (code === 'CATALOGUE_UNAVAILABLE') {
    return (
      <Alert variant="error" className="wrap-anywhere rounded-control border border-divider p-4">
        <p className="font-bold">Schedule preview unavailable</p>
        {blockedExercises.length ? (
          <>
            <p className="mt-2 text-ink">Some exercises depend on each other in a loop. These exercises are blocked.</p>
            <ul className="my-2 list-disc pl-5 text-ink">
              {blockedExercises.map((title, index) => <li key={index}><bdi>{title}</bdi></li>)}
            </ul>
          </>
        ) : <p className="mt-2 text-ink">The exercise catalogue is temporarily unavailable.</p>}
        <p className="mt-2 text-muted">
          {hasPlan ? 'Your saved plan and progress are unchanged. Choose Cancel to return to your plan.'
            : 'Your saved goal is unchanged.'}
        </p>
        <Button variant="secondary" className="mt-3 text-ink" onClick={retry}>Retry preview</Button>
      </Alert>
    );
  }
  if (code === 'JOB_REVIEW_REQUIRED' || code === 'GOAL_REQUIRED') {
    return code === 'JOB_REVIEW_REQUIRED'
      ? <Alert variant="warning">Confirm at least one required skill first. <Link className="font-bold underline" to="/job">Review target job</Link></Alert>
      : <Alert variant="warning">Save a goal first. <Link className="font-bold underline" to="/profile#study-goal">Set up study goal</Link></Alert>;
  }
  if (code === 'INVALID_DEFERRAL') {
    return <Alert variant="warning">The saved deferrals no longer match the exercises.
      <Button variant="secondary" className="mt-3" onClick={reset}>Preview without deferrals</Button></Alert>;
  }
  if (code === 'PLAN_CONFLICT' || code === 'INVALID_REVISION') {
    return <Alert variant="warning">Your plan or goal changed in another tab.
      <Button variant="secondary" className="mt-3" onClick={conflict}>Load latest plan</Button></Alert>;
  }
  return (
    <Alert variant="error">
      <p className="font-bold">{code === 'INVALID_CSRF_TOKEN'
        ? 'Your session changed. Try a fresh preview.' : 'We couldn’t calculate a preview.'}</p>
      <p className="mt-2 text-ink">Your edits are still here. Once the preview loads, use Defer or Include beside an exercise.</p>
      {code === 'PREVIEW_FAILED' && issue.reference && (
        <p className="mt-2 text-sm text-muted">Error reference <code className="select-all">{issue.reference}</code></p>
      )}
      <Button variant="secondary" className="mt-3 text-ink" onClick={retry}>Retry preview</Button>
    </Alert>
  );
}

export default function PlanReview({ api, studentId, model, draftGoal, saving }) {
  const { data: { plan, goal }, close, conflict, onSessionError, save } = model;
  const [draft, setDraft] = useState(() => ({
    values: draftGoal ?? { ...goal, dailyMinutes: String(goal.dailyMinutes) },
    deferred: plan?.unscheduled.filter((item) => item.reason === 'DEFERRED').map((item) => item.task.taskId) ?? [],
  }));
  const summary = useRef(null);
  const schedule = useRef(null);
  const pendingTask = useRef(null);
  const [result, setResult] = useState(null);
  const today = useToday(draft.values.timeZone.trim());
  const request = useMemo(() => {
    const settings = goalPayload(draft.values, goal.goalRev);
    return { settings, errors: goalErrors(settings), deferred: draft.deferred, today };
  }, [draft, goal.goalRev, today]);
  // A field edit invalidates the old ID immediately, including during the debounce.
  const current = result?.request === request ? result : null;
  const proposed = current?.proposal?.plan;
  const canDefer = proposed?.days.some((day) => day.tasks.length > 0)
    || proposed?.unscheduled.some((item) => item.reason !== 'DEFERRED');
  const errors = current?.fields ?? request.errors;
  const invalid = Object.keys(errors).length > 0;

  useEffect(() => {
    if (Object.keys(request.errors).length) return;
    const controller = new AbortController();
    const { signal } = controller;
    const timer = setTimeout(async () => {
      try {
        const proposal = await api.previewPlan({ goal: request.settings, deferred: request.deferred }, studentId, signal);
        if (signal.aborted) return;
        if (proposal.plan.planRev !== (plan?.planRev ?? 0) ||
            proposal.plan.progressRev !== (plan?.progressRev ?? 0)) {
          setResult({ request, code: 'PLAN_CONFLICT' });
        } else {
          setResult({ request, proposal });
        }
      } catch (error) {
        if (signal.aborted || onSessionError(error)) return;
        if (error.code === 'INVALID_GOAL' && error.fields?.length) {
          setResult({ request, fields: Object.fromEntries(error.fields.map((name) => [name, fieldMessages[name]])) });
        } else {
          setResult({ request, code: error.code ?? 'UNKNOWN', blockedExercises: error.blockedExercises,
            reference: error.reference });
        }
      }
    }, 250);
    return () => { clearTimeout(timer); controller.abort(); };
  }, [request, api, studentId, plan, onSessionError]);

  // The preview removes its controls while recalculating. Keep a stable place
  // in the dialog and only follow a moved exercise if the student stayed there.
  function recalculate(deferred, taskId = null) {
    pendingTask.current = taskId;
    summary.current.focus();
    setDraft({ ...draft, deferred });
  }

  useLayoutEffect(() => {
    if (!current || !pendingTask.current) return;
    const taskId = pendingTask.current;
    pendingTask.current = null;
    if (document.activeElement !== summary.current) return;
    const buttons = schedule.current.querySelectorAll('button[data-task-id]');
    Array.from(buttons).find((button) => button.dataset.taskId === taskId)?.focus();
  }, [current]);

  function toggle(id) {
    const next = draft.deferred.includes(id) ? draft.deferred.filter((key) => key !== id) : [...draft.deferred, id];
    recalculate(next, id);
  }

  return (
    <Dialog className="plan-dialog" title={plan ? 'Review schedule' : 'Preview study plan'} close={close} saving={saving} wide actions={
      <>
        <span className="mr-auto hidden text-sm text-muted fields:block">
          {current?.code ? 'No changes have been saved.' : 'Confirm to save this goal and schedule together.'}
        </span>
        <Button variant="secondary" className="w-auto px-4" disabled={saving} onClick={close}>Cancel</Button>
        <Button className="w-auto px-4" disabled={!current?.proposal || saving} onClick={() => save(current.proposal)}>
          <Check size={17} aria-hidden="true" /> {saving ? 'Saving…' : 'Confirm plan'}
        </Button>
      </>
    }>
      <div className="grid items-start gap-6 split:grid-cols-[minmax(0,0.9fr)_minmax(0,1.1fr)]">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center justify-between gap-x-4">
            <p className="eyebrow">Study settings</p>
            <button type="button" className="text-link text-sm split:hidden"
              onClick={() => summary.current.focus()}>{current?.code ? 'See issue ↓' : 'See schedule ↓'}</button>
          </div>
          <p className="mt-2 mb-4 text-sm text-muted">
            Saved goal · {goal.dailyMinutes} min per day through {dateLabel(goal.deadline)} ({goal.timeZone}).
            {' '}Changes apply only when you confirm.
          </p>
          <fieldset className="min-w-0" disabled={saving}>
            <GoalFields values={draft.values} errors={errors} today={today} minutes={request.settings.dailyMinutes}
              update={(name, value) => {
                pendingTask.current = null;
                setDraft({ ...draft, values: { ...draft.values, [name]: value } });
              }} />
          </fieldset>
          {canDefer && (
            <p className="mt-4 text-sm text-muted">Defer an exercise to keep it off the schedule. It will still count towards progress.</p>
          )}
        </div>
        <div ref={schedule} className="min-w-0">
          <h3 ref={summary} tabIndex={-1} className="eyebrow mb-3 scroll-mt-5">Proposed schedule</h3>
          {proposed && Boolean(plan?.missed.length) && (
            <Alert variant="warning" className="mb-3 text-sm">You missed {plan.missed.length} {plan.missed.length === 1 ? 'exercise' : 'exercises'}.
              {' '}Review the new dates before confirming.</Alert>
          )}
          <p role="status" aria-atomic="true" className={proposed ? 'mb-3 text-sm font-bold' : 'text-muted'}>
            {invalid ? 'Correct the highlighted settings to preview your schedule.'
              : proposed ? scheduleSummary(proposed) : !current ? 'Calculating your schedule…' : null}
            {proposed?.completed.length > 0 && ' · ' + proposed.completed.length + ' completed'}
          </p>
          {current?.code && <PreviewIssue issue={current} hasPlan={Boolean(plan)} conflict={conflict}
            retry={() => recalculate(draft.deferred)} reset={() => recalculate([])} />}
          {proposed && (
            <fieldset className="min-w-0" disabled={saving}>
              <ProposedSchedule proposal={current.proposal} toggle={toggle} />
            </fieldset>
          )}
        </div>
      </div>
    </Dialog>
  );
}
