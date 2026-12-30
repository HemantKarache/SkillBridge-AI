import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, MemoryRouter, RouterProvider } from 'react-router';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import App from '../src/app/App.jsx';
import { emptyOverview } from './overviewExample.js';

const address = 'Student+One@Example.TEST';
const secret = '  practice phrase 🌱  ';
const denied = (code, status) => Response.json({ code, message: 'private detail' }, { status });
const guest = () => denied('AUTHENTICATION_REQUIRED', 401);
const active = (studentId = 78123) => Response.json({ studentId });
const offline = () => { throw new TypeError('private detail'); };
let read, login, logout, csrf;

beforeEach(() => {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  read = vi.fn(guest);
  login = vi.fn(() => {
    read.mockImplementation(() => active());
    return active();
  });
  logout = vi.fn(() => {
    read.mockImplementation(guest);
    return new Response(null, { status: 204 });
  });
  csrf = vi.fn(() => Response.json({ headerName: 'X-CSRF-TOKEN', token: 'token-' + csrf.mock.calls.length }));
  vi.stubGlobal('fetch', (url, options) => {
    if (url === '/api/csrf') return csrf();
    if (url === '/api/me/profile' && options.method === 'GET') {
      return Response.json({ education: null, skills: [], profileRev: 0, skillRev: 0 });
    }
    if (url !== '/api/session' && options.method === 'GET') return emptyOverview(url);
    if (url !== '/api/session') throw new Error('Unexpected path');
    return { GET: read, POST: login, DELETE: logout }[options.method](options);
  });
});

afterEach(() => vi.unstubAllGlobals());

function deferred() {
  let resolve;
  const promise = new Promise((finish) => { resolve = finish; });
  return { promise, resolve };
}

function open(path = '/login') {
  const user = userEvent.setup();
  render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>);
  return user;
}

function button(name) {
  return screen.getByRole('button', { name });
}

async function form() {
  const email = await screen.findByLabelText('Email address');
  const password = screen.getByLabelText('Password');
  const submit = button('Sign in');
  function fill() {
    fireEvent.change(email, { target: { value: address } });
    fireEvent.change(password, { target: { value: secret } });
  }
  return { email, password, submit, fill };
}

test('waits for the initial check before asking for credentials', async () => {
  const pending = deferred();
  read.mockReturnValueOnce(pending.promise);
  open();
  expect(screen.getByRole('status')).toHaveTextContent('Checking session');
  expect(document.querySelector('input')).toBeNull();
  pending.resolve(guest());
  const { email, password } = await form();
  expect(document.title).toBe('Sign in · SkillBridge AI');
  expect(email).toHaveAttribute('autocomplete', 'username');
  expect(password).toHaveAttribute('autocomplete', 'current-password');
  expect(csrf).not.toHaveBeenCalled();
});

test('focuses invalid input before obtaining a token or submitting credentials', async () => {
  const user = open();
  const { email, password, submit } = await form();
  await user.click(submit);
  expect(email).toHaveFocus();
  expect(password).toHaveAccessibleDescription('Enter your password.');
  await user.type(email, 'missing-domain');
  await user.click(submit);
  expect(email).toHaveAccessibleDescription(/valid email address/);
  fireEvent.change(email, { target: { value: address } });
  await user.click(submit);
  expect(password).toHaveFocus();
  expect(csrf).not.toHaveBeenCalled();
  expect(login).not.toHaveBeenCalled();
});

test('submits by keyboard, preserves password spaces and uses the refreshed token to sign out', async () => {
  const user = open();
  const { fill, password } = await form();
  fill();
  await user.click(button('Show password'));
  expect(password).toHaveAttribute('type', 'text');
  await user.click(password);
  await user.keyboard('{Enter}');
  const exit = await screen.findByRole('button', { name: 'Sign out' });
  expect(screen.getByRole('heading', { name: 'Overview' })).toHaveFocus();
  expect(login).toHaveBeenCalledTimes(1);
  const request = login.mock.calls[0][0];
  expect(JSON.parse(request.body)).toEqual({ email: address.toLowerCase(), password: secret });
  expect(request.headers['X-CSRF-TOKEN']).toBe('token-1');
  expect(document.querySelector('input')).toBeNull();
  for (const value of [secret, address, '78123', 'token-1']) expect(document.body.innerHTML).not.toContain(value);
  expect(localStorage.length + sessionStorage.length).toBe(0);
  await user.click(exit);
  expect(await screen.findByText('You’re signed out.')).toBeInTheDocument();
  expect(logout.mock.calls[0][0].headers['X-CSRF-TOKEN']).toBe('token-2');
  expect(screen.getByRole('heading', { name: 'Sign in' })).toHaveFocus();
  const fresh = await form();
  expect(fresh.email).toHaveValue('');
  expect(fresh.password).toHaveValue('');
  expect(fresh.password).toHaveAttribute('type', 'password');
});

test('sign-out replaces the last workspace entry and Back opens a guest page', async () => {
  read.mockImplementation(() => active());
  const user = userEvent.setup();
  const router = createMemoryRouter([{ path: '*', element: <App /> }], {
    initialEntries: ['/gaps/sample', '/profile#study-goal'],
  });
  render(<RouterProvider router={router} />);
  await user.click(await screen.findByRole('button', { name: 'Sign out' }));
  await screen.findByText('You’re signed out.');
  expect(router.state.location.pathname).toBe('/login');
  expect(router.state.location.hash).toBe('');
  await act(async () => { await router.navigate(-1); });
  expect(router.state.location.pathname).toBe('/gaps/sample');
  expect(await screen.findByText('Guest preview')).toBeInTheDocument();
  expect(screen.queryByText('You’re signed out.')).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Sign out' })).not.toBeInTheDocument();
});

test('leaving the sign-out screen clears the notice and keeps guest navigation available', async () => {
  read.mockImplementation(() => active());
  const user = open('/plan/sample');
  await user.click(await screen.findByRole('button', { name: 'Sign out' }));
  await screen.findByText('You’re signed out.');
  await user.click(screen.getByRole('link', { name: 'Explore as a guest' }));
  expect(await screen.findByText('Guest preview')).toBeInTheDocument();
  await user.click(screen.getByRole('link', { name: 'Sign in' }));
  await form();
  expect(screen.queryByText('You’re signed out.')).not.toBeInTheDocument();
  expect(logout).toHaveBeenCalledTimes(1);
});

test.each(['/login', '/register'])('restores a session before opening %s and redirects to Overview', async (path) => {
  read.mockImplementation(() => active());
  open(path);
  expect(await screen.findByRole('heading', { name: 'Overview' })).toBeInTheDocument();
  expect(button('Sign out')).toBeEnabled();
  expect(document.querySelector('input')).toBeNull();
  expect(login).not.toHaveBeenCalled();
});

test.each([
  ['INVALID_CREDENTIALS', 401, /email address or password is incorrect/],
  ['INVALID_CSRF_TOKEN', 403, /session changed/],
  ['AUTHENTICATION_UNAVAILABLE', 503, /temporarily unavailable/],
])('handles %s without repeating a POST or exposing server details', async (code, status, message) => {
  login.mockImplementationOnce(() => denied(code, status));
  const user = open();
  const { password, fill, submit } = await form();
  fill();
  await user.click(button('Show password'));
  await user.click(submit);
  expect(await screen.findByRole('alert')).toHaveTextContent(message);
  expect(password).toHaveAttribute('type', 'password');
  expect(password).toHaveFocus();
  expect(document.body.innerHTML).not.toContain('private detail');
  expect(login).toHaveBeenCalledTimes(1);
  await user.click(submit);
  expect(await screen.findByText('Signed in')).toBeInTheDocument();
  expect(login.mock.calls[1][0].headers['X-CSRF-TOKEN']).toBe('token-2');
});

test('locks the controls and blocks a second login while the first is pending', async () => {
  const pending = deferred();
  login.mockReturnValueOnce(pending.promise);
  const user = open();
  const { email, fill, submit } = await form();
  fill();
  await user.click(submit);
  expect(submit).toBeDisabled();
  expect(email).toHaveAttribute('readonly');
  expect(button('Show password')).toBeDisabled();
  fireEvent.submit(screen.getByRole('form'));
  expect(login).toHaveBeenCalledTimes(1);
  pending.resolve(denied('INVALID_CREDENTIALS', 401));
  expect(await screen.findByRole('alert')).toBeInTheDocument();
  expect(submit).toBeEnabled();
});

test('checks an existing browser session on conflict without replaying the login', async () => {
  login.mockImplementationOnce(() => {
    read.mockImplementation(() => active(92));
    return denied('ALREADY_SIGNED_IN', 409);
  });
  const user = open();
  const { fill, submit } = await form();
  fill();
  await user.click(submit);
  expect(await screen.findByText(/switched to another session/)).toBeInTheDocument();
  expect(button('Sign out')).toBeEnabled();
  expect(login).toHaveBeenCalledTimes(1);
});

test('a failed session read does not claim expiry and can be checked again', async () => {
  read.mockImplementationOnce(offline).mockImplementation(() => active());
  const user = open();
  expect(await screen.findByText(/couldn’t check your session/)).toBeInTheDocument();
  expect(document.querySelector('input')).toBeNull();
  expect(document.title).toBe('Check your session · SkillBridge AI');
  await user.click(button('Check session'));
  expect(await screen.findByText('Signed in')).toBeInTheDocument();
  expect(login).not.toHaveBeenCalled();
});

test.each(['lost response', 'invalid response'])('recovers from a %s after login with a read only', async (failure) => {
  login.mockImplementationOnce(failure === 'lost response' ? offline : () => active(-1));
  const user = open();
  const { fill, submit } = await form();
  fill();
  await user.click(submit);
  expect(await screen.findByText(/couldn’t confirm sign-in/)).toBeInTheDocument();
  expect(document.querySelector('input')).toBeNull();
  read.mockImplementation(() => active());
  await user.click(button('Check session'));
  expect(await screen.findByText('Signed in')).toBeInTheDocument();
  expect(login).toHaveBeenCalledTimes(1);
});

test('restores a signed-in deep link, then clears its draft on session expiry', async () => {
  read.mockImplementation(() => active());
  open('/profile');
  expect(await screen.findByText('Signed in')).toBeInTheDocument();
  await screen.findByLabelText('Skill name');
  await screen.findByLabelText('Target role');
  const role = () => screen.getByLabelText(/Target role/);
  fireEvent.change(role(), { target: { value: 'QA' } });
  read.mockImplementation(guest);
  fireEvent.focus(window);
  expect(await screen.findByRole('link', { name: 'Sign in again' })).toHaveAttribute('href', '/login');
  expect(role()).toHaveValue('');
  expect(screen.queryByRole('button', { name: 'Sign out' })).not.toBeInTheDocument();
});

test('clears a guest draft on login and a student draft on logout', async () => {
  const user = open('/profile');
  const enter = () => fireEvent.change(screen.getByLabelText(/Target role/), { target: { value: 'QA' } });
  await screen.findByText('Guest preview');
  enter();
  await user.click(screen.getByRole('link', { name: 'Sign in' }));
  const { fill, submit } = await form();
  fill();
  await user.click(submit);
  await user.click(await screen.findByRole('link', { name: /My profile/ }));
  expect(await screen.findByLabelText(/Target role/)).toHaveValue('');
  enter();
  await user.click(button('Sign out'));
  await screen.findByText('You’re signed out.');
  expect(screen.queryByLabelText(/Target role/)).not.toBeInTheDocument();
  await user.click(screen.getByRole('link', { name: 'Explore as a guest' }));
  await user.click(await screen.findByRole('link', { name: /My profile/ }));
  expect(await screen.findByLabelText(/Target role/)).toHaveValue('');
  expect(screen.queryByLabelText('Skill name')).not.toBeInTheDocument();
});

test('checks identity on signed-in navigation and drops the old draft on account change', async () => {
  read.mockImplementation(() => active(1));
  const user = open('/profile');
  await screen.findByText('Signed in');
  fireEvent.change(await screen.findByLabelText('Skill name'), { target: { value: 'Java' } });
  fireEvent.change(await screen.findByLabelText('Target role'), { target: { value: 'QA' } });
  read.mockImplementation(() => active(2));
  await user.click(screen.getByRole('link', { name: /Study plan/ }));
  await screen.findByText(/switched to another session/);
  await user.click(screen.getByRole('link', { name: /My profile/ }));
  expect(await screen.findByLabelText('Skill name')).toHaveValue('');
  expect(await screen.findByLabelText(/Target role/)).toHaveValue('');
});

test('an old session read cannot undo logout and two clicks only send one DELETE', async () => {
  const late = deferred();
  const pending = deferred();
  read.mockImplementationOnce(() => active()).mockReturnValueOnce(late.promise);
  logout.mockReturnValueOnce(pending.promise);
  const user = open('/overview/sample');
  await screen.findByText('Signed in');
  fireEvent.focus(window);
  await waitFor(() => expect(read).toHaveBeenCalledTimes(2));
  await user.click(button('Sign out'));
  expect(button('Signing out…')).toBeDisabled();
  await user.click(button('Signing out…'));
  expect(logout).toHaveBeenCalledTimes(1);
  expect(read.mock.calls[1][0].signal.aborted).toBe(true);
  pending.resolve(new Response(null, { status: 204 }));
  await screen.findByText('You’re signed out.');
  await act(async () => late.resolve(active()));
  expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Sign out' })).not.toBeInTheDocument();
});

test.each([true, false])('reconciles a failed logout when signed in is %s without repeating DELETE', async (stillActive) => {
  read.mockImplementation(() => active());
  logout.mockImplementationOnce(offline);
  const user = open('/');
  await user.click(await screen.findByRole('button', { name: 'Sign out' }));
  await screen.findByText(/couldn’t confirm sign-out/);
  expect(screen.queryByText('You’re signed out.')).not.toBeInTheDocument();
  if (!stillActive) read.mockImplementation(guest);
  await user.click(button('Check session'));
  expect(await screen.findByText(stillActive ? 'Signed in' : 'You’re signed out.')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: stillActive ? 'Overview' : 'Sign in' })).toBeInTheDocument();
  expect(logout).toHaveBeenCalledTimes(1);
});
