import { useRef, useState } from 'react';
import Alert from '../../components/ui/Alert.jsx';
import Button from '../../components/ui/Button.jsx';
import Card from '../../components/ui/Card.jsx';
import TextField from '../../components/ui/TextField.jsx';
import { formatTime, parseMinutes, weekSummary } from './studyTime.js';

const presets = [30, 60, 90, 120];

function WeekTotal({ minutes }) {
  return (
    <Card
      variant="summary"
      className="mt-6.5 mb-5 flex flex-wrap items-center justify-between gap-2.5
                 p-3.75 split:px-5 split:py-4.25"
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
    </Card>
  );
}

export default function StudyWeek({ draft, onChange }) {
  const { role, daily } = draft ?? { role: '', daily: '60' };
  const [copyStatus, setCopyStatus] = useState(null);
  const copyVersion = useRef(0);

  const minutes = parseMinutes(daily);
  const summary = minutes === null ? '' : weekSummary(role, minutes);

  // A clipboard write can finish after an edit, a reset or a newer copy.
  function clearCopy() {
    copyVersion.current += 1;
    setCopyStatus(null);
  }

  function changeTime(value) {
    onChange({ role, daily: value });
    clearCopy();
  }

  function reset() {
    onChange(null);
    clearCopy();
  }

  async function copyGoal(event) {
    event.preventDefault();
    if (!summary) return;
    const version = ++copyVersion.current;
    let result;
    try {
      await navigator.clipboard.writeText(summary);
      result = 'copied';
    } catch {
      result = 'manual';
    }
    if (version === copyVersion.current) setCopyStatus(result);
  }

  return (
    <form
      className="panel max-w-[620px] p-5 card:p-8"
      onSubmit={copyGoal}
      onReset={reset}
    >
      <h2 className="text-xl font-bold tracking-tight">Plan your study week</h2>
      <p className="mt-2.25 mb-5 text-muted card:mb-7">
        This draft stays in this tab. It clears when you reset, reload, sign in or sign out. It won’t change the sample plan.
      </p>

      <TextField
        id="role"
        label="Target role"
        optional
        placeholder="e.g. Java Developer"
        maxLength={160}
        value={role}
        onChange={(event) => {
          onChange({ role: event.target.value, daily });
          clearCopy();
        }}
      />

      <TextField
        id="minutes"
        label="Daily study time"
        unit="minutes"
        inputMode="numeric"
        value={daily}
        onChange={(event) => changeTime(event.target.value)}
        error={minutes === null ? 'Enter a whole number from 1 to 1,440.' : undefined}
      />
      <div
        className="mt-3 grid grid-cols-2 gap-1.5 min-[351px]:grid-cols-4 split:gap-2.25"
        role="group"
        aria-label="Quick study times"
      >
        {presets.map((value) => (
          <Button
            key={value}
            variant="secondary"
            className="px-0.75 text-[0.84rem] split:px-2 split:text-button"
            aria-pressed={minutes === value}
            onClick={() => changeTime(String(value))}
          >
            {value} min
          </Button>
        ))}
      </div>

      <WeekTotal minutes={minutes} />
      <div className="grid grid-cols-[1fr_75px] gap-3 card:grid-cols-[1fr_96px]">
        <Button type="submit" disabled={!summary}>
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor"
               strokeWidth="2" strokeLinejoin="round" aria-hidden="true">
            <rect x="8" y="8" width="13" height="13" rx="2" />
            <path d="M4 16a1 1 0 0 1-1-1V5a2 2 0 0 1 2-2h10a1 1 0 0 1 1 1v1" />
          </svg>
          Copy study goal
        </Button>
        <Button type="reset" variant="secondary">Reset</Button>
      </div>
      <div className="mt-2 min-h-5.5 text-[0.88rem]">
        <Alert variant={copyStatus === 'manual' ? 'warning' : 'success'}>
          {copyStatus === 'copied' && 'Study goal copied to your clipboard.'}
          {copyStatus === 'manual' && 'Automatic copying is unavailable.'}
        </Alert>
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
