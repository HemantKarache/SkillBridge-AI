import { ArrowRight, BookOpen, CalendarClock } from 'lucide-react';
import { Link } from 'react-router';
import { localDay } from '../../calendar.js';
import Alert from '../../components/ui/Alert.jsx';
import Button from '../../components/ui/Button.jsx';
import Ring from '../../components/ui/Ring.jsx';
import useComparison from '../comparison/useComparison.js';
import { dateLabel, ExerciseDialog, ExerciseRow, Independent } from '../plan/Exercises.jsx';
import { GoalBanner, PlanLoadError, PlanMessage, ReviewNotice } from '../plan/PlanSummary.jsx';
import usePlan from '../plan/usePlan.js';
import StudyActivity from './StudyActivity.jsx';

function Goal({ goal, plan }) {
  const expired = !plan && goal.goalRev > 0 && localDay(goal.timeZone) > goal.deadline;
  return (
    <GoalBanner goal={goal} label={plan ? 'Current goal' : 'Study goal'} compact>
      {plan ? (
        <Link className="button button-primary w-fit px-4" to="/plan">
          <BookOpen size={17} aria-hidden="true" /> View study plan
        </Link>
      ) : (
        <>
          {!goal.goalRev && <p className="mt-2 mb-4 text-banner-ink">Choose a role, deadline and daily study time.</p>}
          {expired && <p className="mb-4 text-banner-ink">Choose a new deadline before planning.</p>}
          <Link className="button button-primary w-fit px-4" to="/profile#study-goal">
            {goal.goalRev ? 'Edit study goal' : 'Set up study goal'} <ArrowRight size={17} aria-hidden="true" />
          </Link>
        </>
      )}
    </GoalBanner>
  );
}

function FirstPlan({ goal, comparison }) {
  const needsJob = comparison?.requiredCount === 0;
  const preferredOnly = needsJob && comparison.preferred.length > 0;
  const jobAction = preferredOnly ? 'Review target job' : 'Set up target job';
  let guidance = 'Check your saved skills and job requirements before you preview a schedule.';
  if (preferredOnly) guidance = 'Your job has only preferred skills. Review the posting and mark any required skills.';
  else if (needsJob) guidance = 'Confirm a target job so we can compare its requirements with your saved skills.';
  return (
    <section className="panel flex flex-col">
      <div className="panel-heading"><h2>Build your first plan</h2></div>
      <div className="grow p-5 text-sm text-muted">
        <p>{!goal.goalRev && 'Save a study goal. '}{guidance}</p>
        <p className="mt-3">You can review the dates and exercises before confirming your plan.</p>
        <Link className="text-link mt-2 mr-5" to="/profile">Edit my skills</Link>
        {!needsJob && <Link className="text-link mt-2" to="/job">Review target job</Link>}
      </div>
      <Link className="panel-link" to={needsJob ? '/job' : '/plan'}>
        {needsJob ? jobAction : 'Open study plan'}
        <ArrowRight size={16} aria-hidden="true" />
      </Link>
    </section>
  );
}

function emptyDay(plan) {
  const { completedCount, totalCount } = plan.progress;
  if (!totalCount) return plan.gapsWithoutExercises.length
    ? 'This plan has only independent practice.' : 'There are no exercises in this plan.';
  if (completedCount === totalCount) return 'All exercises completed.';
  if (plan.today > plan.goal.deadline) return 'This schedule has ended.';
  return 'No more exercises scheduled for today.';
}

function MissedWork({ missed, unscheduled }) {
  const minutes = missed.reduce((sum, { task }) => sum + task.minutes, 0);
  const shown = missed.slice(0, 3);
  return (
    <div className="mx-5 grow border-t border-divider py-3 text-sm">
      <div className="mb-1 flex flex-wrap items-center justify-between gap-2">
        <h3 className="flex items-center gap-2 font-bold text-warning">
          <CalendarClock size={16} aria-hidden="true" />
          {missed.length} missed {missed.length === 1 ? 'exercise' : 'exercises'}
        </h3>
        <span className="font-bold text-muted">{minutes} min total</span>
      </div>
      <ul className="divide-y divide-divider">
        {shown.map(({ task, scheduledOn }) => (
          <li key={task.taskId} className="flex items-center justify-between gap-3 py-2">
            <div className="min-w-0 wrap-anywhere">
              <bdi className="font-bold">{task.title}</bdi>
              <time className="block text-xs text-muted" dateTime={scheduledOn}>{dateLabel(scheduledOn)}</time>
            </div>
            <span className="shrink-0 text-muted">{task.minutes} min</span>
          </li>
        ))}
      </ul>
      {missed.length > shown.length && <p className="text-muted">+ {missed.length - shown.length} more missed</p>}
      {unscheduled > 0 && <p className="mt-1 text-muted">{unscheduled} unscheduled</p>}
    </div>
  );
}

function Today({ plan, today, showMissed, open }) {
  const next = plan.days.find((day) => day.date > plan.today && day.tasks.length);
  return (
    <section className="panel flex flex-col" aria-label="Today’s exercises">
      <div className="panel-heading">
        <h2>Today · {dateLabel(plan.today)}</h2>
        {today && <span className="time-tag">{today.scheduledMinutes} min scheduled</span>}
      </div>
      <p className="mx-5 py-3 text-sm text-muted">
        {plan.minutesUsedToday} min completed today{today && ' · ' + today.availableMinutes + ' min left in your budget'}
      </p>
      {showMissed ? (
        <MissedWork missed={plan.missed} unscheduled={plan.unscheduled.length} />
      ) : today?.tasks.length ? (
        <ul className="mx-5 grow divide-y divide-divider border-t border-divider">
          {today.tasks.map((task) => <ExerciseRow key={task.taskId} task={task} open={open} />)}
        </ul>
      ) : <p className="mx-5 grow border-t border-divider py-5 text-sm text-muted">{emptyDay(plan)}</p>}
      {showMissed ? (
        <Link to="/plan" className="panel-link">Review schedule <ArrowRight size={16} aria-hidden="true" /></Link>
      ) : (plan.missed.length > 0 || plan.unscheduled.length > 0) && (
        <Link to="/plan" className="text-link mx-5 mb-2 text-sm">
          {plan.missed.length} missed · {plan.unscheduled.length} unscheduled
          <ArrowRight size={16} aria-hidden="true" />
        </Link>
      )}
      {next && (
        <p className="next-day wrap-anywhere">
          <strong>Next · {dateLabel(next.date)}</strong> · {next.tasks[0].title}
          {next.tasks.length > 1 && ' + ' + (next.tasks.length - 1) + ' more'}
        </p>
      )}
    </section>
  );
}

function Progress({ progress, result, retry }) {
  const coverage = result?.comparison;
  return (
    <section className="panel flex flex-col">
      <div className="panel-heading"><h2>Your progress</h2></div>
      <div className="metrics">
        {progress?.totalCount > 0 && (
          <div className="metric">
            <Ring percent={progress.percent} />
            <strong>Study plan</strong>
            <span>{progress.completedCount} of {progress.totalCount} complete</span>
          </div>
        )}
        <div className={progress?.totalCount ? 'metric' : 'metric col-span-2'}>
          {!result ? <p role="status" className="text-muted">Checking skill coverage…</p>
            : result.failed ? (
              <>
                <Alert variant="error">Couldn’t load skill coverage.</Alert>
                <button className="text-link" type="button" onClick={retry}>Retry coverage</button>
              </>
            ) : (
              <>
                {coverage.requiredCount > 0 && <Ring percent={coverage.coveragePercent} green />}
                <strong>Skill coverage</strong>
                <span>{coverage.requiredCount ? coverage.matchedCount + ' of ' + coverage.requiredCount + ' required'
                  : coverage.preferred.length ? 'No required skills' : 'No confirmed job yet'}</span>
              </>
            )}
        </div>
      </div>
      {coverage && (
        <p className="px-5 pb-4 text-sm text-muted">
          Coverage compares saved skills with required skills. Completing an exercise leaves your skills unchanged.
        </p>
      )}
      <Link className="panel-link" to="/gaps">Review skill gaps <ArrowRight size={16} aria-hidden="true" /></Link>
    </section>
  );
}

export default function PersonalOverview(props) {
  const { api, session, goalEditor, dirty, waiting, saving } = props;
  // Plan review belongs on /plan. Opening Home only reads saved data.
  const model = usePlan({ ...props, autoReview: false });
  const { data, dialog, open, message, reload } = model;
  const { result, retry } = useComparison(api, session, waiting);
  const plan = data?.plan;
  const today = plan?.days.find((day) => day.date === plan.today);
  const showMissed = today?.tasks.length === 0 && plan.missed.length > 0;

  return (
    <>
      <div className="page-heading">
        <h1 tabIndex={-1}>Overview</h1>
        {session.studentId && (
          <Link className="text-link text-sm" to="/overview/sample">View sample overview <ArrowRight size={16} aria-hidden="true" /></Link>
        )}
      </div>
      {message && <PlanMessage message={message} />}
      {(dirty || goalEditor.dirty) && (
        <Alert className="mb-4 text-sm" variant="warning">Overview uses saved information. Your unsaved edits are still in the editor.</Alert>
      )}
      {data?.goal && <Goal goal={data.goal} plan={plan} />}
      {plan && (!showMissed || plan.reviewReasons.some((key) => key !== 'MISSED_TASKS')) && (
        <ReviewNotice plan={plan}>
          {!showMissed && <Link className="font-bold underline" to="/plan">Review schedule</Link>}
        </ReviewNotice>
      )}
      <div className="overview-panels">
        {!data ? (
          <p role="status" className="text-muted">{waiting || saving ? 'Waiting for your save…' : 'Loading your study plan…'}</p>
        ) : data.failed ? (
          <section className="panel p-5">
            <PlanLoadError catalogueUnavailable={data.catalogueUnavailable} fallback="Couldn’t load your study plan." />
            <Button variant="secondary" onClick={reload}>Retry plan</Button>
          </section>
        ) : plan ? (
          <Today plan={plan} today={today} showMissed={showMissed} open={open} />
        ) : <FirstPlan goal={data.goal} comparison={result?.comparison} />}
        <Progress progress={plan?.progress} result={result} retry={retry} />
      </div>
      {plan?.activity !== undefined && <StudyActivity activity={plan.activity} timeZone={plan.goal.timeZone} />}
      {plan?.gapsWithoutExercises.length > 0 && (
        <div className="mt-5"><Independent gaps={plan.gapsWithoutExercises} /></div>
      )}
      {dialog?.task && plan && <ExerciseDialog key={dialog.task.taskId} {...model} plan={plan} saving={saving} />}
    </>
  );
}
