import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import App from '../src/app/App.jsx';

const health = { application: 'SkillBridge AI', status: 'UP' };
const csrf = { headerName: 'X-CSRF-TOKEN', token: 'keep-this-private' };
let send;

beforeEach(() => {
  send = vi.fn();
  vi.stubGlobal('fetch', send);
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
});

afterEach(() => vi.unstubAllGlobals());

function open(path = '/dev/api') {
  const user = userEvent.setup();
  render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>);
  return (name) => user.click(screen.getByRole('button', { name }));
}

test('keeps the sample workspace usable if the session check fails', async () => {
  send.mockRejectedValueOnce(new TypeError('offline'));
  open('/');
  expect(screen.getByRole('heading', { name: 'Overview' })).toBeInTheDocument();
  expect(await screen.findByText(/couldn’t check your session/)).toBeInTheDocument();
  expect(send.mock.calls.map(([url, options]) => [url, options.method])).toEqual([['/api/session', 'GET']]);
});

test('checks health before CSRF on demand and keeps the token off screen', async () => {
  const click = open();
  expect(send).not.toHaveBeenCalled();
  send.mockResolvedValueOnce(Response.json(health)).mockResolvedValueOnce(Response.json(csrf));
  await click('Check connection');
  expect(await screen.findByText('Both checks passed.')).toBeInTheDocument();
  expect(send.mock.calls.map(([url, options]) => [url, options.method])).toEqual([
    ['/api/health', 'GET'], ['/api/csrf', 'GET'],
  ]);
  expect(document.body.innerHTML).not.toContain(csrf.token);
  expect(localStorage.length + sessionStorage.length).toBe(0);
});

test('waits for health and offers a retry when a different application responds', async () => {
  const click = open();
  let finish;
  send.mockReturnValueOnce(new Promise((resolve) => { finish = resolve; }));
  await click('Check connection');
  expect(screen.getByRole('button', { name: 'Checking…' })).toBeDisabled();
  finish(Response.json({ application: 'Different server', status: 'UP' }));
  expect(await screen.findByText(/port 8080/)).toBeInTheDocument();
  expect(send).toHaveBeenCalledTimes(1);
  send.mockResolvedValueOnce(Response.json(health)).mockResolvedValueOnce(Response.json(csrf));
  await click('Try again');
  expect(await screen.findByText('Both checks passed.')).toBeInTheDocument();
});

test('identifies a failed token check without displaying error details', async () => {
  const click = open();
  send.mockResolvedValueOnce(Response.json(health)).mockResolvedValueOnce(Response.json({
    code: 'INTERNAL_ERROR', message: 'service details',
  }, { status: 500 }));
  await click('Check connection');
  expect(await screen.findByText(/token check failed/)).toBeInTheDocument();
  expect(document.body.innerHTML).not.toContain('service details');
  expect(screen.getByRole('link', { name: 'Back to overview' })).toHaveAttribute('href', '/');
});
