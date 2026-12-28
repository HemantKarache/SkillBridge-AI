import { act, fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import App from '../src/app/App.jsx';

const address = 'Student+Practice@Example.TEST';
const secret = '  a practice phrase 🌱  ';
let send;

beforeEach(() => {
  send = vi.fn();
  vi.stubGlobal('fetch', (path, options) => {
    if (path === '/api/session' && options.method === 'GET') {
      return Response.json({ code: 'AUTHENTICATION_REQUIRED' }, { status: 401 });
    }
    return send(path, options);
  });
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
});

afterEach(() => vi.unstubAllGlobals());

function reply(body, status = 200) {
  send.mockResolvedValueOnce(Response.json(body, { status }));
}

function csrf(token = 'private-token') {
  reply({ headerName: 'X-CSRF-TOKEN', token });
}

async function open() {
  const user = userEvent.setup();
  render(<MemoryRouter initialEntries={['/register']}><App /></MemoryRouter>);
  const email = await screen.findByLabelText('Email address');
  const password = screen.getByLabelText('Password');
  function fill() {
    fireEvent.change(email, { target: { value: address } });
    fireEvent.change(password, { target: { value: secret } });
  }
  return { user, email, password, fill, submit: screen.getByRole('button', { name: 'Create account' }) };
}

test('waits for a valid submission and focuses the first invalid field', async () => {
  const { user, email, password, submit } = await open();
  expect(document.title).toBe('Create account · SkillBridge AI');
  expect(email).toHaveAttribute('autocomplete', 'username');
  expect(password).toHaveAttribute('autocomplete', 'new-password');
  expect(password).toHaveAttribute('type', 'password');
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  await user.click(submit);
  expect(email).toHaveFocus();
  expect(email).toHaveAccessibleDescription('Enter your email address.');
  expect(password).toHaveAttribute('aria-invalid', 'true');
  fireEvent.change(email, { target: { value: address } });
  await user.click(submit);
  expect(password).toHaveFocus();
  expect(send).not.toHaveBeenCalled();
});

test('shows inline feedback on blur and clears it as the student corrects the field', async () => {
  const { user, email, password } = await open();
  await user.type(email, 'no@dot');
  await user.tab();
  expect(email).toHaveAccessibleDescription(/valid email address/);
  fireEvent.change(email, { target: { value: address } });
  expect(email).toHaveAttribute('aria-invalid', 'false');
  fireEvent.change(password, { target: { value: 'too short' } });
  await user.tab();
  expect(password).toHaveAccessibleDescription(/at least 15 characters/);
  fireEvent.change(password, { target: { value: secret } });
  expect(password).toHaveAccessibleDescription(/Spaces count/);
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  expect(send).not.toHaveBeenCalled();
});

test('reveals and hides the entered password without submitting', async () => {
  const { user, password, fill } = await open();
  fill();
  await user.click(screen.getByRole('button', { name: 'Show password' }));
  expect(password).toHaveAttribute('type', 'text');
  await user.keyboard('{Enter}');
  expect(password).toHaveAttribute('type', 'password');
  expect(password).toHaveValue(secret);
  expect(send).not.toHaveBeenCalled();
});

test('submits by keyboard, confirms creation and stays signed out', async () => {
  const { user, password, fill } = await open();
  csrf();
  reply({ studentId: 4321 }, 201);
  fill();
  await user.click(password);
  await user.keyboard('{Enter}');
  const heading = await screen.findByRole('heading', { name: 'Account created' });
  expect(heading).toHaveFocus();
  expect(screen.getByRole('link', { name: 'Sign in' })).toHaveAttribute('href', '/login');
  expect(document.title).toBe('Account created · SkillBridge AI');
  expect(send.mock.calls.map(([path]) => path)).toEqual(['/api/csrf', '/api/accounts']);
  const request = send.mock.calls[1][1];
  expect(request.headers['X-CSRF-TOKEN']).toBe('private-token');
  expect(JSON.parse(request.body)).toEqual({ email: address.toLowerCase(), password: secret });
  expect(document.querySelector('input')).toBeNull();
  for (const value of [secret, address, '4321', 'private-token']) {
    expect(document.body.innerHTML).not.toContain(value);
  }
  expect(localStorage.length + sessionStorage.length).toBe(0);
  await user.click(screen.getByRole('link', { name: 'Explore as a guest' }));
  expect(screen.getByRole('heading', { name: 'Overview' })).toHaveFocus();
});

test('blocks another submission and editing while a registration is pending', async () => {
  const { user, email, password, fill, submit } = await open();
  csrf();
  let finish;
  send.mockReturnValueOnce(new Promise((resolve) => { finish = resolve; }));
  fill();
  await user.click(submit);
  expect(submit).toBeDisabled();
  expect(submit).toHaveTextContent('Creating account');
  expect(email).toHaveAttribute('readonly');
  expect(password).toHaveAttribute('readonly');
  fireEvent.submit(screen.getByRole('form'));
  expect(send).toHaveBeenCalledTimes(2);
  finish(Response.json({ studentId: 42 }, { status: 201 }));
  expect(await screen.findByRole('heading', { name: 'Account created' })).toBeInTheDocument();
  expect(send).toHaveBeenCalledTimes(2);
});

test.each([
  ['INVALID_EMAIL', 400, 'Email address', /spelling/],
  ['INVALID_PASSWORD', 400, 'Password', /different password/],
  ['REGISTRATION_CONFLICT', 409, 'Email address', /another email/],
])('maps %s to the field and never displays server details', async (code, status, field, message) => {
  const { user, fill, submit } = await open();
  csrf();
  reply({ code, message: 'private server detail' }, status);
  fill();
  await user.click(submit);
  expect(await screen.findByRole('alert')).toHaveTextContent(message);
  expect(screen.getByLabelText(field)).toHaveFocus();
  expect(screen.getByLabelText(field)).toHaveAccessibleDescription(message);
  expect(screen.queryByText(/private server detail/)).not.toBeInTheDocument();
  expect(submit).toBeEnabled();
});

test('sends no credentials when the initial token request fails and recovers on retry', async () => {
  const { user, fill, submit } = await open();
  reply({ message: 'unexpected upstream error' }, 502);
  csrf();
  reply({ studentId: 12 }, 201);
  fill();
  await user.click(submit);
  expect(await screen.findByRole('alert')).toHaveTextContent(/connection/);
  expect(send).toHaveBeenCalledTimes(1);
  expect(send.mock.calls[0][0]).toBe('/api/csrf');
  expect(send.mock.calls[0][1].body).toBeUndefined();
  await user.click(submit);
  expect(await screen.findByRole('heading', { name: 'Account created' })).toBeInTheDocument();
  expect(send.mock.calls.map(([path]) => path)).toEqual(['/api/csrf', '/api/csrf', '/api/accounts']);
});

test('preserves input on CSRF expiry and fetches a fresh token only on explicit resubmission', async () => {
  const { user, fill, password, submit } = await open();
  csrf();
  reply({ code: 'INVALID_CSRF_TOKEN' }, 403);
  csrf('replacement');
  reply({ studentId: 1 }, 201);
  fill();
  await user.click(submit);
  expect(await screen.findByRole('alert')).toHaveTextContent(/session changed/);
  expect(password).toHaveValue(secret);
  expect(send).toHaveBeenCalledTimes(2);
  await user.click(submit);
  expect(await screen.findByRole('heading', { name: 'Account created' })).toBeInTheDocument();
  expect(send).toHaveBeenCalledTimes(4);
  expect(send.mock.calls[3][1].headers['X-CSRF-TOKEN']).toBe('replacement');
});

test.each(['network failure', 'invalid success body', 'server error'])(
  'avoids claiming success or replaying a write after %s', async (failure) => {
    const { user, fill, submit } = await open();
    csrf();
    if (failure === 'network failure') send.mockRejectedValueOnce(new TypeError('private detail'));
    if (failure === 'invalid success body') reply({ studentId: 'private detail' }, 201);
    if (failure === 'server error') reply({ message: 'private detail' }, 500);
    fill();
    await user.click(submit);
    expect(await screen.findByRole('alert')).toHaveTextContent(/couldn’t confirm registration/);
    expect(screen.queryByText(/private detail/)).not.toBeInTheDocument();
    expect(send).toHaveBeenCalledTimes(2);
    expect(submit).toBeEnabled();
  },
);

test('a late success cannot replace the guest page after navigation', async () => {
  const { user, fill, submit } = await open();
  csrf();
  let finish;
  send.mockReturnValueOnce(new Promise((resolve) => { finish = resolve; }));
  fill();
  await user.click(submit);
  await user.click(screen.getByRole('link', { name: 'Explore as a guest' }));
  await act(async () => finish(Response.json({ studentId: 1 }, { status: 201 })));
  expect(screen.getByRole('heading', { name: 'Overview' })).toHaveFocus();
  expect(document.title).toBe('Overview · SkillBridge AI');
});
