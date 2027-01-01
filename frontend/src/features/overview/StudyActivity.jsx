import { useState } from 'react';
import { CalendarDays, Flame, Trophy } from 'lucide-react';
import { dateLabel } from '../plan/Exercises.jsx';

const weekday = new Intl.DateTimeFormat('en-GB', { weekday: 'short', timeZone: 'UTC' });
const quantity = (n, word) => n + ' ' + word + (n === 1 ? '' : 's');

function Streak({ icon: Icon, label, days }) {
  return (
    <div>
      <dt className="flex items-center gap-1.5 text-sm text-muted">
        <Icon size={16} className="shrink-0 text-action" aria-hidden="true" /> {label}
      </dt>
      <dd className="mt-1 text-lg font-bold">{quantity(days, 'day')}</dd>
    </div>
  );
}

function Week({ activity }) {
  const { days, currentStreak, longestStreak } = activity;
  const [selected, select] = useState(null);
  const active = days.filter((day) => day.exercises.length);
  const chosen = days.find((day) => day.date === selected) ?? active.at(-1) ?? days.at(-1);
  const minutes = days.map((day) => day.exercises.reduce((sum, item) => sum + item.minutes, 0));
  const peak = Math.max(1, ...minutes);
  const total = minutes.reduce((sum, value) => sum + value, 0);
  const count = days.reduce((sum, day) => sum + day.exercises.length, 0);

  return (
    <div className="grid min-w-0 split:grid-cols-[1.4fr_1fr]">
      <div className="min-w-0 p-4 card:p-5">
        <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
          <strong className="text-2xl tracking-tight">{total} min</strong>
          <span className="text-sm text-muted">{quantity(count, 'exercise')} · {active.length} of 7 days active</span>
        </div>
        <p className="mt-1 text-sm text-muted">Minutes use each exercise’s original estimate. Select a day for details.</p>
        <div role="group" aria-label="Select a day to see completed exercises"
          className="mt-4 grid grid-cols-7 gap-0.5 card:gap-1">
          {days.map((day, index) => {
            const pressed = day === chosen;
            const name = index === 6 ? 'Today' : weekday.format(new Date(day.date));
            return (
              <button key={day.date} type="button" aria-pressed={pressed}
                onClick={() => select(day.date)}
                aria-label={(index === 6 ? 'Today, ' : '') + dateLabel(day.date) + ', ' + quantity(minutes[index], 'minute') + ', '
                  + quantity(day.exercises.length, 'exercise')}
                className={'flex min-w-0 cursor-pointer flex-col items-center gap-1.5 rounded-lg py-2 text-xs tabular-nums '
                  + 'hover:bg-summary focus-visible:outline-offset-0 card:text-sm '
                  + (pressed ? 'bg-selected font-bold text-action' : 'text-muted')}>
                <span className="font-bold">{minutes[index]}</span>
                <span aria-hidden="true" className="flex h-19 w-1/2 max-w-8 items-end rounded-md bg-disabled">
                  <span className={'w-full rounded-md ' + (pressed ? 'bg-action' : 'bg-success')}
                    style={{ height: (100 * minutes[index] / peak) + '%' }} />
                </span>
                <span className={pressed ? 'underline underline-offset-4' : ''}>{name}</span>
              </button>
            );
          })}
        </div>
      </div>
      <div className="min-w-0 border-t border-divider p-5 split:border-t-0 split:border-l">
        <dl className="grid grid-cols-2 gap-3">
          <Streak icon={Flame} label="Current streak" days={currentStreak} />
          <Streak icon={Trophy} label="Longest streak" days={longestStreak} />
        </dl>
        <p className="mt-1 text-sm text-muted">
          {currentStreak > 0 && !days.at(-1).exercises.length
            ? 'Your current streak runs through yesterday.'
            : 'Streaks count consecutive study days across all plans.'}
        </p>
        <div aria-live="polite" aria-atomic="true" className="mt-4 border-t border-divider pt-4 text-sm">
          <h3 className="flex items-center gap-2 font-bold">
            <CalendarDays size={16} className="shrink-0 text-muted" aria-hidden="true" />
            <time dateTime={chosen.date}>{dateLabel(chosen.date)}</time>
          </h3>
          {chosen.exercises.length ? (
            <ul className="mt-1 divide-y divide-divider">
              {chosen.exercises.map((item, index) => (
                <li key={index} className="flex justify-between gap-3 py-2">
                  <span className="wrap-anywhere">{item.title ?? 'Archived exercise'}</span>
                  <span className="shrink-0 font-bold text-success">{item.minutes} min</span>
                </li>
              ))}
            </ul>
          ) : <p className="mt-2 text-muted">{count ? 'No exercises completed on this day.'
            : 'No exercises completed in the last 7 days.'}</p>}
        </div>
      </div>
    </div>
  );
}

export default function StudyActivity({ activity, timeZone }) {
  return (
    <section className="panel mt-5" aria-label="Study activity">
      <div className="panel-heading">
        <h2>Study activity</h2>
        <span className="time-tag wrap-anywhere">Last 7 days · {timeZone}</span>
      </div>
      {activity ? <Week activity={activity} />
        : <p className="p-5 text-sm text-muted">Study activity is temporarily unavailable.</p>}
    </section>
  );
}
