// @vitest-environment node
import { expect, test } from 'vitest';
import { addDays, isCalendarDate, localDay, studyDays } from '../src/calendar.js';
import { goalErrors, goalPayload, initialGoal } from '../src/features/profile/goalRules.js';

const now = new Date('2028-02-29T18:30:00Z');
const draft = { targetRole: 'Java Developer', deadline: '2028-03-01', timeZone: 'Asia/Kolkata', dailyMinutes: '90' };
const errors = (changes) => goalErrors(goalPayload({ ...draft, ...changes }, 0), now);

test('starts a seven-day window in the device zone, including today', () => {
  expect(initialGoal('Asia/Kolkata', now)).toEqual({
    timeZone: 'Asia/Kolkata', targetRole: '', dailyMinutes: '60', deadline: '2028-03-07',
  });
  expect(initialGoal('UTC', now).deadline).toBe('2028-03-06');
});

test('applies the proposed zone at the exact local midnight boundary', () => {
  const before = new Date(now.getTime() - 1);
  expect(localDay('Asia/Kolkata', before)).toBe('2028-02-29');
  expect(localDay('Asia/Kolkata', now)).toBe('2028-03-01');
  expect(errors({ deadline: '2028-02-29' })).toHaveProperty('deadline');
  expect(errors({ deadline: '2028-02-29', timeZone: 'America/New_York' })).toEqual({});
  expect(errors({})).toEqual({});
});

test('supports Java fixed offsets, including zero and the maximum offset', () => {
  expect(localDay('Z', now)).toBe('2028-02-29');
  expect(localDay('+05:30', now)).toBe('2028-03-01');
  expect(localDay('UTC-04:00', now)).toBe('2028-02-29');
  expect(localDay('GMT+18:00', now)).toBe('2028-03-01');
  expect(localDay('+18:01', now)).toBeNull();
});

test('counts calendar dates across clock changes, a leap day and a year boundary', () => {
  expect(studyDays('2028-03-11', '2028-03-13')).toBe(3);
  expect(studyDays('2028-11-04', '2028-11-06')).toBe(3);
  expect(studyDays('2028-02-28', '2028-03-01')).toBe(3);
  expect(addDays('2028-12-31', 1)).toBe('2029-01-01');
  expect(studyDays('2028-02-29', '2028-02-29')).toBe(1);
  expect(studyDays('2028-03-02', '2028-03-01')).toBeNull();
});

test.each(['', '2027-02-29', '2028-04-31', '2028-2-29', '10000-01-01'])('rejects invalid date %s', (deadline) => {
  expect(isCalendarDate(deadline)).toBe(false);
  expect(errors({ deadline })).toHaveProperty('deadline');
});

test('does not invent a local day when the time zone is invalid', () => {
  const problems = errors({ deadline: '2028-02-28', timeZone: 'No/Such_Zone' });
  expect(Object.keys(problems)).toEqual(['timeZone']);
  expect(localDay('a'.repeat(65), now)).toBeNull();
});

test('measures the trimmed role in code points and rejects invalid or blank text', () => {
  expect(errors({ targetRole: '  ' + '🚀'.repeat(160) + '  ' })).toEqual({});
  for (const targetRole of ['🚀'.repeat(161), ' \ufeff\u00a0', 'A\tB', 'A\u2028B', 'A\ud800B']) {
    expect(errors({ targetRole })).toHaveProperty('targetRole');
  }
});

test('maps typed minutes to whole numbers and sends just the five API fields', () => {
  expect(goalPayload({ ...draft, studentId: 9, targetRole: ' Java Developer ', dailyMinutes: ' 0090 ' }, 3))
    .toEqual({ ...draft, dailyMinutes: 90, goalRev: 3 });
  for (const dailyMinutes of ['0', '-1', '2.5', '1e3', '', '1441']) {
    expect(errors({ dailyMinutes })).toHaveProperty('dailyMinutes');
  }
  expect(errors({ dailyMinutes: '1' })).toEqual({});
  expect(errors({ dailyMinutes: '1440' })).toEqual({});
});
