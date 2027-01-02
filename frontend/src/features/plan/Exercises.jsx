import { ChevronRight, CircleCheck, CodeXml, ListTodo, Terminal } from 'lucide-react';
import { Link } from 'react-router';
import Button from '../../components/ui/Button.jsx';
import Dialog from '../../components/ui/Dialog.jsx';

const dates = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'UTC', weekday: 'short', day: 'numeric', month: 'short', year: 'numeric',
});

export function dateLabel(date) {
  return dates.format(new Date(date));
}

function workload(day) {
  if (!day.availableMinutes && !day.scheduledMinutes) return '0 min left';
  return day.scheduledMinutes + ' of ' + day.availableMinutes + ' min';
}

export function pending(plan) {
  return [...plan.days.flatMap((day) => day.tasks), ...plan.missed.map((item) => item.task),
    ...plan.unscheduled.map((item) => item.task)];
}

export function heldReason({ reason, blockedBy }, tasks) {
  switch (reason) {
    case 'DEFERRED': return 'Deferred. This exercise still counts towards your plan.';
    case 'BLOCKED': return blockedBy.length
      ? 'Waiting for ' + blockedBy.map((id) => tasks.get(id)?.title ?? id).join(' and ') + '.'
      : 'The prerequisite is complete. Adjust your plan to find a time.';
    case 'TOO_LONG': return 'Longer than your daily limit. Increase the minutes per day.';
    case 'NO_TIME': return 'No time left before your deadline. Add time or move the deadline.';
  }
}

export function ExerciseRow({ task, description, done, open, reason }) {
  const Icon = done ? CircleCheck : task.skill === 'React' ? CodeXml : Terminal;
  return (
    <li>
      <button type="button" onClick={() => open({ task, done, reason })}
        className="flex min-h-21 w-full cursor-pointer items-center gap-3 py-4 text-left hover:text-action">
        <span className={'skill-icon ' + (done ? 'complete' : task.skill === 'React' ? 'react' : '')}>
          <Icon size={20} aria-hidden="true" />
        </span>
        <span className="min-w-0 grow">
          <strong className="block text-label">{task.title}</strong>
          <span className="exercise-meta">{task.skill} · {task.minutes} min{done && ' · Completed'}</span>
          {(reason || description) && (
            <span className={'mt-1 block text-sm ' + (reason ? 'text-warning' : 'text-muted')}>{reason || description}</span>
          )}
        </span>
        <ChevronRight size={17} className="shrink-0 text-muted" aria-hidden="true" />
      </button>
    </li>
  );
}

function Group({ title, badge, children }) {
  return (
    <section className="panel" aria-label={title}>
      <div className="panel-heading"><h2>{title}</h2><span className="time-tag">{badge}</span></div>
      <ul className="divide-y divide-divider px-4 card:px-5">{children}</ul>
    </section>
  );
}

export function Independent({ gaps }) {
  if (!gaps.length) return null;
  return (
    <section className="panel p-5">
      <h2>Independent practice</h2>
      <p className="mt-1 text-sm text-muted">
        These requirements have no catalogue exercises. They stay outside your progress count.
      </p>
      <ul className="mt-3 flex flex-wrap gap-2">
        {gaps.map((gap) => <li className="max-w-full rounded-lg bg-summary px-3 py-2 text-sm font-bold wrap-anywhere"
          key={gap}><bdi>{gap}</bdi></li>)}
      </ul>
    </section>
  );
}

export function Schedule({ plan, open }) {
  const tasks = new Map(pending(plan).map((task) => [task.taskId, task]));
  const { days, completed, missed, unscheduled, gapsWithoutExercises: gaps, progress } = plan;
  return (
    <div className="grid min-w-0 gap-4">
      {progress.totalCount === completed.length && (
        <section className="panel p-5">
          <h2>{completed.length ? 'All exercises completed' : gaps.length ? 'No catalogue exercises' : 'No required skills missing'}</h2>
          <p className="mt-2 text-sm text-muted">{completed.length
            ? 'Add any new skills to your profile when you’re ready. Finishing an exercise leaves skill coverage unchanged.'
            : gaps.length ? 'Review the requirements below for independent practice.' : 'Your saved skills cover the confirmed requirements.'}</p>
          <Link className="text-link mt-2 mr-4 text-sm" to="/profile">Edit my skills</Link>
          <Link className="text-link mt-2 text-sm" to="/job">Review target job</Link>
        </section>
      )}
      {days.map((day) => {
        const today = day.date === plan.today;
        if (today && completed.length === progress.totalCount) return null;
        return (
          <Group key={day.date} title={(today ? 'Today · ' : '') + dateLabel(day.date)}
            badge={workload(day)}>
            {today && plan.minutesUsedToday > 0 && (
              <li className="py-3 text-sm text-muted">{plan.minutesUsedToday} min completed today. {day.availableMinutes ? 'The budget above shows time left.' : 'You’ve used your daily budget.'}</li>
            )}
            {!day.tasks.length && <li className="py-5 text-sm text-muted">No more exercises scheduled for today.</li>}
            {day.tasks.map((task) => <ExerciseRow key={task.taskId} task={task} open={open} />)}
          </Group>
        );
      })}
      {missed.length > 0 && (
        <Group title="Missed exercises" badge={missed.length}>
          {missed.map(({ task, scheduledOn }) =>
            <ExerciseRow key={task.taskId} task={task} open={open} description={'Due ' + dateLabel(scheduledOn)} />)}
        </Group>
      )}
      {unscheduled.length > 0 && (
        <Group title="Unscheduled" badge={unscheduled.length}>
          {unscheduled.map((item) => <ExerciseRow key={item.task.taskId} task={item.task}
            open={open} reason={heldReason(item, tasks)} />)}
        </Group>
      )}
    </div>
  );
}

export function History({ plan: { completed, gapsWithoutExercises }, open }) {
  return (
    <>
      {completed.length > 0 && (
        <Group title="Completed exercises" badge={completed.length}>
          {completed.map(({ task }) => <ExerciseRow key={task.taskId} task={task} open={open} done />)}
        </Group>
      )}
      <Independent gaps={gapsWithoutExercises} />
    </>
  );
}

export function ExerciseDialog({ dialog, plan, open, close, save, saving }) {
  const { task, done, reason } = dialog;
  const needs = pending(plan).filter((item) => task.prerequisites.includes(item.taskId));
  return (
    <Dialog title={task.title} saving={saving} close={close} actions={
      <>
        <Button variant="secondary" className="w-auto px-4" disabled={saving} onClick={close}>Close exercise</Button>
        {!done && !needs.length && (
          <Button className="w-auto px-4" disabled={saving} onClick={() => save()}>
            <CircleCheck size={18} aria-hidden="true" />{saving ? 'Saving…' : 'Mark complete'}
          </Button>
        )}
      </>
    }>
      <p className="eyebrow">{task.skill} · {task.minutes} min{done && ' · Completed'}</p>
      <h3 className="mt-5 font-bold">Why this exercise?</h3>
      <p className="mt-1 text-muted">{task.whySelected}</p>
      <div className="mt-5 rounded-panel bg-summary p-4">
        <h3 className="flex items-center gap-2 font-bold"><ListTodo size={18} aria-hidden="true" />Check your work</h3>
        <p className="mt-2">{task.completionCheck}</p>
      </div>
      {reason && <p className="mt-4 text-sm text-warning">{reason}</p>}
      {!done && (needs.length ? (
        <div className="mt-4">
          <h3 className="font-bold">Complete these first</h3>
          {needs.map((item) => <button type="button" className="text-link mr-4 text-left" key={item.taskId}
            onClick={() => open({ task: item })}>{item.title}<ChevronRight size={16} aria-hidden="true" /></button>)}
        </div>
      ) : <p className="mt-4 text-sm text-muted">Marking this complete records {task.minutes} minutes today. It won’t add a skill to your profile.</p>)}
    </Dialog>
  );
}

function ProposedRow({ task, reason, move, deferred, toggle }) {
  return (
    <li className="flex flex-wrap items-center gap-x-3 gap-y-1 py-3">
      <div className="min-w-0 flex-[1_1_10rem]">
        <strong>{task.title}</strong>
        <p className="mt-0.5 text-muted">{task.skill} · {task.minutes} min</p>
        {move && <p className="mt-1 text-action">Moved from {dateLabel(move.from)}</p>}
        {reason && <p className="mt-1 text-warning">{reason}</p>}
        <details className="mt-1 text-muted">
          <summary className="cursor-pointer font-bold">
            Exercise details<span className="sr-only"> for {task.title}</span>
          </summary>
          <p className="mt-2">{task.whySelected}</p>
          <p className="mt-2"><strong>Check your work. </strong>{task.completionCheck}</p>
        </details>
      </div>
      <button type="button" className="text-link px-1" data-task-id={task.taskId}
        aria-label={(deferred ? 'Include ' : 'Defer ') + task.title}
        onClick={() => toggle(task.taskId)}>{deferred ? 'Include' : 'Defer'}</button>
    </li>
  );
}

export function scheduleSummary(plan) {
  const count = pending(plan).length;
  if (!count) {
    if (plan.completed.length) return 'No exercises left to schedule';
    return plan.gapsWithoutExercises.length ? 'No catalogue exercises for these gaps' : 'No required skills missing';
  }
  const fit = count - plan.unscheduled.length;
  return fit + ' of ' + count + (count === 1 ? ' remaining exercise fits' : ' remaining exercises fit');
}

export function ProposedSchedule({ proposal, toggle }) {
  const { plan, moves } = proposal;
  const tasks = new Map(pending(plan).map((task) => [task.taskId, task]));
  return (
    <div className="grid gap-3 text-sm">
      {plan.minutesUsedToday > 0 && <p>{plan.minutesUsedToday} min already used today.</p>}
      {plan.unscheduled.length > 0 && (
        <section className="rounded-panel border border-divider px-4">
          <h3 className="pt-3 font-bold text-warning">Unscheduled · {plan.unscheduled.length}</h3>
          <ul className="divide-y divide-divider">
            {plan.unscheduled.map((item) => <ProposedRow key={item.task.taskId} task={item.task}
              reason={heldReason(item, tasks)} deferred={item.reason === 'DEFERRED'} toggle={toggle} />)}
          </ul>
        </section>
      )}
      {tasks.size > 0 && plan.days.map((day) => (
        <section key={day.date} className="overflow-hidden rounded-panel border border-divider">
          <div className="flex flex-wrap justify-between gap-1 bg-summary px-4 py-3 font-bold">
            <h3>{day.date === plan.today && 'Today · '}{dateLabel(day.date)}</h3>
            <span>{workload(day)}</span>
          </div>
          <ul className="divide-y divide-divider px-4">
            {day.tasks.map((task) => <ProposedRow key={task.taskId} task={task} toggle={toggle}
              move={moves.find((move) => move.exerciseKey === task.taskId)} />)}
          </ul>
        </section>
      ))}
      <Independent gaps={plan.gapsWithoutExercises} />
    </div>
  );
}
