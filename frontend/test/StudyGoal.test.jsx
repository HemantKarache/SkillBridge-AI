import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import App from '../src/app/App.jsx';

const empty = { targetRole: null, deadline: null, dailyMinutes: null, timeZone: null, goalRev: 0 };
const first = {
  targetRole: 'Java Developer', deadline: '2099-07-01', dailyMinutes: 120, timeZone: 'Asia/Kolkata', goalRev: 2,
};
const latest = { ...first, targetRole: 'Developer', dailyMinutes: 90, goalRev: 3 };
const profile = { education: 'BE', skills: ['Java'], profileRev: 7, skillRev: 3 };
const denied = (status, code, fields) => Response.json({ code, fields, message: 'Private detail' }, { status });
let read, write, profileRead, profileWrite, identity, csrf;

beforeEach(() => {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  identity = vi.fn(() => Response.json({ studentId: 42 }));
  read = vi.fn(() => Response.json(first));
  write = vi.fn(({ body }) => {
    const values = JSON.parse(body);
    return Response.json({ ...values, goalRev: values.goalRev + 1 }, { status: values.goalRev ? 200 : 201 });
  });
  profileRead = vi.fn(() => Response.json(profile));
  profileWrite = vi.fn(({ body }) => Response.json({ ...profile, ...JSON.parse(body), profileRev: 8 }));
  csrf = vi.fn(() => Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test-' + csrf.mock.calls.length }));
  vi.stubGlobal('fetch', (path, options) => {
    if (path === '/api/session') return identity();
    if (path === '/api/csrf') return csrf();
    if (path === '/api/me/profile') return (options.method === 'GET' ? profileRead : profileWrite)(options);
    if (path === '/api/me/job') return Response.json({ description: null, skills: [], jobRev: 0 });
    if (path === '/api/me/goal') return (options.method === 'GET' ? read : write)(options);
    throw new Error('Unexpected call');
  });
});

afterEach(() => vi.unstubAllGlobals());

function open(path = '/profile') {
  const user = userEvent.setup();
  render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>);
  return user;
}

const role = () => screen.findByLabelText('Target role');
const button = (name) => screen.getByRole('button', { name });
const field = (name) => screen.getByLabelText(name);
const submit = () => fireEvent.submit(screen.getByRole('form', { name: 'Edit study goal' }));
const change = (input, value) => fireEvent.change(input, { target: { value } });
const payload = (i = 0) => JSON.parse(write.mock.calls[i][0].body);

test('keeps the weekly planner local for guests', async () => {
  identity.mockImplementation(() => denied(401, 'AUTHENTICATION_REQUIRED'));
  open();
  await screen.findByText('Guest preview');
  expect(button('Copy study goal')).toBeInTheDocument();
  expect(read).not.toHaveBeenCalled();
  expect(csrf).not.toHaveBeenCalled();
});

test('opens the student goal from the example job without copying sample settings', async () => {
  const user = open('/job');
  await screen.findByText('Signed in');
  expect(read).not.toHaveBeenCalled();
  await user.click(screen.getByRole('link', { name: 'Open my study goal' }));
  expect(await role()).toHaveValue(first.targetRole);
  expect(screen.getByRole('heading', { name: 'Study goal' })).toHaveFocus();
  expect(field('Deadline')).toHaveValue(first.deadline);
  expect(field('Time zone')).toHaveValue(first.timeZone);
  expect(button('Save study goal')).toBeDisabled();
  expect(write).not.toHaveBeenCalled();
});

test('creates with revision zero and uses the acknowledged revision for the next save', async () => {
  read.mockImplementation(() => Response.json(empty));
  const user = open();
  const input = await role();
  expect(input).toHaveValue('');
  expect(screen.getByText('7 hours')).toBeInTheDocument();
  expect(write).not.toHaveBeenCalled();
  change(input, '  Java Developer  ');
  change(field('Deadline'), first.deadline);
  change(field('Time zone'), first.timeZone);
  await user.click(button('120 min'));
  await user.click(button('Save study goal'));
  expect(await screen.findByText('Study goal saved.')).toHaveFocus();
  expect(payload()).toEqual({ ...first, goalRev: 0 });
  expect(write.mock.calls[0][0]).toMatchObject({
    method: 'PUT', credentials: 'same-origin', headers: { 'X-CSRF-TOKEN': 'test-1' },
  });
  expect(input).toHaveValue(first.targetRole);
  expect(button('Save study goal')).toBeDisabled();
  change(field('Daily study time'), ' 45 ');
  submit();
  await screen.findByText('Study goal saved.');
  expect(payload(1)).toEqual({ ...first, dailyMinutes: 45, goalRev: 1 });
  expect(profileWrite).not.toHaveBeenCalled();
  expect(localStorage.length + sessionStorage.length).toBe(0);
});

test('reports invalid inputs together, focuses the first and permits discarding edits', async () => {
  const user = open();
  const input = await role();
  change(input, ' ');
  change(field('Deadline'), '2001-01-01');
  change(field('Daily study time'), '0');
  submit();
  expect(input).toHaveFocus();
  expect(input).toHaveAccessibleDescription(/Enter the role/);
  expect(field('Deadline')).toHaveAccessibleDescription(/today or a later date/);
  expect(field('Daily study time')).toHaveAccessibleDescription(/1,440/);
  expect(csrf).not.toHaveBeenCalled();
  await user.click(button('Discard goal edits'));
  expect(input).toHaveValue(first.targetRole);
  expect(field('Daily study time')).toHaveValue('120');
  expect(button('Save study goal')).toBeDisabled();
});

test('asks for a valid zone before judging the local deadline', async () => {
  open();
  await role();
  change(field('Time zone'), 'Earth/Nowhere');
  change(field('Deadline'), '2001-01-01');
  submit();
  expect(field('Time zone')).toHaveFocus();
  expect(field('Deadline')).toHaveAttribute('aria-invalid', 'false');
  expect(write).not.toHaveBeenCalled();
});

test('keeps an expired goal visible and requires a new deadline when editing', async () => {
  read.mockImplementation(() => Response.json({ ...first, deadline: '2001-01-01' }));
  open();
  const input = await role();
  expect(screen.getByText(/deadline has passed/)).toBeInTheDocument();
  expect(field('Deadline')).toHaveValue('2001-01-01');
  change(input, 'New target');
  submit();
  expect(field('Deadline')).toHaveFocus();
  expect(write).not.toHaveBeenCalled();
  change(field('Deadline'), first.deadline);
  submit();
  await screen.findByText('Study goal saved.');
});

test('maintains two independent drafts through navigation and separate saves', async () => {
  const user = open();
  change(await role(), 'Web developer');
  change(await screen.findByLabelText(/Education/, { selector: 'input' }), 'Computer Engineering');
  await user.click(screen.getByRole('link', { name: /Study plan/ }));
  await user.click(screen.getByRole('link', { name: /My profile/ }));
  expect(await role()).toHaveValue('Web developer');
  expect(read).toHaveBeenCalledTimes(1);
  await user.click(button('Save profile'));
  await screen.findByText('Profile saved.');
  expect(write).not.toHaveBeenCalled();
  expect(await role()).toHaveValue('Web developer');
  submit();
  await screen.findByText('Study goal saved.');
  expect(profileWrite).toHaveBeenCalledTimes(1);
  expect(payload()).toEqual({ ...first, targetRole: 'Web developer' });
});

test('prevents a duplicate submission and sign-out during a write', async () => {
  let resolve;
  write.mockReturnValueOnce(new Promise((done) => { resolve = done; }));
  open();
  const input = await role();
  change(input, 'Developer');
  submit();
  await waitFor(() => expect(write).toHaveBeenCalledTimes(1));
  expect(input).toBeDisabled();
  expect(button('Sign out')).toBeDisabled();
  submit();
  resolve(Response.json(latest));
  await screen.findByText('Study goal saved.');
  expect(write).toHaveBeenCalledTimes(1);
  expect(button('Sign out')).toBeEnabled();
});

test.each(['invalid', 'network'])('retries an unsuccessful read (%s) without creating an empty goal', async (failure) => {
  if (failure === 'invalid') read.mockImplementationOnce(() => Response.json({ ...first, deadline: '2027-02-29' }));
  else read.mockRejectedValueOnce(new Error('Private detail'));
  const user = open();
  await screen.findByText(/couldn’t load your study goal/);
  expect(screen.queryByLabelText('Target role')).toBeNull();
  expect(await screen.findByLabelText('Skill name')).toBeEnabled();
  await user.click(button('Retry goal'));
  expect(await role()).toHaveValue(first.targetRole);
  expect(write).not.toHaveBeenCalled();
});

test('displays field errors returned by the server and keeps the rejected draft', async () => {
  write.mockImplementationOnce(() => denied(400, 'INVALID_GOAL', ['deadline', 'dailyMinutes', 'private']));
  open();
  const input = await role();
  change(input, 'New role');
  submit();
  await screen.findByText(/today or a later date/);
  await waitFor(() => expect(field('Deadline')).toHaveFocus());
  expect(field('Daily study time')).toHaveAttribute('aria-invalid', 'true');
  expect(input).toHaveValue('New role');
  expect(document.body.textContent).not.toContain('Private detail');
});

test('waits for explicit resubmission to obtain a new CSRF token', async () => {
  write.mockImplementationOnce(() => denied(403, 'INVALID_CSRF_TOKEN'));
  open();
  change(await role(), 'New role');
  submit();
  await screen.findByText(/Save again to refresh/);
  expect(write).toHaveBeenCalledTimes(1);
  expect(csrf).toHaveBeenCalledTimes(1);
  submit();
  await screen.findByText('Study goal saved.');
  expect(write.mock.calls[1][0].headers['X-CSRF-TOKEN']).toBe('test-2');
});

test.each(['Keep my goal draft', 'Use saved goal'])('handles simultaneous first saves with %s', async (choice) => {
  read.mockImplementationOnce(() => Response.json(empty)).mockImplementation(() => Response.json(latest));
  write.mockImplementationOnce(() => denied(409, 'GOAL_CONFLICT'));
  const user = open();
  const input = await role();
  change(input, 'My version');
  submit();
  await screen.findByText(/changed elsewhere/);
  await user.click(button('Review latest goal'));
  await screen.findByText('Latest saved study goal');
  expect(input).toHaveValue('My version');
  expect(screen.getByText('Developer')).toBeInTheDocument();
  await user.click(button(choice));
  expect(write).toHaveBeenCalledTimes(1);
  if (choice === 'Keep my goal draft') {
    expect(input).toHaveValue('My version');
    submit();
    await screen.findByText('Study goal saved.');
    expect(payload(1).goalRev).toBe(latest.goalRev);
  } else {
    expect(input).toHaveValue(latest.targetRole);
    expect(button('Save study goal')).toBeDisabled();
  }
});

test('requires a fresh read if a save response was lost and never replays the write', async () => {
  write.mockRejectedValueOnce(new Error('connection lost'));
  const user = open();
  const input = await role();
  change(input, 'Unsure');
  submit();
  await screen.findByText(/couldn’t confirm/);
  read.mockRejectedValueOnce(new Error('network'));
  await user.click(button('Review latest goal'));
  await screen.findByText(/couldn’t load/);
  await user.click(button('Review latest goal'));
  await screen.findByText('Latest saved study goal');
  expect(input).toHaveValue('Unsure');
  expect(write).toHaveBeenCalledTimes(1);
});

test('clears the goal when a session expires during submission', async () => {
  write.mockImplementationOnce(() => denied(401, 'AUTHENTICATION_REQUIRED'));
  open();
  change(await role(), 'Private edit');
  submit();
  await screen.findByText(/Your session ended/);
  expect(screen.queryByLabelText('Deadline')).toBeNull();
  expect(document.body.innerHTML).not.toContain('Private edit');
});

test('blocks a save under a different account even when its CSRF token is fresh', async () => {
  open();
  change(await role(), 'Private edit');
  identity.mockImplementation(() => Response.json({ studentId: 21 }));
  read.mockImplementation(() => Response.json(empty));
  submit();
  await screen.findByText(/switched to another session/);
  expect(await role()).toHaveValue('');
  expect(write).not.toHaveBeenCalled();
});

test('ignores late results after navigating away and back', async () => {
  let resolve;
  read.mockReturnValueOnce(new Promise((done) => { resolve = done; }));
  const user = open();
  await screen.findByText('Loading your study goal…');
  await user.click(screen.getByRole('link', { name: /Study plan/ }));
  expect(read.mock.calls[0][0].signal.aborted).toBe(true);
  await user.click(screen.getByRole('link', { name: /My profile/ }));
  const input = await role();
  await act(async () => resolve(Response.json(latest)));
  expect(input).toHaveValue(first.targetRole);
});

test('does not move focus away from another editor when a delayed save fails validation', async () => {
  let finish;
  write.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
  open();
  change(await role(), 'Java engineer');
  submit();
  await waitFor(() => expect(write).toHaveBeenCalledOnce());
  const skill = await screen.findByLabelText('Skill name');
  skill.focus();
  finish(denied(400, 'INVALID_GOAL', ['deadline']));
  await screen.findByText(/today or a later date/);
  expect(skill).toHaveFocus();
});
