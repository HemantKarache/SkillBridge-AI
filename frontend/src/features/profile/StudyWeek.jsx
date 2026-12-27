import { useState } from 'react';
import { formatTime, parseMinutes, weekSummary } from './studyTime.js';

const presets = [30, 60, 90, 120];

function WeekTotal({ minutes }) {
  return (
    <div className="total" aria-live="polite" aria-atomic="true">
      <div>
        <strong>Weekly total</strong>
        <span>{minutes === null ? 'Check your daily time' : minutes + ' min × 7 days'}</span>
      </div>
      <b>{minutes === null ? '—' : formatTime(minutes * 7)}</b>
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
    <form className="study-week" onSubmit={copyGoal} onReset={reset}>
      <h1>Plan your study week</h1>
      <p className="hint">Try it here. Your entries clear when you reload.</p>

      <label htmlFor="role">Target role <span>(optional)</span></label>
      <input
        id="role"
        placeholder="e.g. Java Developer"
        maxLength={160}
        value={role}
        onChange={(event) => {
          setRole(event.target.value);
          setCopy(null);
        }}
      />

      <label htmlFor="minutes">Daily study time</label>
      <div className="time-input">
        <input
          id="minutes"
          type="text"
          inputMode="numeric"
          value={daily}
          onChange={(event) => changeTime(event.target.value)}
          aria-invalid={minutes === null}
          aria-describedby={minutes === null ? 'unit time-error' : 'unit'}
        />
        <span id="unit">minutes</span>
      </div>
      {minutes === null && (
        <p id="time-error" role="alert">Enter a whole number from 1 to 1,440.</p>
      )}
      <div className="presets" role="group" aria-label="Quick study times">
        {presets.map((value) => (
          <button
            key={value}
            type="button"
            aria-pressed={minutes === value}
            onClick={() => changeTime(String(value))}
          >
            {value} min
          </button>
        ))}
      </div>

      <WeekTotal minutes={minutes} />
      <div className="actions">
        <button type="submit" className="primary" disabled={!summary}>
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor"
               strokeWidth="2" strokeLinejoin="round" aria-hidden="true">
            <rect x="8" y="8" width="13" height="13" rx="2" />
            <path d="M4 16a1 1 0 0 1-1-1V5a2 2 0 0 1 2-2h10a1 1 0 0 1 1 1v1" />
          </svg>
          Copy study goal
        </button>
        <button type="reset">Reset</button>
      </div>
      <div role="status" className="feedback">
        {copyStatus === 'copied' && 'Study goal copied to your clipboard.'}
        {copyStatus === 'manual' && (
          <>
            <label htmlFor="manual">Select and copy your study goal</label>
            <textarea id="manual" rows={3} readOnly value={summary}
              onFocus={(event) => event.target.select()} />
          </>
        )}
      </div>
    </form>
  );
}
