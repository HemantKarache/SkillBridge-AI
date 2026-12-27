import { useState } from 'react';
import { formatTime, parseMinutes, weekSummary } from './studyTime.js';

const presets = [30, 60, 90, 120];

function WeekTotal({ minutes }) {
  return (
    <div
      className="mt-6.5 mb-5 flex flex-wrap items-center justify-between gap-2.5 rounded-panel
                 bg-summary p-3.75 split:px-5 split:py-4.25"
      aria-live="polite"
      aria-atomic="true"
    >
      <div>
        <strong>Weekly total</strong>
        <span className="block text-caption text-muted">
          {minutes === null ? 'Check your daily time' : minutes + ' min × 7 days'}
        </span>
      </div>
      <b className="text-[1.23rem] tracking-[-0.04em] text-action split:text-[1.45rem]">
        {minutes === null ? '—' : formatTime(minutes * 7)}
      </b>
    </div>
  );
}

export default function StudyWeek() {
  const [role, setRole] = useState('');
  const [daily, setDaily] = useState('60');
  const [copy, setCopy] = useState(null);

  const minutes = parseMinutes(daily);
  const summary = minutes === null ? '' : weekSummary(role, minutes);
  const copyStatus = copy?.text === summary ? copy.status : null;

  function changeTime(value) {
    setDaily(value);
    setCopy(null);
  }

  function reset() {
    setRole('');
    changeTime('60');
  }

  async function copyGoal(event) {
    event.preventDefault();
    if (!summary) return;
    try {
      await navigator.clipboard.writeText(summary);
      setCopy({ text: summary, status: 'copied' });
    } catch {
      setCopy({ text: summary, status: 'manual' });
    }
  }

  return (
    <form
      className="min-w-0 px-5 pt-8 pb-3 card:px-6.5 card:pt-7 card:pb-2.5
                 split:px-[clamp(32px,4vw,54px)] split:pt-12 split:pb-6.5"
      onSubmit={copyGoal}
      onReset={reset}
    >
      <h1 className="text-page font-bold">Plan your study week</h1>
      <p className="mt-2.25 mb-5 text-muted card:mb-7">
        Try it here. Your entries clear when you reload.
      </p>

      <label className="field-label" htmlFor="role">
        Target role <span className="font-normal text-muted">(optional)</span>
      </label>
      <input
        id="role"
        className="field"
        placeholder="e.g. Java Developer"
        maxLength={160}
        value={role}
        onChange={(event) => {
          setRole(event.target.value);
          setCopy(null);
        }}
      />

      <label className="field-label" htmlFor="minutes">Daily study time</label>
      <div className="relative">
        <input
          id="minutes"
          className="field pr-[95px]"
          type="text"
          inputMode="numeric"
          value={daily}
          onChange={(event) => changeTime(event.target.value)}
          aria-invalid={minutes === null}
          aria-describedby={minutes === null ? 'unit time-error' : 'unit'}
        />
        <span id="unit" className="pointer-events-none absolute top-3 right-3.75 text-muted">
          minutes
        </span>
      </div>
      {minutes === null && (
        <p id="time-error" role="alert" className="mt-1.75 text-[0.92rem] text-error">
          Enter a whole number from 1 to 1,440.
        </p>
      )}
      <div
        className="mt-3 grid grid-cols-2 gap-1.5 min-[351px]:grid-cols-4 split:gap-2.25"
        role="group"
        aria-label="Quick study times"
      >
        {presets.map((value) => (
          <button
            key={value}
            type="button"
            className="button button-secondary px-0.75 text-[0.84rem] split:px-2 split:text-button"
            aria-pressed={minutes === value}
            onClick={() => changeTime(String(value))}
          >
            {value} min
          </button>
        ))}
      </div>

      <WeekTotal minutes={minutes} />
      <div className="grid grid-cols-[1fr_75px] gap-3 card:grid-cols-[1fr_96px]">
        <button type="submit" className="button button-primary" disabled={!summary}>
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor"
               strokeWidth="2" strokeLinejoin="round" aria-hidden="true">
            <rect x="8" y="8" width="13" height="13" rx="2" />
            <path d="M4 16a1 1 0 0 1-1-1V5a2 2 0 0 1 2-2h10a1 1 0 0 1 1 1v1" />
          </svg>
          Copy study goal
        </button>
        <button type="reset" className="button button-secondary">Reset</button>
      </div>
      <div role="status" className="mt-2 min-h-5.5 text-[0.88rem] text-success">
        {copyStatus === 'copied' && 'Study goal copied to your clipboard.'}
        {copyStatus === 'manual' && (
          <>
            <label className="field-label mt-3.5" htmlFor="manual">
              Select and copy your study goal
            </label>
            <textarea
              id="manual"
              className="field resize-y"
              rows={3}
              readOnly
              value={summary}
              onFocus={(event) => event.target.select()}
            />
          </>
        )}
      </div>
    </form>
  );
}
