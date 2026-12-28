import { addDays, deviceZone, isCalendarDate, localDay } from '../../calendar.js';
import { stripText } from '../../inputText.js';
import { parseMinutes } from './studyTime.js';

export const fieldMessages = {
  targetRole: 'Enter a target role of up to 160 characters on one line.',
  deadline: 'Choose today or a later date in your selected time zone.',
  timeZone: 'Choose a time zone such as Asia/Kolkata or UTC.',
  dailyMinutes: 'Enter a whole number from 1 to 1,440.',
};

export function initialGoal(zone = deviceZone(), now = new Date()) {
  const today = localDay(zone, now);
  return {
    targetRole: '', deadline: addDays(today || localDay('UTC', now), 6),
    timeZone: today ? zone : 'UTC', dailyMinutes: '60',
  };
}

export function goalPayload(values, goalRev) {
  return {
    targetRole: stripText(values.targetRole),
    deadline: values.deadline,
    dailyMinutes: parseMinutes(values.dailyMinutes),
    timeZone: values.timeZone.trim(),
    goalRev,
  };
}

export function goalErrors(goal, now = new Date()) {
  const errors = {};
  const { targetRole, deadline, timeZone, dailyMinutes } = goal;
  if (!targetRole.trim()) errors.targetRole = 'Enter the role you want to prepare for.';
  else if ([...targetRole].length > 160 || /[\p{Cc}\p{Cs}\u2028\u2029]/u.test(targetRole)) {
    errors.targetRole = fieldMessages.targetRole;
  }
  const today = localDay(timeZone, now);
  if (!isCalendarDate(deadline)) errors.deadline = 'Choose a valid deadline.';
  else if (today && deadline < today) errors.deadline = fieldMessages.deadline;
  if (!today) errors.timeZone = fieldMessages.timeZone;
  if (dailyMinutes === null) errors.dailyMinutes = fieldMessages.dailyMinutes;
  return errors;
}

export function isDirty({ saved, values, defaults }) {
  const baseline = saved.goalRev ? saved : defaults;
  return Object.keys(values).some((key) => values[key] !== String(baseline[key]));
}
