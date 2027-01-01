import { useEffect, useState } from 'react';
import { createPortal, flushSync } from 'react-dom';
import { Printer } from 'lucide-react';
import Button from '../../components/ui/Button.jsx';
import { dateLabel, heldReason, pending } from './Exercises.jsx';
import { reviewText } from './PlanSummary.jsx';

function Task({ task, remaining, due, reason }) {
  const needs = task.prerequisites.map((id) => remaining.get(id)?.title).filter(Boolean);
  return (
    <li className="paper-task">
      <div className="flex justify-between gap-4">
        <strong>{task.title}</strong>
        <span className="shrink-0 font-bold">{task.minutes} min</span>
      </div>
      <p className="text-muted">{task.skill}{due && ' · Due ' + dateLabel(due)}</p>
      {reason && <p className="text-warning">{reason}</p>}
      {!reason && needs.length > 0 && <p>Complete first · {needs.join(', ')}</p>}
      <p>{task.completionCheck}</p>
    </li>
  );
}

function Checklist({ plan }) {
  const { goal, progress, days, missed, unscheduled, completed, gapsWithoutExercises } = plan;
  const remaining = new Map(pending(plan).map((task) => [task.taskId, task]));
  return (
    <article className="plan-paper wrap-anywhere">
      <header>
        <div className="flex items-center justify-between gap-4 font-bold">
          <span className="flex items-center gap-2 text-action">
            <img src="/mark.svg" width="24" height="24" alt="" /> SkillBridge AI
          </span>
          <span>Study plan · {dateLabel(plan.today)}</span>
        </div>
        <h1><bdi>{goal.targetRole}</bdi></h1>
        <p>Due {dateLabel(goal.deadline)} · {goal.dailyMinutes} min / day · {goal.timeZone}</p>
        <p className="mt-2 font-bold">{progress.totalCount
          ? progress.completedCount + ' of ' + progress.totalCount + ' exercises complete'
          : 'No catalogue exercises'}</p>
        {plan.reviewReasons.length > 0 && <p className="text-warning">{reviewText(plan)}</p>}
      </header>
      {days.filter((day) => day.tasks.length).map((day) => (
        <section key={day.date} className="paper-day">
          <h2>{dateLabel(day.date)} <span>{day.scheduledMinutes} min</span></h2>
          <ul>{day.tasks.map((task) => <Task key={task.taskId} task={task} remaining={remaining} />)}</ul>
        </section>
      ))}
      {missed.length > 0 && (
        <section>
          <h2>Missed exercises <span>{missed.length}</span></h2>
          <ul>{missed.map(({ task, scheduledOn }) =>
            <Task key={task.taskId} task={task} remaining={remaining} due={scheduledOn} />)}</ul>
        </section>
      )}
      {unscheduled.length > 0 && (
        <section>
          <h2>Unscheduled <span>{unscheduled.length}</span></h2>
          <ul>{unscheduled.map((item) => <Task key={item.task.taskId} task={item.task}
            remaining={remaining} reason={heldReason(item, remaining)} />)}</ul>
        </section>
      )}
      {completed.length > 0 && (
        <section>
          <h2>Completed exercises <span>{completed.length}</span></h2>
          <ul>{completed.map(({ task, minutesUsed }) => (
            <li className="flex justify-between gap-4 py-1" key={task.taskId}>
              <span>{task.title}</span><span className="shrink-0">{minutesUsed} min</span>
            </li>
          ))}</ul>
        </section>
      )}
      {gapsWithoutExercises.length > 0 && (
        <section>
          <h2>Independent practice</h2>
          <p>{gapsWithoutExercises.map((skill) => <bdi className="mr-4 inline-block max-w-full" key={skill}>{skill}</bdi>)}</p>
        </section>
      )}
      <footer>Copy of your approved plan. Record completions in SkillBridge AI to update your progress.</footer>
    </article>
  );
}

export default function PrintPlan({ plan }) {
  const [printing, setPrinting] = useState(false);
  useEffect(() => {
    // The browser takes its print snapshot before a batched React update can finish.
    const prepare = () => flushSync(() => setPrinting(true));
    const clear = () => setPrinting(false);
    window.addEventListener('beforeprint', prepare);
    window.addEventListener('afterprint', clear);
    return () => {
      window.removeEventListener('beforeprint', prepare);
      window.removeEventListener('afterprint', clear);
    };
  }, []);

  return (
    <>
      <Button variant="secondary" className="flex w-fit items-center gap-2 px-4" onClick={() => window.print()}>
        <Printer size={17} aria-hidden="true" /> Print or save PDF
      </Button>
      {printing && createPortal(<Checklist plan={plan} />, document.body)}
    </>
  );
}
