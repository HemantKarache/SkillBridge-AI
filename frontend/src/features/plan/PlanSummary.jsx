import { useLayoutEffect, useRef } from 'react';
import { CalendarDays, Clock3, Globe } from 'lucide-react';
import bridge from '../../assets/bridge.svg';
import Alert from '../../components/ui/Alert.jsx';
import { dateLabel } from './Exercises.jsx';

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

export function PlanMessage({ message }) {
  const notice = useRef(null);
  // Saving replaces the schedule, including the control that opened the dialog.
  useLayoutEffect(() => {
    if (!message.passive) notice.current.focus();
  }, [message]);

  return (
    <Alert ref={notice} tabIndex={-1} className="mb-4 scroll-mt-5 text-sm"
      variant={message.warning ? 'warning' : 'success'}>
      {message.warning || message.note}
    </Alert>
  );
}

export function PlanLoadError({ catalogueUnavailable, fallback }) {
  return (
    <Alert variant="error" className="mb-4">
      {catalogueUnavailable
        ? 'The exercise catalogue for your saved plan is unavailable. Your plan and progress are still saved. Try again later.'
        : fallback}
    </Alert>
  );
}

export function reviewText(plan) {
  return plan.reviewReasons.map((key) => changes[key] ?? 'Your plan needs review.').join(' ');
}

export function ReviewNotice({ plan, children }) {
  if (!plan.reviewReasons.length) return null;
  return (
    <Alert variant="warning" className="mb-5 text-sm">
      {reviewText(plan)}{' '}
      {children}
    </Alert>
  );
}

export function GoalBanner({ goal, label, compact, children }) {
  return (
    <section className={compact ? 'goal-banner saved-plan' : 'goal-banner'}>
      <img src={bridge} alt="" width="720" height="270" />
      <div>
        <p className="eyebrow">{label}</p>
        <h2 className="wrap-anywhere">{goal.goalRev ? <bdi>{goal.targetRole}</bdi> : 'Set your study goal'}</h2>
        {goal.goalRev > 0 && (
          <div className="goal-meta">
            <span><CalendarDays size={16} aria-hidden="true" /> By {dateLabel(goal.deadline)}</span>
            <span><Clock3 size={16} aria-hidden="true" /> {goal.dailyMinutes} min / day</span>
            <span className="min-w-0 wrap-anywhere"><Globe size={16} aria-hidden="true" /> {goal.timeZone}</span>
          </div>
        )}
        {children}
      </div>
    </section>
  );
}
