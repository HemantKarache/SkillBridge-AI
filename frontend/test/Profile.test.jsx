import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import App from '../src/app/App.jsx';
import { emptyOverview } from './overviewExample.js';

const empty = { education: null, skills: [], profileRev: 0, skillRev: 0 };
const initial = { education: 'BE Computer Engineering', skills: ['Java', 'React.js'], profileRev: 7, skillRev: 3 };
const latest = { education: 'Latest education', skills: ['SQL'], profileRev: 8, skillRev: 4 };
const rejected = (status, code) => Response.json({ code, message: 'private server detail' }, { status });
let identity, load, save, token;

beforeEach(() => {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  identity = vi.fn(() => Response.json({ studentId: 51 }));
  load = vi.fn(() => Response.json(initial));
  save = vi.fn(({ body }) => {
    const payload = JSON.parse(body);
    return Response.json({ ...payload, profileRev: payload.profileRev + 1, skillRev: 4 });
  });
  token = vi.fn(() => Response.json({ headerName: 'X-CSRF-TOKEN', token: 'secret-' + token.mock.calls.length }));
  vi.stubGlobal('fetch', (url, options) => {
    if (url === '/api/session') return identity();
    if (url === '/api/csrf') return token();
    if (url === '/api/me/profile' && options.method === 'GET') return load(options);
    if (url === '/api/me/profile' && options.method === 'PUT') return save(options);
    if (options.method === 'GET') return emptyOverview(url);
    throw new Error('Unexpected request');
  });
});

afterEach(() => vi.unstubAllGlobals());

function open(path = '/profile') {
  const user = userEvent.setup();
  render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>);
  return user;
}

const button = (name) => screen.getByRole('button', { name });
const education = () => screen.findByLabelText(/Education/, { selector: 'input' });
const skill = () => screen.getByLabelText('Skill name');
const change = (field, value) => fireEvent.change(field, { target: { value } });
const submit = () => fireEvent.submit(screen.getByRole('form', { name: 'Edit profile' }));
const payload = (index = 0) => JSON.parse(save.mock.calls[index][0].body);

test('guests can plan their week without fetching private data', async () => {
  identity.mockImplementation(() => rejected(401, 'AUTHENTICATION_REQUIRED'));
  open();
  await screen.findByText('Guest preview');
  expect(screen.getByLabelText('Daily study time')).toBeInTheDocument();
  expect(screen.queryByLabelText(/Education/, { selector: 'input' })).toBeNull();
  expect(load).not.toHaveBeenCalled();
  expect(token).not.toHaveBeenCalled();
});

test('loads a saved profile on demand, keeping the study goal separate', async () => {
  const user = open('/');
  await screen.findByText('Signed in');
  expect(load).not.toHaveBeenCalled();
  await user.click(screen.getByRole('link', { name: /My profile/ }));
  expect(await education()).toHaveValue(initial.education);
  expect(button('Rename React.js')).toBeEnabled();
  await user.click(await screen.findByRole('button', { name: '90 min' }));
  expect(button('Save profile')).toBeDisabled();
  expect(token).not.toHaveBeenCalled();
  expect(load).toHaveBeenCalledTimes(1);
});

test('adds skills by keyboard, merges aliases and includes a final typed name on save', async () => {
  load.mockImplementation(() => Response.json(empty));
  save.mockImplementationOnce(() => Response.json({ ...initial, skills: ['Git', 'React.js'] }));
  const user = open();
  change(await education(), '  BE Computer Engineering  ');
  change(skill(), 'React.js');
  await user.click(skill());
  await user.keyboard('{Enter}');
  expect(skill()).toHaveFocus();
  change(skill(), 'REACT');
  await user.click(button('Add'));
  expect(screen.getByText(/already on your list/)).toBeInTheDocument();
  expect(save).not.toHaveBeenCalled();
  change(skill(), 'Git');
  await user.click(button('Save profile'));
  expect(await screen.findByText('Profile saved.')).toHaveFocus();
  expect(payload()).toEqual({ education: initial.education, skills: ['React.js', 'Git'], profileRev: 0 });
  expect(save.mock.calls[0][0].headers['X-CSRF-TOKEN']).toBe('secret-1');
  expect(screen.getAllByRole('button', { name: /^Rename / })[0]).toHaveAccessibleName('Rename Git');
  expect(button('Save profile')).toBeDisabled();
  expect(localStorage.length + sessionStorage.length).toBe(0);
  expect(document.body.innerHTML).not.toContain('secret-1');
});

test('cancels a rename with Escape, then edits and clears using the returned revision', async () => {
  const user = open();
  const field = await education();
  await user.click(button('Rename React.js'));
  expect(screen.getByLabelText('New skill name')).toHaveFocus();
  await user.keyboard('{Escape}');
  expect(skill()).toHaveValue('');
  await user.click(button('Rename React.js'));
  change(screen.getByLabelText('New skill name'), 'React');
  await user.click(button('Update'));
  await user.click(button('Remove Java'));
  submit();
  await screen.findByText('Profile saved.');
  expect(payload()).toEqual({ education: initial.education, skills: ['React'], profileRev: 7 });
  change(field, ' ');
  await user.click(button('Remove React'));
  submit();
  await screen.findByText('Profile saved.');
  expect(payload(1)).toEqual({ education: null, skills: [], profileRev: 8 });
});

test('reports invalid fields, prevents writes and restores saved values on discard', async () => {
  const user = open();
  const field = await education();
  change(field, 'x'.repeat(401));
  change(skill(), 'y'.repeat(161));
  submit();
  expect(field).toHaveFocus();
  expect(field).toHaveAccessibleDescription(/at most 400/);
  expect(skill()).toHaveAccessibleDescription(/at most 160/);
  change(field, 'New education');
  submit();
  expect(skill()).toHaveFocus();
  await user.click(button('Discard changes'));
  expect(field).toHaveValue(initial.education);
  expect(skill()).toHaveValue('');
  expect(token).not.toHaveBeenCalled();
});

test('keeps edits during navigation and separates profile changes from the weekly draft', async () => {
  const user = open();
  change(await education(), 'A local draft');
  change(skill(), 'Pending skill');
  await user.click(screen.getByRole('link', { name: /Study plan/ }));
  await user.click(screen.getByRole('link', { name: /My profile/ }));
  expect(await education()).toHaveValue('A local draft');
  expect(skill()).toHaveValue('Pending skill');
  expect(load).toHaveBeenCalledTimes(1);
  expect(save).not.toHaveBeenCalled();
});

test('locks editing and sign-out during a save and ignores a second submission', async () => {
  let finish;
  save.mockReturnValueOnce(new Promise((resolve) => { finish = resolve; }));
  open();
  const field = await education();
  change(field, 'An edit');
  submit();
  await waitFor(() => expect(save).toHaveBeenCalledTimes(1));
  expect(field).toBeDisabled();
  expect(button('Sign out')).toBeDisabled();
  submit();
  finish(Response.json(latest));
  await screen.findByText('Profile saved.');
  expect(field).toHaveValue(latest.education);
  expect(save).toHaveBeenCalledTimes(1);
  expect(button('Sign out')).toBeEnabled();
});

test.each(['missing', 'invalid', 'network'])('retries a failed read (%s) without offering a blank save', async (failure) => {
  if (failure === 'missing') load.mockImplementationOnce(() => rejected(404, 'PROFILE_NOT_FOUND'));
  if (failure === 'invalid') load.mockImplementationOnce(() => Response.json({ ...initial, skills: [null] }));
  if (failure === 'network') load.mockRejectedValueOnce(new Error('private server detail'));
  // Flush the mocked session and profile reads before inspecting the error state.
  const user = await act(async () => open());
  expect(screen.getByRole('alert')).toHaveTextContent(
    failure === 'missing' ? /contact support/ : /couldn’t load your profile/i,
  );
  expect(load).toHaveBeenCalledTimes(1);
  expect(screen.queryByLabelText(/Education/, { selector: 'input' })).toBeNull();
  expect(document.body.innerHTML).not.toContain('private server detail');
  await user.click(button('Try again'));
  expect(await education()).toHaveValue(initial.education);
  expect(screen.queryByRole('alert')).toBeNull();
  expect(load).toHaveBeenCalledTimes(2);
  expect(save).not.toHaveBeenCalled();
});

test('keeps a rejected draft and refreshes CSRF only on explicit resubmission', async () => {
  save.mockImplementationOnce(() => rejected(403, 'INVALID_CSRF_TOKEN'));
  open();
  const field = await education();
  change(field, 'My edit');
  submit();
  await screen.findByText(/Save again to refresh/);
  expect(field).toHaveValue('My edit');
  expect(token).toHaveBeenCalledTimes(1);
  expect(save).toHaveBeenCalledTimes(1);
  submit();
  await screen.findByText('Profile saved.');
  expect(save.mock.calls[1][0].headers['X-CSRF-TOKEN']).toBe('secret-2');
});

test.each(['Use saved version', 'Keep my draft'])('resolves a conflict explicitly with %s', async (choice) => {
  save.mockImplementationOnce(() => rejected(409, 'PROFILE_CONFLICT'));
  const user = open();
  const field = await education();
  change(field, 'My edit');
  submit();
  expect(await screen.findByText(/Your saved profile changed/)).toHaveFocus();
  load.mockImplementation(() => Response.json(latest));
  await user.click(button('Review latest version'));
  expect(await screen.findByText('Latest saved profile')).toHaveFocus();
  expect(field).toHaveValue('My edit');
  expect(screen.getByText(/Latest education/)).toBeInTheDocument();
  await user.click(button(choice));
  expect(save).toHaveBeenCalledTimes(1);
  if (choice === 'Use saved version') {
    expect(field).toHaveValue('Latest education');
    expect(button('Save profile')).toBeDisabled();
  } else {
    expect(field).toHaveValue('My edit');
    submit();
    await screen.findByText('Profile saved.');
    expect(payload(1)).toEqual({ education: 'My edit', skills: initial.skills, profileRev: 8 });
  }
});

test('keeps a draft after a lost response and failed review without repeating the write', async () => {
  save.mockRejectedValueOnce(new Error('private server detail'));
  const user = open();
  const field = await education();
  change(field, 'My edit');
  submit();
  await screen.findByText(/couldn’t confirm/);
  load.mockRejectedValueOnce(new Error('network'));
  await user.click(button('Review latest version'));
  await screen.findByText(/couldn’t load/);
  expect(field).toHaveValue('My edit');
  await user.click(button('Review latest version'));
  await screen.findByText('Latest saved profile');
  expect(save).toHaveBeenCalledTimes(1);
});

test('drops the private form immediately on an expired session response', async () => {
  save.mockImplementationOnce(() => rejected(401, 'AUTHENTICATION_REQUIRED'));
  open();
  change(await education(), 'Private edit');
  submit();
  await screen.findByText(/Your session ended/);
  expect(screen.queryByLabelText(/Education/, { selector: 'input' })).toBeNull();
  expect(document.body.innerHTML).not.toContain('Private edit');
});

test('detects a different account before sending a draft, even without a focus event', async () => {
  open();
  change(await education(), 'Private edit');
  identity.mockImplementation(() => Response.json({ studentId: 62 }));
  load.mockImplementation(() => Response.json(empty));
  submit();
  await screen.findByText(/switched to another session/);
  expect(await education()).toHaveValue('');
  expect(save).not.toHaveBeenCalled();
});

test('aborts a stale read on navigation and ignores its late result', async () => {
  let finish;
  load.mockReturnValueOnce(new Promise((resolve) => { finish = resolve; }));
  const user = open();
  await screen.findByText('Loading your profile…');
  await user.click(screen.getByRole('link', { name: /Study plan/ }));
  expect(load.mock.calls[0][0].signal.aborted).toBe(true);
  await user.click(screen.getByRole('link', { name: /My profile/ }));
  const field = await education();
  await act(async () => finish(Response.json(latest)));
  expect(field).toHaveValue(initial.education);
});

test('checks the current student before showing a profile returned during an account switch', async () => {
  identity.mockImplementationOnce(() => Response.json({ studentId: 51 }))
    .mockImplementation(() => Response.json({ studentId: 62 }));
  load.mockImplementationOnce(() => Response.json(initial)).mockImplementation(() => Response.json(empty));
  open();
  await screen.findByText(/switched to another session/);
  expect(await education()).toHaveValue('');
  expect(load).toHaveBeenCalledTimes(2);
  expect(screen.queryByRole('button', { name: 'Rename Java' })).toBeNull();
  expect(save).not.toHaveBeenCalled();
});

test('keeps a pending skill when a rename would overwrite it', async () => {
  const user = open();
  await education();
  change(skill(), 'Spring Boot');
  await user.click(button('Rename Java'));
  expect(skill()).toHaveFocus();
  expect(skill()).toHaveValue('Spring Boot');
  expect(skill()).toHaveAccessibleDescription(/Add or clear/);
  await user.click(button('Add'));
  expect(button('Rename Spring Boot')).toBeEnabled();
  expect(button('Rename Java')).toBeEnabled();
  expect(save).not.toHaveBeenCalled();
});

test('focuses the first invalid profile field on a server rejection', async () => {
  save.mockImplementationOnce(() => rejected(400, 'INVALID_EDUCATION'));
  open();
  const field = await education();
  change(field, 'New education');
  submit();
  await screen.findByText(/Enter a single line/);
  expect(field).toHaveFocus();
  expect(field).toHaveAccessibleDescription(/Enter a single line/);
});
