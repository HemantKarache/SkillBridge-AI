import { addDays, isCalendarDate } from '../calendar.js';
import { ApiError } from './http.js';

const count = (value) => Number.isSafeInteger(value) && value >= 0;
const text = (value) => typeof value === 'string' && value.trim().length > 0;
const date = (value) => text(value) && isCalendarDate(value);
const instant = (value) => text(value) && Number.isFinite(Date.parse(value));
const list = (items, valid) => Array.isArray(items) && items.every(valid);

function check(valid) {
  if (!valid) throw new ApiError('INVALID_RESPONSE');
}

export function taskKey(id) {
  return text(id) && id.length <= 96 && /^[a-z][a-z0-9]*(-[a-z0-9]+)*$/.test(id);
}

export function previewKey(id) {
  return text(id) && /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/.test(id);
}

export function receipt(data, id) {
  check(data?.taskId === id && instant(data.completedAt) && count(data.minutesUsed) && data.minutesUsed > 0);
  return data;
}

// Each exercise belongs to exactly one section. An incomplete reply could otherwise
// look like a finished day, or offer a confirmation for a different schedule.
function schedule(plan, preview, validateGoal) {
  check(plan && count(plan.planRev) && count(plan.progressRev) && date(plan.today)
    && count(plan.minutesUsedToday) && plan.goal && plan.goal.goalRev > 0
    && (preview ? plan.approvedAt === null : plan.planRev > 0 && instant(plan.approvedAt)));
  const goal = validateGoal(plan.goal);
  const ids = new Set();
  function exercise(task) {
    if (!taskKey(task?.taskId) || ids.has(task.taskId)) return false;
    ids.add(task.taskId);
    return [task.title, task.skill, task.whySelected, task.completionCheck].every(text)
      && count(task.minutes) && task.minutes > 0 && list(task.prerequisites, taskKey);
  }
  let last = '';
  check(list(plan.days, (day) => {
    if (!date(day?.date) || day.date <= last || day.date < plan.today || day.date > goal.deadline) return false;
    last = day.date;
    return count(day.availableMinutes) && list(day.tasks, exercise)
      && day.scheduledMinutes === day.tasks.reduce((total, task) => total + task.minutes, 0);
  }));
  check(plan.today > goal.deadline || plan.days[0]?.date === plan.today);
  check(list(plan.missed, (item) => date(item?.scheduledOn) && item.scheduledOn < plan.today && exercise(item.task))
    && list(plan.unscheduled, (item) => exercise(item?.task) && list(item.blockedBy, taskKey)
      && ['DEFERRED', 'BLOCKED', 'TOO_LONG', 'NO_TIME'].includes(item.reason))
    && list(plan.completed, (item) => exercise(item?.task) && instant(item.completedAt)
      && count(item.minutesUsed) && item.minutesUsed > 0)
    && list(plan.gapsWithoutExercises, text) && list(plan.reviewReasons, text));
  const done = plan.completed.length;
  check(plan.progress?.completedCount === done && plan.progress.totalCount === ids.size
    && plan.progress.percent === (ids.size ? Math.round(100 * done / ids.size) : null));
  return { ...plan, goal };
}

// An older server may omit activity. A bad chart must never hide the approved schedule.
function validActivity({ activity, today, minutesUsedToday }) {
  const { days, currentStreak, longestStreak } = activity ?? {};
  if (!count(currentStreak) || !count(longestStreak) || longestStreak < currentStreak
    || !Array.isArray(days) || days.length !== 7) return false;
  const valid = days.every((day, index) => day?.date === addDays(today, index - 6)
    && list(day.exercises, (item) => (item?.title === null || text(item?.title))
      && count(item.minutes) && item.minutes > 0));
  if (!valid) return false;
  const minutes = days.map((day) => day.exercises.reduce((sum, item) => sum + item.minutes, 0));
  return minutes[6] === minutesUsedToday && count(minutes.reduce((sum, value) => sum + value, 0));
}

export function currentPlan(data, validateGoal) {
  if (data.plan === null) return null;
  const plan = schedule(data.plan, false, validateGoal);
  if (plan.activity !== undefined && !validActivity(plan)) plan.activity = null;
  return plan;
}

export function proposal(data, validateGoal) {
  const plan = schedule(data.plan, true, validateGoal);
  const held = plan.unscheduled.filter((item) => item.reason === 'DEFERRED');
  const dates = new Map(plan.days.flatMap((day) => day.tasks.map((task) => [task.taskId, day.date])));
  check(previewKey(data.previewId) && list(data.deferred, taskKey) && data.deferred.length === held.length
    && held.every(({ task }) => data.deferred.includes(task.taskId))
    && list(data.moves, (move) => date(move?.from) && date(move.to) && dates.get(move.exerciseKey) === move.to));
  return { previewId: data.previewId, plan, moves: data.moves, deferred: data.deferred };
}
