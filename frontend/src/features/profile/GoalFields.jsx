import { useEffect, useState } from 'react';
import { deviceZone, localDay } from '../../calendar.js';
import TextField from '../../components/ui/TextField.jsx';
import DailyTime from './DailyTime.jsx';

export function useToday(zone) {
  const [, refresh] = useState(0);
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

  return localDay(zone);
}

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

export default function GoalFields({ values, errors, today, minutes, update }) {
  return (
    <>
      <TextField
        label="Target role" value={values.targetRole} error={errors.targetRole}
        placeholder="e.g. Java Developer" onChange={(event) => update('targetRole', event.target.value)}
      />
      <div className="goal-dates grid min-w-0 gap-x-3">
        <div className="min-w-0">
          <TextField
            label="Deadline" type="date" value={values.deadline} min={today ?? undefined} max="9999-12-31"
            error={errors.deadline} onChange={(event) => update('deadline', event.target.value)}
          />
        </div>
        <TimeZone value={values.timeZone} error={errors.timeZone} onChange={(event) => update('timeZone', event.target.value)} />
      </div>
      <DailyTime
        daily={values.dailyMinutes} minutes={minutes} error={errors.dailyMinutes}
        changeTime={(value) => update('dailyMinutes', value)}
      />
    </>
  );
}
