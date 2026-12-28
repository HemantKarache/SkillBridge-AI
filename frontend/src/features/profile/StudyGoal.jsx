import { useEffect, useRef, useState } from 'react';
import { CircleCheck, LoaderCircle, Save } from 'lucide-react';
import { deviceZone, localDay, studyDays } from '../../calendar.js';
import Alert from '../../components/ui/Alert.jsx';
import Button from '../../components/ui/Button.jsx';
import Card from '../../components/ui/Card.jsx';
import TextField from '../../components/ui/TextField.jsx';
import DailyTime from './DailyTime.jsx';
import { goalErrors, goalPayload } from './goalRules.js';
import { formatTime } from './studyTime.js';

function TimeZone({ value, error, onChange }) {
  const [options, setOptions] = useState([]);
  function suggest() {
    if (options.length) return;
    const zones = Intl.supportedValuesOf?.('timeZone') ?? [];
    setOptions([...new Set([deviceZone(), 'UTC', 'Asia/Kolkata', ...zones])]);
  }
  return (
    <div className="min-w-0">
      <TextField
        label="Time zone" value={value} onChange={onChange} error={error}
        list="goal-zones" placeholder="Asia/Kolkata" onFocus={suggest}
        spellCheck={false} autoCapitalize="none"
      />
      <datalist id="goal-zones">
        {options.map((name) => <option key={name} value={name} />)}
      </datalist>
    </div>
  );
}

function Budget({ days, minutes }) {
  return (
    <Card variant="summary" aria-live="polite" aria-atomic="true"
      className="mt-5 flex flex-wrap items-center justify-between gap-2 px-4 py-3.5">
      <div>
        <strong>Available study time</strong>
        <span className="block text-caption text-muted">
          {days && minutes ? days + (days === 1 ? ' day' : ' days') + ' × ' + minutes + ' min'
            : 'Check the deadline, time zone and minutes.'}
        </span>
      </div>
      <b className="text-xl tracking-tight text-action">{days && minutes ? formatTime(days * minutes) : '—'}</b>
    </Card>
  );
}

function GoalReview({ editor }) {
  const { state: { phase, latest }, edit, useLatest, keepDraft } = editor;
  if (phase !== 'compare') {
    return (
      <Button className="mt-4" disabled={phase === 'reviewing'} onClick={() => edit({ phase: 'reviewing' })}>
        {phase === 'reviewing' ? 'Loading latest goal…' : 'Review latest goal'}
      </Button>
    );
  }
  return (
    <div className="mt-5 rounded-panel bg-summary p-4 text-sm wrap-anywhere">
      <h3 className="font-bold">Latest saved study goal</h3>
      {latest.goalRev ? (
        <div className="my-2">
          <p>{latest.targetRole}</p>
          <p>Through {latest.deadline} · {latest.timeZone}</p>
          <p>{latest.dailyMinutes} min per day</p>
        </div>
      ) : <p className="my-2">No study goal has been saved.</p>}
      <p role="status" className="mb-3 text-muted">
        Compare this with your draft above. If you keep your draft, you can edit it before saving again.
      </p>
      <div className="grid gap-2 card:grid-cols-2">
        <Button variant="secondary" onClick={useLatest}>Use saved goal</Button>
        <Button onClick={keepDraft}>Keep my goal draft</Button>
      </div>
    </div>
  );
}

function GoalForm({ editor }) {
  const { state, dirty, edit, save, discard } = editor;
  const { phase, values, saved, errors, note, issue } = state;
  const form = useRef(null);
  const focusError = useRef(false);
  const [, refresh] = useState(0);
  const goal = goalPayload(values, saved.goalRev);
  const today = localDay(goal.timeZone);
  const days = studyDays(today, goal.deadline);
  const saving = phase === 'saving';
  const expired = today && goal.deadline && goal.deadline < today;

  useEffect(() => {
    // Recalculate the local calendar after midnight without polling the API.
    const tick = () => refresh((n) => n + 1);
    const timer = setInterval(tick, 60_000);
    window.addEventListener('focus', tick);
    return () => {
      clearInterval(timer);
      window.removeEventListener('focus', tick);
    };
  }, []);

  useEffect(() => {
    if (phase !== 'ready' || !focusError.current) return;
    focusError.current = false;
    form.current.querySelector('[aria-invalid="true"]')?.focus();
  }, [phase, errors]);

  function update(name, value) {
    const remaining = { ...errors };
    delete remaining[name];
    if (name === 'timeZone') delete remaining.deadline;
    edit({ values: { ...values, [name]: value }, errors: remaining });
  }

  function submit(event) {
    event.preventDefault();
    if (phase !== 'ready' || (saved.goalRev && !dirty)) return;
    focusError.current = true;
    const invalid = goalErrors(goal);
    if (Object.keys(invalid).length) edit({ errors: invalid });
    else void save(goal);
  }

  return (
    <form ref={form} aria-label="Edit study goal" method="post" onSubmit={submit} noValidate autoComplete="off">
      <p className="mt-2 text-muted">Choose your target and daily study time. Your deadline counts as a study day.</p>
      <fieldset className="min-w-0" disabled={phase !== 'ready'}>
        <TextField
          label="Target role" value={values.targetRole} error={errors.targetRole}
          placeholder="e.g. Java Developer" onChange={(event) => update('targetRole', event.target.value)}
        />
        <div className="grid min-w-0 gap-x-3 min-[551px]:grid-cols-[minmax(168px,1fr)_minmax(0,1.1fr)]">
          <div className="min-w-0">
            <TextField
              label="Deadline" type="date" value={values.deadline} min={today ?? undefined} max="9999-12-31"
              error={errors.deadline} onChange={(event) => update('deadline', event.target.value)}
            />
          </div>
          <TimeZone value={values.timeZone} error={errors.timeZone} onChange={(event) => update('timeZone', event.target.value)} />
        </div>
        {expired && !errors.deadline && (
          <Alert variant="warning" className="mt-3 text-sm">This deadline has passed. Choose a new date before saving.</Alert>
        )}
        <DailyTime
          daily={values.dailyMinutes} minutes={goal.dailyMinutes} error={errors.dailyMinutes}
          changeTime={(value) => update('dailyMinutes', value)}
        />
        <Budget days={days} minutes={goal.dailyMinutes} />
      </fieldset>
      {issue && <Alert variant="error" className="mt-4 text-sm">{issue}</Alert>}
      {phase === 'ready' || saving ? (
        <div className="mt-5 border-t border-divider pt-4">
          <div role="status" className="mb-3 flex min-h-5 items-center gap-1.5 text-sm text-muted">
            {saving ? 'Saving study goal…' : dirty ? 'Unsaved changes' : saved.goalRev ? (
              <><CircleCheck className="text-success" size={17} aria-hidden="true" /> {note || 'Up to date'}</>
            ) : 'No study goal saved yet'}
          </div>
          <div className="grid gap-2.5 card:grid-cols-[1fr_auto]">
            <Button type="submit" disabled={saving || (saved.goalRev > 0 && !dirty)}>
              {saving ? <LoaderCircle size={17} className="motion-safe:animate-spin" aria-hidden="true" /> : <Save size={17} aria-hidden="true" />}
              {saving ? 'Saving…' : 'Save study goal'}
            </Button>
            <Button variant="secondary" className="px-4" disabled={saving || !dirty} onClick={discard}>
              Discard goal edits
            </Button>
          </div>
        </div>
      ) : <GoalReview editor={editor} />}
    </form>
  );
}

export default function StudyGoal({ editor }) {
  const { state, edit } = editor;
  return (
    <section className="panel min-w-0 w-full max-w-[620px] p-5 card:p-8" aria-labelledby="study-goal">
      <h2 id="study-goal" tabIndex={-1} className="scroll-mt-6">Study goal</h2>
      {state.phase === 'loading' && <p role="status" className="mt-4 text-muted">Loading your study goal…</p>}
      {state.phase === 'failed' && (
        <>
          <Alert variant="error" className="my-4">{state.issue}</Alert>
          <Button variant="secondary" onClick={() => edit({ phase: 'loading' })}>Retry goal</Button>
        </>
      )}
      {state.saved && <GoalForm editor={editor} />}
    </section>
  );
}
