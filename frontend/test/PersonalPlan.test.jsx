import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import App from '../src/app/App.jsx';
import { goal, rest, endpoint, day, plan, proposal, previewId, receipt, progressed } from './planExample.js';

const denied = (status, code, fields) => Response.json({ code, fields, message: 'Private detail' }, { status });
const button = (name) => screen.getByRole('button', { name });
const click = (name) => fireEvent.click(button(name));
const visit = (name) => fireEvent.click(screen.getByRole('link', { name }));
const waitForButton = (name) => screen.findByRole('button', { name }, { timeout: 3000 });
const inDialog = () => within(screen.getByRole('dialog'));
const confirmReady = () => waitFor(() => expect(button('Confirm plan')).toBeEnabled(), { timeout: 3000 });
const setTime = (value) => fireEvent.change(screen.getByLabelText('Daily study time'), { target: { value } });
const emptyGoal = { goalRev: 0, targetRole: null, deadline: null, dailyMinutes: null, timeZone: null };
const held = {
  ...proposal,
  deferred: [rest.taskId],
  plan: {
    ...proposal.plan, days: [{ ...day, tasks: [], scheduledMinutes: 0 }],
    unscheduled: [
      { task: rest, reason: 'DEFERRED', blockedBy: [] },
      { task: endpoint, reason: 'BLOCKED', blockedBy: [rest.taskId] },
    ],
  },
};

let read, identity, preview, approve, complete, getGoal, saveGoal;
beforeEach(() => {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  // jsdom does not provide the native dialog top layer.
  HTMLDialogElement.prototype.showModal = function () { this.open = true; };
  HTMLDialogElement.prototype.close = function () { this.open = false; };
  identity = vi.fn(() => Response.json({ studentId: 42 }));
  read = vi.fn(() => Response.json({ plan }));
  getGoal = vi.fn(() => Response.json(goal));
  saveGoal = vi.fn(() => denied(409, 'PLAN_PREVIEW_REQUIRED'));
  preview = vi.fn(() => Response.json(proposal));
  approve = vi.fn(() => Response.json({ plan: { ...plan, planRev: 2 } }));
  complete = vi.fn(() => Response.json(receipt));
  vi.stubGlobal('fetch', (path, options) => {
    if (path === '/api/session') return identity();
    if (path === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'example' });
    if (path === '/api/me/plan') return (options.method === 'GET' ? read : approve)(options);
    if (path === '/api/me/plan/preview') return preview(options);
    if (path === '/api/me/plan/tasks/http-rest/completion') return complete(options);
    if (path === '/api/me/goal') return (options.method === 'GET' ? getGoal : saveGoal)(options);
    if (path === '/api/me/profile') return Response.json({ education: null, skills: [], profileRev: 0, skillRev: 0 });
    throw new Error('Unexpected request');
  });
});
afterEach(() => {
  cleanup();
  delete HTMLDialogElement.prototype.showModal;
  delete HTMLDialogElement.prototype.close;
  vi.unstubAllGlobals();
});

function open(path = '/plan') {
  render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>);
}

async function adjust() {
  open();
  fireEvent.click(await waitForButton('Adjust plan'));
  await confirmReady();
}

test('waits for identity and leaves guests on the read-only sample', async () => {
  identity.mockImplementation(() => denied(401, 'AUTHENTICATION_REQUIRED'));
  open();
  expect(screen.queryByText('Sample workspace')).toBeNull();
  expect(await screen.findByText('Sample workspace')).toBeVisible();
  expect(screen.queryByRole('button', { name: 'Print or save PDF' })).toBeNull();
  expect(read).not.toHaveBeenCalled();
  expect(preview).not.toHaveBeenCalled();
});

test('opens the sample separately and returns to the approved plan', async () => {
  open('/plan/sample');
  await screen.findByText('Signed in');
  expect(read).not.toHaveBeenCalled();
  visit('View my study plan');
  await screen.findByText('0 of 2 complete');
  expect(screen.getByText('120 of 120 min')).toBeVisible();
  expect(screen.getByText('GraphQL')).toBeVisible();
  expect(preview).not.toHaveBeenCalled();
});

test('links to the study goal if setup is incomplete', async () => {
  read.mockImplementation(() => Response.json({ plan: null }));
  getGoal.mockImplementation(() => Response.json(emptyGoal));
  open();
  await screen.findByText('Set your study goal', {}, { timeout: 3000 });
  expect(screen.getByRole('link', { name: 'Set up study goal' })).toHaveAttribute('href', '/profile#study-goal');
  expect(preview).not.toHaveBeenCalled();
});

test('offers job review when all skills are preferred', async () => {
  read.mockImplementation(() => Response.json({ plan: null }));
  preview.mockImplementation(() => denied(409, 'JOB_REVIEW_REQUIRED'));
  open();
  fireEvent.click(await waitForButton('Preview my plan'));
  await screen.findByText(/Confirm at least one required/);
  expect(inDialog().getByRole('link', { name: 'Review target job' })).toHaveAttribute('href', '/job');
  expect(button('Confirm plan')).toBeDisabled();
});

test('creates the first plan only after explicit confirmation and reloads it', async () => {
  read.mockImplementationOnce(() => Response.json({ plan: null }));
  preview.mockImplementation(() => Response.json({ ...proposal, plan: { ...proposal.plan, planRev: 0 } }));
  approve.mockImplementation(() => Response.json({ plan }, { status: 201 }));
  open();
  fireEvent.click(await waitForButton('Preview my plan'));
  await confirmReady();
  expect(approve).not.toHaveBeenCalled();
  expect(screen.queryByRole('button', { name: 'Print or save PDF' })).toBeNull();
  click('Confirm plan');
  await screen.findByText('0 of 2 complete');
  expect(button('Print or save PDF')).toBeEnabled();
  expect(approve.mock.calls[0][0].body).toBe(JSON.stringify({ previewId }));
  expect(read).toHaveBeenCalledTimes(2);
});

function printCopy() {
  fireEvent(window, new Event('beforeprint'));
  return within(document.querySelector('.plan-paper'));
}

test('prints an offline checklist with dates, skills and instructions without a write', async () => {
  const print = vi.spyOn(window, 'print').mockImplementation(() => {});
  open();
  fireEvent.click(await waitForButton('Print or save PDF'));
  expect(print).toHaveBeenCalledTimes(1);
  const copy = printCopy();
  expect(copy.getByText(goal.targetRole)).toBeInTheDocument();
  expect(copy.getByText(/5 Apr 2099.*120 min.*Asia\/Kolkata/)).toBeInTheDocument();
  expect(copy.getByRole('heading', { name: /3 Apr 2099.*120 min/ })).toBeInTheDocument();
  expect(copy.getByText(rest.title).closest('li')).toHaveTextContent(rest.completionCheck);
  expect(copy.getByText(endpoint.title).closest('li')).toHaveTextContent(endpoint.completionCheck);
  expect(copy.getByText('Complete first · ' + rest.title)).toBeInTheDocument();
  expect(copy.getByText('GraphQL')).toBeInTheDocument();
  expect(copy.queryByRole('button')).toBeNull();
  fireEvent(window, new Event('afterprint'));
  expect(document.querySelector('.plan-paper')).toBeNull();
  expect(read).toHaveBeenCalledTimes(1);
  expect(preview).not.toHaveBeenCalled();
  expect(approve).not.toHaveBeenCalled();
  expect(complete).not.toHaveBeenCalled();
});

test('a print shortcut during review uses the saved plan and leaves the preview open', async () => {
  await adjust();
  preview.mockImplementation(() => Response.json({ ...proposal,
    plan: { ...proposal.plan, goal: { ...goal, dailyMinutes: 180 } } }));
  setTime('180');
  await confirmReady();
  const copy = printCopy();
  expect(copy.getByText(/120 min \/ day/)).toBeInTheDocument();
  expect(copy.queryByText(/180 min/)).toBeNull();
  fireEvent(window, new Event('afterprint'));
  expect(screen.getByLabelText('Daily study time')).toHaveValue('180');
  expect(approve).not.toHaveBeenCalled();
});

test('prints missed dates and completed work separately after the deadline', async () => {
  read.mockImplementation(() => Response.json({ plan: { ...progressed, days: [], today: '2099-04-06',
    missed: [{ scheduledOn: day.date, task: endpoint }], reviewReasons: ['DEADLINE_PASSED', 'MISSED_TASKS'] } }));
  open();
  await waitForButton('Print or save PDF');
  const copy = printCopy();
  expect(copy.getByText(/Your deadline has passed/)).toBeInTheDocument();
  expect(copy.getByText(/Due .*3 Apr 2099/)).toBeInTheDocument();
  expect(copy.getByText('Completed exercises')).toBeInTheDocument();
  expect(copy.getByText(rest.title).closest('li')).not.toHaveTextContent(rest.completionCheck);
  expect(copy.queryByText(/Complete first/)).toBeNull();
  expect(copy.getByText(endpoint.title).closest('li')).toHaveTextContent(endpoint.completionCheck);
});

test('keeps deferred work and blockers off the dated checklist and clears the copy on navigation', async () => {
  read.mockImplementation(() => Response.json({ plan: { ...plan, days: held.plan.days, unscheduled: held.plan.unscheduled } }));
  open();
  await waitForButton('Print or save PDF');
  const copy = printCopy();
  expect(copy.getByText('Unscheduled')).toBeInTheDocument();
  expect(copy.getByText(/Deferred\. This exercise/)).toBeInTheDocument();
  expect(copy.getByText('Waiting for ' + rest.title + '.')).toBeInTheDocument();
  expect(copy.queryByRole('heading', { name: /3 Apr 2099/ })).toBeNull();
  visit('View sample plan');
  expect(document.querySelector('.plan-paper')).toBeNull();
  fireEvent(window, new Event('beforeprint'));
  expect(document.querySelector('.plan-paper')).toBeNull();
});

test('opens a prerequisite before recording completion and uses refreshed progress', async () => {
  read.mockImplementationOnce(() => Response.json({ plan })).mockImplementation(() => Response.json({ plan: progressed }));
  open();
  fireEvent.click(await waitForButton(/Build an endpoint/));
  expect(screen.queryByRole('button', { name: 'Mark complete' })).toBeNull();
  click(rest.title);
  expect(inDialog().getByText(rest.completionCheck)).toBeVisible();
  expect(inDialog().getByText(rest.whySelected)).toBeVisible();
  click('Mark complete');
  expect(await screen.findByText('50%')).toBeVisible();
  expect(screen.getByText('1 of 2 complete')).toBeVisible();
  expect(complete).toHaveBeenCalledTimes(1);
  click(/Review HTTP and REST/);
  expect(screen.queryByRole('button', { name: 'Mark complete' })).toBeNull();
});

test('does not duplicate a completion while saving or replay a lost response', async () => {
  let finish;
  complete.mockImplementation(() => new Promise((resolve) => { finish = resolve; }));
  open();
  fireEvent.click(await waitForButton(/Review HTTP and REST/));
  const submit = button('Mark complete');
  fireEvent.click(submit);
  fireEvent.click(submit);
  await waitFor(() => expect(complete).toHaveBeenCalledTimes(1));
  expect(button('Sign out')).toBeDisabled();
  read.mockImplementation(() => Response.json({ plan: progressed }));
  await act(async () => finish(denied(503, 'UNKNOWN')));
  await screen.findByText(/couldn’t confirm completion/);
  expect(await screen.findByText('50%')).toBeVisible();
  expect(complete).toHaveBeenCalledTimes(1);
});

test('a missed day previews moved dates automatically and cancel preserves the original', async () => {
  const from = '2099-04-02';
  read.mockImplementation(() => Response.json({ plan: { ...plan,
    days: [{ ...day, scheduledMinutes: 60, tasks: [endpoint] }],
    missed: [{ scheduledOn: from, task: rest }], reviewReasons: ['MISSED_TASKS'] } }));
  preview.mockImplementation(() => Response.json({ ...proposal, moves: [{ exerciseKey: rest.taskId, from, to: day.date }] }));
  open();
  await screen.findByText(/Moved from .*2 Apr 2099/);
  expect(approve).not.toHaveBeenCalled();
  click('Cancel');
  expect(screen.getByText(/Due .*2 Apr 2099/)).toBeVisible();
  expect(screen.getByRole('heading', { level: 1, name: 'Study plan' })).toHaveFocus();
  expect(preview).toHaveBeenCalledTimes(1);
});

test('an expired plan keeps progress and requires a future date before preview', async () => {
  read.mockImplementation(() => Response.json({ plan: { ...progressed, goal: { ...goal, deadline: '2000-01-01' },
    days: [], missed: [{ task: endpoint, scheduledOn: '2000-01-01' }], reviewReasons: ['DEADLINE_PASSED', 'MISSED_TASKS'] } }));
  open();
  await screen.findByText('50%');
  expect(screen.queryByRole('dialog')).toBeNull();
  click('Adjust plan');
  expect(screen.getByText(/Choose today or a later date/)).toBeVisible();
  expect(button('Confirm plan')).toBeDisabled();
  expect(preview).not.toHaveBeenCalled();
});

test('deferral, dependent blockers and inclusion recompute without committing', async () => {
  preview.mockImplementation(({ body }) => Response.json(JSON.parse(body).deferred.length ? held : proposal));
  await adjust();
  click('Defer ' + rest.title);
  expect(button('Confirm plan')).toBeDisabled();
  await screen.findByText('Waiting for Review HTTP and REST.');
  click('Include ' + rest.title);
  await confirmReady();
  expect(preview.mock.calls.map(([options]) => JSON.parse(options.body).deferred)).toEqual([[], [rest.taskId], []]);
  click('Cancel');
  expect(approve).not.toHaveBeenCalled();
});

test('keeps saved deferrals until explicitly released even when a plan needs review', async () => {
  read.mockImplementation(() => Response.json({ plan: { ...held.plan, approvedAt: plan.approvedAt, reviewReasons: ['JOB_CHANGED'] } }));
  preview.mockImplementationOnce(() => denied(400, 'INVALID_DEFERRAL'));
  open();
  await screen.findByText(/Your job requirements changed/);
  click('Adjust plan');
  fireEvent.click(await waitForButton('Preview without deferrals'));
  await confirmReady();
  expect(preview.mock.calls.map(([options]) => JSON.parse(options.body).deferred)).toEqual([[rest.taskId], []]);
});

test('invalidates the previous preview on edit and ignores late replies', async () => {
  let finish;
  preview.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
  open();
  fireEvent.click(await waitForButton('Adjust plan'));
  await waitFor(() => expect(preview).toHaveBeenCalledTimes(1));
  setTime('180');
  await confirmReady();
  expect(preview.mock.calls[0][0].signal.aborted).toBe(true);
  await act(async () => finish(Response.json(held)));
  expect(inDialog().queryByText(/Waiting for/)).toBeNull();
  setTime('0');
  expect(button('Confirm plan')).toBeDisabled();
  expect(screen.getByText(/Enter a whole number/)).toBeVisible();
  expect(approve).not.toHaveBeenCalled();
});

test('supports a corrected goal after a server validation error', async () => {
  preview.mockImplementationOnce(() => denied(400, 'INVALID_GOAL', ['timeZone', 'private']));
  open();
  fireEvent.click(await waitForButton('Adjust plan'));
  await screen.findByText(/Choose a time zone/);
  expect(screen.queryByText('Private detail')).toBeNull();
  fireEvent.change(screen.getByLabelText('Time zone'), { target: { value: 'UTC' } });
  await confirmReady();
  expect(JSON.parse(preview.mock.calls[1][0].body).goal.timeZone).toBe('UTC');
});

test('a stale approval reloads the current plan without a second write', async () => {
  approve.mockImplementation(() => denied(409, 'PLAN_CONFLICT'));
  await adjust();
  read.mockImplementation(() => Response.json({ plan: progressed }));
  click('Confirm plan');
  expect(await screen.findByText(/preview expired/)).toHaveFocus();
  await screen.findByText('50%');
  expect(approve).toHaveBeenCalledTimes(1);
  expect(screen.queryByRole('dialog')).toBeNull();
});

test('leaves the approved version intact when settings are cancelled', async () => {
  await adjust();
  setTime('180');
  await confirmReady();
  expect(JSON.parse(preview.mock.calls[1][0].body).goal.dailyMinutes).toBe(180);
  click('Cancel');
  expect(screen.getByText('120 min / day')).toBeVisible();
  expect(saveGoal).not.toHaveBeenCalled();
});

test('uses the profile draft after PLAN_PREVIEW_REQUIRED and clears it on approval', async () => {
  open('/profile');
  await screen.findByLabelText('Target role');
  fireEvent.click(await waitForButton('90 min'));
  click('Save study goal');
  expect(await screen.findByRole('link', { name: 'Preview goal changes' })).toHaveFocus();
  visit('Preview goal changes');
  await screen.findByRole('dialog');
  expect(screen.getByLabelText('Daily study time')).toHaveValue('90');
  await confirmReady();
  const saved = { ...plan, planRev: 2, goal: { ...goal, goalRev: 2, dailyMinutes: 90 } };
  approve.mockImplementationOnce(() => Response.json({ plan: saved }));
  read.mockImplementation(() => Response.json({ plan: saved }));
  click('Confirm plan');
  await screen.findByText('90 min / day');
  expect(screen.getByText('Study plan saved.')).toHaveFocus();
  expect(screen.queryByText(/unsaved goal edits/)).toBeNull();
  expect(saveGoal).toHaveBeenCalledTimes(1);
});

test('keeps a profile draft for comparison if another tab changed the goal before review', async () => {
  open('/profile');
  await screen.findByLabelText('Target role');
  fireEvent.click(await waitForButton('90 min'));
  click('Save study goal');
  await screen.findByRole('link', { name: 'Preview goal changes' });
  const changed = { ...goal, goalRev: 2, targetRole: 'Backend engineer' };
  read.mockImplementation(() => Response.json({ plan: { ...plan, goal: changed } }));
  visit('Preview goal changes');
  await screen.findByRole('link', { name: 'Review goal edits' });
  visit('Review goal edits');
  await screen.findByText('Latest saved study goal');
  expect(screen.getByText('Backend engineer')).toBeVisible();
  expect(screen.getByLabelText('Daily study time')).toHaveValue('90');
  click('Use saved goal');
  expect(screen.getByLabelText('Target role')).toHaveValue('Backend engineer');
  expect(preview).not.toHaveBeenCalled();
  expect(approve).not.toHaveBeenCalled();
});

test('a failed read can be retried without generating a schedule', async () => {
  read.mockRejectedValueOnce(new Error('offline'));
  open();
  fireEvent.click(await waitForButton('Retry plan'));
  await screen.findByText('0 of 2 complete');
  expect(preview).not.toHaveBeenCalled();
});

test('an expired session clears the open preview and personal data', async () => {
  await adjust();
  approve.mockImplementation(() => denied(401, 'AUTHENTICATION_REQUIRED'));
  click('Confirm plan');
  await screen.findByText(/Your session ended/);
  expect(screen.queryByText(goal.targetRole)).toBeNull();
  expect(screen.queryByRole('dialog')).toBeNull();
});

test('shows unsupported gaps separately without inventing a completion percentage', async () => {
  read.mockImplementation(() => Response.json({ plan: { ...plan, days: [{ ...day, scheduledMinutes: 0, tasks: [] }],
    progress: { completedCount: 0, totalCount: 0, percent: null } } }));
  open();
  await screen.findByText('No catalogue exercises');
  expect(screen.getByText('GraphQL')).toBeVisible();
  expect(screen.queryByText(/\d+%/)).toBeNull();
});

const catalogueFailure = (blockedExercises = []) => Response.json({
  code: 'CATALOGUE_UNAVAILABLE', message: 'Private detail', blockedExercises,
}, { status: 503 });

test('a cycle blocks confirmation, preserves edits and deferrals and retries only the preview', async () => {
  await adjust();
  preview.mockImplementationOnce(() => catalogueFailure(['Read a list', 'Sort a list']))
    .mockImplementationOnce(() => Response.json(held));
  click('Defer ' + rest.title);
  await waitForButton('Retry preview');
  expect(inDialog().getByRole('alert')).toHaveTextContent(/depend on each other in a loop/);
  expect(inDialog().getAllByRole('listitem').map((item) => item.textContent)).toEqual(['Read a list', 'Sort a list']);
  expect(screen.queryByText(/Private detail/)).toBeNull();
  expect(button('Confirm plan')).toBeDisabled();
  button('Retry preview').focus();
  click('Retry preview');
  await confirmReady();
  expect(inDialog().getByText('Proposed schedule')).toHaveFocus();
  expect(preview.mock.calls[2][0].body).toBe(preview.mock.calls[1][0].body);
  expect(button('Include ' + rest.title)).toBeEnabled();
  click('Cancel');
  expect(button(/Review HTTP and REST/)).toBeEnabled();
  expect(approve).not.toHaveBeenCalled();
});

test('a first preview with invalid catalogue details keeps the edited goal without inventing a plan', async () => {
  read.mockImplementation(() => Response.json({ plan: null }));
  open();
  fireEvent.click(await waitForButton('Preview my plan'));
  preview.mockImplementation(() => catalogueFailure(['private title', { stack: 'Private detail' }]));
  setTime('180');
  await waitForButton('Retry preview');
  expect(inDialog().getByRole('alert')).toHaveTextContent('Your saved goal is unchanged');
  expect(inDialog().queryByText(/private/i)).toBeNull();
  expect(screen.getByLabelText('Daily study time')).toHaveValue('180');
  expect(button('Confirm plan')).toBeDisabled();
  click('Cancel');
  expect(button('Preview my plan')).toBeEnabled();
  expect(approve).not.toHaveBeenCalled();
  expect(saveGoal).not.toHaveBeenCalled();
});

test('a catalogue rejection during approval reloads the saved plan without repeating the write', async () => {
  await adjust();
  approve.mockImplementationOnce(() => catalogueFailure());
  click('Confirm plan');
  await screen.findByText(/Your changes weren’t saved/);
  await waitForButton('Adjust plan');
  expect(approve).toHaveBeenCalledOnce();
  expect(read).toHaveBeenCalledTimes(2);
  expect(screen.queryByRole('dialog')).toBeNull();
});

test('a missing archived release allows a fresh read without offering to replace the plan', async () => {
  read.mockImplementationOnce(() => catalogueFailure());
  open();
  await waitForButton('Retry plan');
  expect(screen.getByRole('alert')).toHaveTextContent('Your plan and progress are still saved');
  expect(screen.queryByText('Preview my plan')).toBeNull();
  click('Retry plan');
  await waitForButton('Adjust plan');
  expect(preview).not.toHaveBeenCalled();
});

test('names each exercise disclosure and keeps one status while following a moved exercise', async () => {
  preview.mockImplementation(({ body }) => Response.json(JSON.parse(body).deferred.length ? held : proposal));
  await adjust();
  const status = inDialog().getByText('2 of 2 remaining exercises fit');
  expect(status).toHaveAttribute('role', 'status');
  const disclosures = screen.getByRole('dialog').querySelectorAll('summary');
  expect(disclosures).toHaveLength(2);
  expect(disclosures[0]).toHaveTextContent('Exercise details for ' + rest.title);
  expect(disclosures[1]).toHaveTextContent('Exercise details for ' + endpoint.title);
  button('Defer ' + rest.title).focus();
  click('Defer ' + rest.title);
  expect(inDialog().getByText('Proposed schedule')).toHaveFocus();
  expect(status).toHaveTextContent('Calculating');
  expect(await waitForButton('Include ' + rest.title)).toHaveFocus();
  expect(status).toHaveTextContent('0 of 2 remaining exercises fit');
  click('Include ' + rest.title);
  expect(await waitForButton('Defer ' + rest.title)).toHaveFocus();
  expect(status).toHaveTextContent('2 of 2 remaining exercises fit');
  expect(approve).not.toHaveBeenCalled();
});

test('keeps focus on the chosen field if the student moves during a preview', async () => {
  await adjust();
  let finish;
  preview.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
  click('Defer ' + rest.title);
  await waitFor(() => expect(preview).toHaveBeenCalledTimes(2));
  const field = screen.getByLabelText('Target role');
  field.focus();
  await act(async () => finish(Response.json(held)));
  await waitForButton('Include ' + rest.title);
  expect(field).toHaveFocus();
  setTime('90');
  await confirmReady();
  expect(field).toHaveFocus();
});

test('returns to the opener on Escape even while a preview is pending', async () => {
  open();
  const trigger = await waitForButton('Adjust plan');
  trigger.focus();
  fireEvent.click(trigger);
  const dialog = screen.getByRole('dialog');
  expect(dialog).toHaveAccessibleName('Review schedule');
  fireEvent(dialog, new Event('cancel', { cancelable: true }));
  expect(trigger).toHaveFocus();
  expect(screen.queryByRole('dialog')).toBeNull();
  expect(approve).not.toHaveBeenCalled();
});

test('a failed preview keeps the edited minutes and deferred exercise until an explicit retry', async () => {
  await adjust();
  setTime('180');
  await confirmReady();
  preview.mockImplementationOnce(() => Response.json({
    code: 'PREVIEW_FAILED', reference: 'PRV-b7c612340def', message: 'Private detail',
  }, { status: 500 })).mockImplementationOnce(() => Response.json(held));
  click('Defer ' + rest.title);
  await waitForButton('Retry preview');
  const alert = inDialog().getByRole('alert');
  expect(alert).toHaveTextContent('PRV-b7c612340def');
  expect(alert).not.toHaveTextContent('Private detail');
  expect(screen.getByLabelText('Daily study time')).toHaveValue('180');
  expect(button('Confirm plan')).toBeDisabled();
  expect(inDialog().queryByText(/Defer an exercise/)).toBeNull();
  expect(preview).toHaveBeenCalledTimes(3);
  click('Retry preview');
  expect(inDialog().queryByText(/PRV-/)).toBeNull();
  await confirmReady();
  expect(preview).toHaveBeenCalledTimes(4);
  expect(preview.mock.calls[3][0].body).toBe(preview.mock.calls[2][0].body);
  expect(JSON.parse(preview.mock.calls[3][0].body)).toMatchObject({
    goal: { dailyMinutes: 180 }, deferred: [rest.taskId],
  });
  expect(button('Include ' + rest.title)).toBeEnabled();
  expect(approve).not.toHaveBeenCalled();
  expect(saveGoal).not.toHaveBeenCalled();
});

test('a plain server error explains how to reach Defer without showing the response body', async () => {
  preview.mockImplementationOnce(() => denied(500, 'UNKNOWN'));
  open();
  fireEvent.click(await waitForButton('Adjust plan'));
  await waitForButton('Retry preview');
  const alert = inDialog().getByRole('alert');
  expect(alert).toHaveTextContent('Defer');
  expect(alert).not.toHaveTextContent(/Private detail|PRV-/);
  expect(button('Confirm plan')).toBeDisabled();
  click('Cancel');
  expect(button('Adjust plan')).toBeEnabled();
  expect(preview).toHaveBeenCalledTimes(1);
  expect(approve).not.toHaveBeenCalled();
});
