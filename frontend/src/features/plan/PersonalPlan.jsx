import { ArrowRight, CalendarDays, CalendarPlus, Clock3, Globe, SlidersHorizontal } from 'lucide-react';
import { Link } from 'react-router';
import bridge from '../../assets/bridge.svg';
import Alert from '../../components/ui/Alert.jsx';
import Button from '../../components/ui/Button.jsx';
import Ring from '../../components/ui/Ring.jsx';
import { dateLabel, ExerciseDialog, History, Schedule } from './Exercises.jsx';
import PlanReview from './PlanReview.jsx';
import usePlan from './usePlan.js';

const changes = {
  SKILLS_CHANGED: 'Your saved skills changed.',
  JOB_CHANGED: 'Your job requirements changed.',
  GOAL_CHANGED: 'Your goal changed.',
  CATALOGUE_CHANGED: 'The exercise catalogue changed.',
  DEADLINE_PASSED: 'Your deadline has passed. Choose a new deadline to reschedule.',
  MISSED_TASKS: 'You have missed exercises.',
  OVER_BUDGET: 'Today’s exercises exceed your remaining time.',
  PREREQUISITE_COMPLETED: 'A completed prerequisite may unlock more work.',
};

function Banner({ goal, plan, review }) {
  return (
    <section className={plan ? 'goal-banner saved-plan' : 'goal-banner'}>
      <img src={bridge} alt="" width="720" height="270" />
      <div>
        <p className="eyebrow">{plan ? 'Approved schedule' : 'Get started'}</p>
        <h2 className="wrap-anywhere">{goal.goalRev ? <bdi>{goal.targetRole}</bdi> : 'Set your study goal'}</h2>
        {goal.goalRev ? (
          <>
            <div className="goal-meta">
              <span><CalendarDays size={16} aria-hidden="true" /> By {dateLabel(goal.deadline)}</span>
              <span><Clock3 size={16} aria-hidden="true" /> {goal.dailyMinutes} min / day</span>
              <span className="min-w-0 wrap-anywhere"><Globe size={16} aria-hidden="true" /> {goal.timeZone}</span>
            </div>
            {plan && plan.progress.totalCount > 0 && (
              <p className="mb-4 text-sm font-bold text-banner-ink split:hidden">
                {plan.progress.completedCount} of {plan.progress.totalCount} exercises complete
              </p>
            )}
            {!plan && <p className="mb-4 max-w-[42ch] text-banner-ink">Preview exercises for the required skills missing from your profile. Confirm the schedule when it fits.</p>}
            <Button className="w-fit px-4" onClick={review}>
              {plan ? <SlidersHorizontal size={17} aria-hidden="true" /> : <CalendarPlus size={17} aria-hidden="true" />}
              {plan ? 'Adjust plan' : 'Preview my plan'}
            </Button>
          </>
        ) : (
          <>
            <p className="mt-2 mb-5 text-banner-ink">Save your target role, deadline and daily study time to start planning.</p>
            <Link className="button button-primary w-fit px-4" to="/profile#study-goal">Set up study goal <ArrowRight size={17} aria-hidden="true" /></Link>
          </>
        )}
      </div>
    </section>
  );
}

function Progress({ plan }) {
  const { percent, completedCount, totalCount } = plan.progress;
  return (
    <section className="panel">
      <div className="panel-heading"><h2>Plan progress</h2></div>
      <div className="flex flex-wrap items-center gap-5 p-5">
        {percent !== null && <Ring percent={percent} green={percent === 100} />}
        <div className="flex-[1_1_8rem]">
          <strong>{totalCount ? completedCount + ' of ' + totalCount + ' complete' : 'No exercises'}</strong>
          <p className="mt-1 text-sm text-muted">{plan.minutesUsedToday} min completed today</p>
          {plan.unscheduled.length > 0 && <p className="mt-1 text-sm text-warning">{plan.unscheduled.length} unscheduled</p>}
        </div>
      </div>
      <Link className="panel-link" to="/gaps">Review skill gaps <ArrowRight size={16} aria-hidden="true" /></Link>
    </section>
  );
}

export default function PersonalPlan(props) {
  const { api, session, goalEditor, saving, dirty } = props;
  const model = usePlan(props);
  const { data, dialog, open, message, reload } = model;
  const plan = data?.plan;
  const draft = goalEditor.state;
  const sameGoal = draft.saved?.goalRev === plan?.goal.goalRev;
  const ready = data && !data.failed;
  return (
    <>
      <div className="page-heading">
        <h1 tabIndex={-1}>Study plan</h1>
        <Link className="text-link text-sm" to="/plan/sample">View sample plan <ArrowRight size={16} aria-hidden="true" /></Link>
      </div>
      {message && <Alert className="mb-4 text-sm" variant={message.warning ? 'warning' : 'success'}>{message.warning || message.note}</Alert>}
      {dirty && <Alert className="mb-4 text-sm" variant="warning">Only saved skills and confirmed requirements count. Your edits stay separate.</Alert>}
      {goalEditor.dirty && ready && (
        <Alert className="mb-4 text-sm" variant="warning">
          You have unsaved goal edits.{' '}
          {draft.needsPlan && sameGoal
            ? <button type="button" className="cursor-pointer font-bold underline" onClick={() => open({ review: true, useDraft: true })}>Preview goal changes</button>
            : <Link to="/profile#study-goal" className="font-bold underline">Review goal edits</Link>}
        </Alert>
      )}
      {!data ? <p role="status" className="text-muted">{props.waiting || saving ? 'Waiting for your save…' : 'Loading your study plan…'}</p>
        : data.failed ? (
          <section className="panel max-w-lg p-6">
            <Alert variant="error" className="mb-4">We couldn’t load your study plan. Check your connection and try again.</Alert>
            <Button variant="secondary" onClick={reload}>Retry plan</Button>
          </section>
        ) : (
          <>
            <Banner goal={data.goal} plan={plan} review={() => open({ review: true })} />
            {plan ? (
              <>
                {plan.reviewReasons.length > 0 && (
                  <Alert variant="warning" className="mb-5 text-sm">
                    {plan.reviewReasons.map((key) => changes[key] ?? 'Your plan needs review.').join(' ')}{' '}
                    <button type="button" className="cursor-pointer font-bold underline" onClick={() => open({ review: true })}>Review schedule</button>
                  </Alert>
                )}
                <div className="overview-panels items-start">
                  <Schedule plan={plan} open={open} />
                  <div className="grid min-w-0 gap-4">
                    <Progress plan={plan} />
                    <History plan={plan} open={open} />
                  </div>
                </div>
              </>
            ) : (
              <div className="flex flex-wrap gap-x-6 text-sm">
                <Link className="text-link" to="/job">Review target job</Link>
                <Link className="text-link" to="/gaps">Check skill gaps</Link>
                {data.goal.goalRev > 0 && <Link className="text-link" to="/profile#study-goal">Edit study goal</Link>}
              </div>
            )}
            {dialog?.review && <PlanReview api={api} studentId={session.studentId} model={model} saving={saving}
              draftGoal={dialog.useDraft && sameGoal ? draft.values : null} />}
            {dialog?.task && <ExerciseDialog key={dialog.task.taskId} {...model} plan={plan} saving={saving} />}
          </>
        )}
    </>
  );
}
