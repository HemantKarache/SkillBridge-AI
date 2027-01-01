import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import App from '../src/app/App.jsx';
import { at, day, endpoint, goal, plan, progressed, receipt, rest } from './planExample.js';
import { emptyGoal, noJob } from './overviewExample.js';

const comparison = {
  matchedRequired: ['Git'], missingRequired: ['React', 'GraphQL'], preferred: ['Docker'],
  matchedCount: 1, requiredCount: 3, coveragePercent: 33,
};
const emptyDay = { ...day, scheduledMinutes: 0, tasks: [] };
const unavailable = () => Response.json({ message: 'private error' }, { status: 500 });
const guest = () => Response.json({ code: 'AUTHENTICATION_REQUIRED' }, { status: 401 });
const link = (name) => screen.getByRole('link', { name });
const click = (name) => fireEvent.click(screen.getByRole('button', { name }));
const visible = (text) => screen.findByText(text, {}, { timeout: 3000 });
const showPlan = (value) => read.mockImplementation(() => Response.json({ plan: value }));
const showCoverage = (value) => gaps.mockImplementation(() => Response.json(value));

let session, read, getGoal, gaps, complete, fetcher;
beforeEach(() => {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  HTMLDialogElement.prototype.showModal = function () { this.open = true; };
  HTMLDialogElement.prototype.close = function () { this.open = false; };
  session = vi.fn(() => Response.json({ studentId: 42 }));
  read = vi.fn(() => Response.json({ plan }));
  getGoal = vi.fn(() => Response.json(goal));
  gaps = vi.fn(() => Response.json(comparison));
  complete = vi.fn(() => Response.json(receipt));
  fetcher = vi.fn((path, options) => {
    if (path === '/api/session') return session();
    if (path === '/api/me/plan') return read(options);
    if (path === '/api/me/skill-gap') return gaps(options);
    if (path === '/api/me/goal') return getGoal(options);
    if (path === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'example' });
    if (path === '/api/me/plan/tasks/http-rest/completion') return complete(options);
    throw new Error('Unexpected request');
  });
  vi.stubGlobal('fetch', fetcher);
});

afterEach(() => {
  cleanup();
  delete HTMLDialogElement.prototype.showModal;
  delete HTMLDialogElement.prototype.close;
  vi.unstubAllGlobals();
});

function open(path = '/') {
  render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>);
}

test('waits for identity before showing anything personal or loading a sample', async () => {
  let finish;
  session.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
  open();
  expect(screen.queryByText('Sample workspace')).toBeNull();
  expect(screen.queryByText(/%/)).toBeNull();
  await act(async () => finish(guest()));
  expect(await visible('Sample workspace')).toBeVisible();
  expect(fetcher.mock.calls.map(([path]) => path)).toEqual(['/api/session']);
});

test('keeps the sample accessible without loading private data until returning home', async () => {
  open('/overview/sample');
  await visible('Sample progress');
  expect(screen.getByRole('link', { current: 'page' })).toHaveAttribute('href', '/');
  expect(link('View sample plan')).toHaveAttribute('href', '/plan/sample');
  expect(link('Review sample gaps')).toHaveAttribute('href', '/gaps/sample');
  expect(read).not.toHaveBeenCalled();
  expect(gaps).not.toHaveBeenCalled();
  fireEvent.click(link('Back to my overview'));
  await visible(goal.targetRole);
  expect(screen.queryByText('Sample workspace')).toBeNull();
});

test('guides a new student to goal and job setup without invented scores', async () => {
  showPlan(null);
  showCoverage(noJob);
  getGoal.mockImplementation(() => Response.json(emptyGoal));
  open();
  await visible('No confirmed job yet');
  await visible('Set your study goal');
  expect(link('Set up study goal')).toHaveAttribute('href', '/profile#study-goal');
  expect(link('Set up target job')).toHaveAttribute('href', '/job');
  expect(link('Edit my skills')).toHaveAttribute('href', '/profile');
  expect(screen.queryByText(/%/)).toBeNull();
  expect(screen.queryByText('Sample workspace')).toBeNull();
});

test('distinguishes a preferred-only job from no job', async () => {
  showPlan(null);
  showCoverage({ ...noJob, preferred: ['Docker'] });
  open();
  await visible('No required skills');
  await visible(goal.targetRole);
  expect(link('Review target job')).toHaveAttribute('href', '/job');
  expect(screen.queryByText(/%/)).toBeNull();
});

test('shows a real zero for missing requirements before the first plan', async () => {
  showPlan(null);
  showCoverage({ ...noJob, missingRequired: ['SQL'], requiredCount: 1, coveragePercent: 0 });
  open();
  await visible('0%');
  await visible('Build your first plan');
  expect(link('Open study plan')).toHaveAttribute('href', '/plan');
  expect(getGoal).toHaveBeenCalledOnce();
  expect(screen.queryByText(/of 0 complete/)).toBeNull();
});

test('flags a past deadline on a saved goal without a plan', async () => {
  showPlan(null);
  getGoal.mockImplementation(() => Response.json({ ...goal, deadline: '2001-01-01' }));
  open();
  await visible(/Choose a new deadline/);
  expect(link('Edit study goal')).toHaveAttribute('href', '/profile#study-goal');
});

test('uses the approved goal and server day with separate progress, coverage and independent gaps', async () => {
  showPlan(progressed);
  open();
  await visible('50%');
  await visible('33%');
  expect(screen.getByText('1 of 2 complete')).toBeVisible();
  expect(screen.getByText('1 of 3 required')).toBeVisible();
  expect(screen.getByText('GraphQL')).toBeVisible();
  expect(screen.getByText('Independent practice')).toBeVisible();
  expect(screen.getByText(/Today · .*3 Apr 2099/)).toBeVisible();
  expect(screen.getByText('60 min scheduled')).toBeVisible();
  expect(screen.getByText('60 min completed today · 60 min left in your budget')).toBeVisible();
  expect(screen.getByText('Asia/Kolkata')).toBeVisible();
  expect(screen.queryByText(rest.title)).toBeNull();
  expect(link('Review skill gaps')).toHaveAttribute('href', '/gaps');
  expect(link('View study plan')).toHaveAttribute('href', '/plan');
  expect(getGoal).not.toHaveBeenCalled();
  expect(new Set(fetcher.mock.calls.map(([path]) => path)))
    .toEqual(new Set(['/api/session', '/api/me/plan', '/api/me/skill-gap']));
  expect(fetcher.mock.calls.every(([, options]) => options.method === 'GET')).toBe(true);
});

test('uses the next scheduled date even if the next calendar day is empty', async () => {
  showPlan({ ...plan, days: [{ ...emptyDay, availableMinutes: 0 }, { ...day, date: goal.deadline }],
    minutesUsedToday: 120 });
  open();
  await visible('No more exercises scheduled for today.');
  expect(screen.getByText(/Next · .*5 Apr 2099/)).toBeVisible();
  expect(screen.getByText(/Review HTTP and REST.*1 more/)).toBeVisible();
  expect(screen.queryByRole('button', { name: /Review HTTP/ })).toBeNull();
  expect(screen.getByText(/120 min completed today · 0 min left/)).toBeVisible();
});

test('shows the missed exercises on an empty day without requesting a preview', async () => {
  showPlan({ ...plan, days: [emptyDay], reviewReasons: ['MISSED_TASKS'],
    missed: [{ scheduledOn: '2099-04-01', task: rest }, { scheduledOn: '2099-04-02', task: endpoint }] });
  open();
  await visible('2 missed exercises');
  const today = within(screen.getByRole('region', { name: 'Today’s exercises' }));
  expect(today.getByText('120 min total')).toBeVisible();
  expect(today.getByText(rest.title)).toBeVisible();
  expect(today.getByText(endpoint.title)).toBeVisible();
  expect(today.getByText(/1 Apr 2099/)).toHaveAttribute('datetime', '2099-04-01');
  expect(today.getAllByText('60 min')).toHaveLength(2);
  expect(today.queryByText(/No more exercises/)).toBeNull();
  expect(screen.queryByText(/You have missed exercises/)).toBeNull();
  expect(link('Review schedule')).toHaveAttribute('href', '/plan');
  expect(fetcher.mock.calls.every(([, options]) => options.method === 'GET')).toBe(true);
});

test('limits the list to three while counting all missed minutes and keeping the next scheduled day', async () => {
  const missed = [30, 45, 60, 15].map((minutes, i) => ({
    scheduledOn: i < 2 ? '2099-04-01' : '2099-04-02',
    task: { ...rest, taskId: 'task-' + i, title: 'Practice ' + i, minutes },
  }));
  showPlan({ ...plan, days: [emptyDay, { ...day, date: goal.deadline }], missed,
    reviewReasons: ['MISSED_TASKS'], progress: { ...plan.progress, totalCount: 6 } });
  open();
  await visible('4 missed exercises');
  expect(screen.getByText('150 min total')).toBeVisible();
  expect(screen.getAllByText(/^Practice /).map((item) => item.textContent))
    .toEqual(['Practice 0', 'Practice 1', 'Practice 2']);
  expect(screen.getByText('+ 1 more missed')).toBeVisible();
  expect(screen.getByText(/Next · .*5 Apr 2099/)).toBeVisible();
});

test('keeps scheduled exercises first when there is also missed work', async () => {
  showPlan({ ...plan, reviewReasons: ['MISSED_TASKS'], progress: { ...plan.progress, totalCount: 3 },
    missed: [{ scheduledOn: '2099-04-02', task: { ...rest, taskId: 'earlier', title: 'Earlier task' } }] });
  open();
  await visible('1 missed · 0 unscheduled');
  expect(screen.getByRole('button', { name: /Review HTTP/ })).toBeVisible();
  expect(screen.queryByText('Earlier task')).toBeNull();
  expect(screen.getByText(/You have missed exercises/)).toBeVisible();
  expect(link('Review schedule')).toHaveAttribute('href', '/plan');
});

test('keeps other review reasons and unscheduled counts alongside a single missed exercise', async () => {
  showPlan({ ...plan, days: [emptyDay], reviewReasons: ['MISSED_TASKS', 'JOB_CHANGED'],
    missed: [{ scheduledOn: '2099-04-02', task: rest }],
    unscheduled: [{ task: endpoint, reason: 'BLOCKED', blockedBy: [rest.taskId] }] });
  open();
  await visible('1 missed exercise');
  expect(screen.getByText('1 unscheduled')).toBeVisible();
  expect(screen.getByText(/missed exercises.*job requirements changed/)).toBeVisible();
  expect(link('Review schedule')).toHaveAttribute('href', '/plan');
  expect(screen.queryByRole('dialog')).toBeNull();
  expect(fetcher.mock.calls.every(([, options]) => options.method === 'GET')).toBe(true);
  expect(screen.getByText('0 of 2 complete')).toBeVisible();
});

test('retains progress when the plan has expired and there is no current day', async () => {
  showPlan({ ...progressed, days: [], today: '2099-04-06', minutesUsedToday: 0,
    reviewReasons: ['DEADLINE_PASSED'], missed: [{ task: endpoint, scheduledOn: day.date }] });
  open();
  await visible('This schedule has ended.');
  expect(screen.getByText(/Your deadline has passed/)).toBeVisible();
  expect(screen.getByText('1 of 2 complete')).toBeVisible();
  expect(screen.queryByText(/min left in your budget/)).toBeNull();
});

test('avoids dividing by zero on an independent-practice-only plan', async () => {
  showPlan({ ...plan, days: [emptyDay], progress: { percent: null, totalCount: 0, completedCount: 0 } });
  open();
  await visible('This plan has only independent practice.');
  await visible('33%');
  expect(screen.getAllByText(/%/)).toHaveLength(1);
  expect(screen.getByText('GraphQL')).toBeVisible();
});

test('distinguishes finishing the plan from matching all required skills', async () => {
  showPlan({ ...progressed, days: [emptyDay], completed: [...progressed.completed, { task: endpoint, completedAt: at, minutesUsed: 60 }],
    minutesUsedToday: 120, progress: { completedCount: 2, totalCount: 2, percent: 100 } });
  open();
  await visible('All exercises completed.');
  await visible('33%');
  expect(screen.getByText('100%')).toBeVisible();
  expect(screen.getByText('2 of 2 complete')).toBeVisible();
});

test('shows full coverage independently of a changed plan', async () => {
  showCoverage({ ...noJob, matchedRequired: ['Git'], matchedCount: 1, requiredCount: 1, coveragePercent: 100 });
  showPlan({ ...plan, reviewReasons: ['SKILLS_CHANGED'] });
  open();
  await visible('100%');
  await visible('0%');
  expect(screen.getByText(/Your saved skills changed/)).toBeVisible();
  expect(screen.getByText('1 of 1 required')).toBeVisible();
});

test('checks prerequisites and reloads the schedule once after explicit completion', async () => {
  open();
  await visible(endpoint.title);
  click(/Build an endpoint/);
  const dialog = within(screen.getByRole('dialog'));
  expect(dialog.queryByRole('button', { name: 'Mark complete' })).toBeNull();
  fireEvent.click(dialog.getByRole('button', { name: rest.title }));
  expect(screen.getByText(rest.completionCheck)).toBeVisible();
  expect(complete).not.toHaveBeenCalled();
  showPlan(progressed);
  click('Mark complete');
  await visible('1 of 2 complete');
  expect(screen.getByText(/Exercise completed/)).toHaveFocus();
  expect(screen.queryByRole('dialog')).toBeNull();
  expect(screen.getByText('33%')).toBeVisible();
  expect(complete).toHaveBeenCalledOnce();
  expect(complete.mock.calls[0][0].method).toBe('PUT');
  expect(read).toHaveBeenCalledTimes(2);
});

test('recovers a lost completion reply by reading the saved plan without repeating the write', async () => {
  complete.mockImplementation(() => { throw new TypeError('private error'); });
  open();
  await visible(rest.title);
  click(/Review HTTP/);
  showPlan(progressed);
  click('Mark complete');
  expect(await visible(/couldn’t confirm completion/)).toHaveFocus();
  await visible('1 of 2 complete');
  expect(complete).toHaveBeenCalledOnce();
  expect(screen.queryByText(/private error/)).toBeNull();
});

test('a failed plan read keeps real coverage and only retries the plan', async () => {
  read.mockImplementationOnce(unavailable);
  open();
  await visible('Retry plan');
  await visible('33%');
  expect(screen.queryByText('Set your study goal')).toBeNull();
  expect(screen.queryByText('Sample workspace')).toBeNull();
  click('Retry plan');
  await visible(rest.title);
  expect(gaps).toHaveBeenCalledOnce();
  expect(getGoal).not.toHaveBeenCalled();
});

test('a failed goal read is retryable and does not send an existing student to setup', async () => {
  showPlan(null);
  getGoal.mockImplementationOnce(unavailable);
  open();
  await visible('Retry plan');
  expect(screen.queryByText('Set up study goal')).toBeNull();
  click('Retry plan');
  await visible(goal.targetRole);
});

test('invalid coverage cannot hide the plan or masquerade as no job', async () => {
  gaps.mockImplementationOnce(() => Response.json({ ...comparison, coveragePercent: 95 }));
  open();
  await visible('Retry coverage');
  await visible(rest.title);
  expect(screen.queryByText('No confirmed job yet')).toBeNull();
  expect(screen.queryByText('95%')).toBeNull();
  click('Retry coverage');
  await visible('33%');
  expect(read).toHaveBeenCalledOnce();
});

test('ignores late plan and coverage responses after navigation', async () => {
  let finishPlan, finishGaps;
  read.mockImplementationOnce(() => new Promise((resolve) => { finishPlan = resolve; }));
  gaps.mockImplementationOnce(() => new Promise((resolve) => { finishGaps = resolve; }));
  open();
  await waitFor(() => expect(gaps).toHaveBeenCalledOnce());
  fireEvent.click(link('View sample overview'));
  expect(read.mock.calls[0][0].signal.aborted).toBe(true);
  expect(gaps.mock.calls[0][0].signal.aborted).toBe(true);
  await act(async () => {
    finishPlan(Response.json({ plan }));
    finishGaps(Response.json(comparison));
  });
  expect(screen.getByText('Sample progress')).toBeVisible();
  expect(screen.queryByText(goal.targetRole)).toBeNull();
  expect(screen.queryByText('33%')).toBeNull();
});

test('refreshes both reads on focus without starting a preview', async () => {
  open();
  await visible(rest.title);
  await visible('33%');
  showPlan(progressed);
  showCoverage(noJob);
  fireEvent.focus(window);
  await visible('No confirmed job yet');
  await visible('1 of 2 complete');
  expect(screen.queryByText('33%')).toBeNull();
  expect(fetcher.mock.calls.every(([, options]) => options.method === 'GET')).toBe(true);
});

test('closes a private exercise on session expiry', async () => {
  open();
  await visible(rest.title);
  click(/Review HTTP/);
  expect(screen.getByText(rest.completionCheck)).toBeVisible();
  session.mockImplementation(guest);
  fireEvent.focus(window);
  await visible('Guest preview');
  expect(screen.queryByRole('dialog')).toBeNull();
  expect(screen.queryByText(goal.targetRole)).toBeNull();
  expect(screen.queryByText('GraphQL')).toBeNull();
  expect(complete).not.toHaveBeenCalled();
});

test('drops the previous schedule and coverage when the browser changes accounts', async () => {
  open();
  await visible(goal.targetRole);
  await visible('33%');
  session.mockImplementation(() => Response.json({ studentId: 99 }));
  showPlan(null);
  showCoverage(noJob);
  getGoal.mockImplementation(() => Response.json(emptyGoal));
  fireEvent.focus(window);
  await visible('Set your study goal');
  await visible('No confirmed job yet');
  expect(screen.queryByText('33%')).toBeNull();
  expect(screen.queryByText('GraphQL')).toBeNull();
  expect(screen.queryByText(goal.targetRole)).toBeNull();
});

test('missing saved exercise content leaves skill coverage available and allows a plan retry', async () => {
  read.mockImplementationOnce(() => Response.json({ code: 'CATALOGUE_UNAVAILABLE' }, { status: 503 }));
  open();
  await visible(/Your plan and progress are still saved/);
  await visible('33%');
  expect(screen.queryByText('Set your study goal')).toBeNull();
  click('Retry plan');
  await visible(rest.title);
  expect(gaps).toHaveBeenCalledOnce();
});

function week() {
  const dates = ['2099-03-28', '2099-03-29', '2099-03-30', '2099-03-31', '2099-04-01', '2099-04-02', '2099-04-03'];
  const days = dates.map((date) => ({ date, exercises: [] }));
  days[0].exercises.push({ title: 'Review SQL', minutes: 45 }, { title: null, minutes: 25 });
  days[6].exercises.push({ title: rest.title, minutes: 60 });
  return { days, currentStreak: 1, longestStreak: 8 };
}

test('summarises all credited minutes separately from current plan progress and shows each local day', async () => {
  showPlan({ ...progressed, progressRev: 10, activity: week() });
  open();
  await visible('Study activity');
  const chart = within(screen.getByRole('region', { name: 'Study activity' }));
  expect(chart.getByText('Last 7 days · Asia/Kolkata')).toBeVisible();
  expect(chart.getByText('130 min')).toBeVisible();
  expect(chart.getByText('3 exercises · 2 of 7 days active')).toBeVisible();
  expect(chart.getByText('1 day')).toBeVisible();
  expect(chart.getByText('8 days')).toBeVisible();
  expect(screen.getByText('1 of 2 complete')).toBeVisible();
  const bars = chart.getAllByRole('button');
  expect(bars).toHaveLength(7);
  expect(bars[6]).toHaveAttribute('aria-pressed', 'true');
  expect(chart.getByText(rest.title)).toBeVisible();
  expect(bars[0]).toHaveAccessibleName(/28 Mar 2099, 70 minutes, 2 exercises/);
  fireEvent.click(bars[0]);
  expect(chart.getByText('Archived exercise')).toBeVisible();
  expect(chart.getByText('Review SQL')).toBeVisible();
  expect(chart.getByText('25 min')).toBeVisible();
  expect(bars[6]).toHaveAttribute('aria-pressed', 'false');
  fireEvent.click(bars[1]);
  expect(chart.getByText('No exercises completed on this day.')).toBeVisible();
  expect(chart.queryByText('Review SQL')).toBeNull();
  expect(read).toHaveBeenCalledOnce();
  expect(fetcher.mock.calls.every(([, options]) => options.method === 'GET')).toBe(true);
});

test('shows a quiet week, then updates the chart from the saved completion without a second write', async () => {
  const days = week().days.map(({ date }) => ({ date, exercises: [] }));
  showPlan({ ...plan, activity: { days, currentStreak: 0, longestStreak: 0 } });
  open();
  await visible('No exercises completed in the last 7 days.');
  click(/Review HTTP/);
  const activity = week();
  activity.days[0].exercises = [];
  showPlan({ ...progressed, activity: { ...activity, longestStreak: 1 } });
  click('Mark complete');
  await visible('1 exercise · 1 of 7 days active');
  expect(screen.getByRole('button', { name: /3 Apr 2099, 60 minutes, 1 exercise/ })).toHaveAttribute('aria-pressed', 'true');
  expect(complete).toHaveBeenCalledOnce();
  expect(read).toHaveBeenCalledTimes(2);
});

test('keeps earlier activity after the last exercise leaves the plan and clears it on logout', async () => {
  const activity = week();
  activity.days[6].exercises = [];
  activity.currentStreak = 0;
  showPlan({ ...plan, activity, progressRev: 10, days: [emptyDay],
    progress: { completedCount: 0, totalCount: 0, percent: null } });
  open();
  await visible('Review SQL');
  expect(screen.getByRole('button', { name: /28 Mar 2099/ })).toHaveAttribute('aria-pressed', 'true');
  session.mockImplementation(guest);
  fireEvent.focus(window);
  await visible('Guest preview');
  expect(screen.queryByText('Study activity')).toBeNull();
  expect(screen.queryByText('Review SQL')).toBeNull();
});

test('a malformed activity summary does not hide the saved schedule or display partial history', async () => {
  showPlan({ ...plan, activity: week() });
  open();
  await visible('Study activity is temporarily unavailable.');
  expect(screen.getByText(endpoint.title)).toBeVisible();
  expect(screen.queryByText('Review SQL')).toBeNull();
  expect(screen.queryByText('Retry plan')).toBeNull();
});
