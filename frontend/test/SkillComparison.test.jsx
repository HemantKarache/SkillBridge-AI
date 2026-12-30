import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import App from '../src/app/App.jsx';
import { emptyOverview } from './overviewExample.js';

const none = {
  matchedRequired: [], missingRequired: [], preferred: [],
  matchedCount: 0, requiredCount: 0, coveragePercent: null,
};
const example = {
  matchedRequired: ['Git', 'Java', 'React', 'Spring Boot'], missingRequired: ['GraphQL', 'REST APIs'],
  preferred: ['Docker'], matchedCount: 4, requiredCount: 6, coveragePercent: 67,
};
const expired = () => Response.json({ code: 'AUTHENTICATION_REQUIRED' }, { status: 401 });
const link = (name) => screen.getByRole('link', { name });
const visit = (name) => fireEvent.click(link(name));
const group = (name) => within(screen.getByRole('region', { name }));
let identity, gap, save;

beforeEach(() => {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  identity = vi.fn(() => Response.json({ studentId: 42 }));
  gap = vi.fn(() => Response.json(example));
  save = vi.fn();
  vi.stubGlobal('fetch', (path, options) => {
    if (path === '/api/session') return identity();
    if (path === '/api/me/skill-gap') return gap(options);
    if (path === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'example' });
    if (path === '/api/me/profile') return options.method === 'PUT' ? save(options)
      : Response.json({ education: null, skills: ['Java'], profileRev: 1, skillRev: 1 });
    if (path === '/api/me/goal') {
      return Response.json({ goalRev: 0, targetRole: null, dailyMinutes: null, deadline: null, timeZone: null });
    }
    if (path === '/api/me/job') {
      return Response.json({ description: 'A saved posting', jobRev: 1,
        skills: [{ name: 'GraphQL', importance: 'REQUIRED', start: null, end: null }] });
    }
    if (options.method === 'GET') return emptyOverview(path);
    throw new Error('Unexpected request');
  });
});

afterEach(() => vi.unstubAllGlobals());

function open(path = '/gaps') {
  render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>);
}

test('waits for a session and never requests personal coverage for a guest', async () => {
  let finish;
  identity.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
  open();
  expect(screen.queryByText('50%')).toBeNull();
  expect(gap).not.toHaveBeenCalled();
  await act(async () => finish(expired()));
  expect(await screen.findByText('3 of 6 required')).toBeVisible();
  expect(gap).not.toHaveBeenCalled();
});

test('shows the saved fraction and keeps optional skills out of both required groups', async () => {
  open();
  expect(await screen.findByText('67%')).toBeVisible();
  expect(screen.getByText('4 of 6 required skills matched')).toBeVisible();
  expect(group('Missing from profile').getAllByRole('listitem').map((li) => li.textContent))
    .toEqual(['GraphQL', 'REST APIs']);
  expect(group('Matched requirements').getByText('React')).toBeVisible();
  expect(group('Preferred skills').getByText('Docker')).toBeVisible();
  expect(screen.getAllByText('Docker')).toHaveLength(1);
  expect(link('Edit my skills')).toHaveAttribute('href', '/profile');
  expect(link('Review target job')).toHaveAttribute('href', '/job');
  expect(screen.queryByText('Sample workspace')).toBeNull();
});

test('asks for the first job with no score', async () => {
  gap.mockImplementation(() => Response.json(none));
  open();
  expect(await screen.findByText('Confirm a target job')).toBeVisible();
  expect(link('Set up target job')).toHaveAttribute('href', '/job');
  expect(screen.queryByText(/%/)).toBeNull();
});

test('asks for review when all skills are preferred', async () => {
  gap.mockImplementation(() => Response.json({ ...none, preferred: ['Kotlin'] }));
  open();
  await screen.findByText('No required skills');
  expect(link('Review target job')).toHaveAttribute('href', '/job');
  expect(group('Preferred skills').getByText('Kotlin')).toBeVisible();
  expect(screen.queryByText(/%/)).toBeNull();
});

test('shows zero when required skills exist but none match', async () => {
  gap.mockImplementation(() => Response.json({ ...none, missingRequired: ['SQL'], requiredCount: 1, coveragePercent: 0 }));
  open();
  expect(await screen.findByText('0%')).toBeVisible();
  expect(screen.getByText('0 of 1 required skill matched')).toBeVisible();
  expect(group('Missing from profile').getByText('SQL')).toBeVisible();
  expect(group('Matched requirements').queryByRole('list')).toBeNull();
});

test('does not invent missing or preferred skills at full coverage', async () => {
  gap.mockImplementation(() => Response.json({ ...none, matchedRequired: ['SQL'],
    matchedCount: 1, requiredCount: 1, coveragePercent: 100 }));
  open();
  await screen.findByText('100%');
  expect(screen.getByText('All required skills are on your profile.')).toBeVisible();
  expect(group('Missing from profile').queryByRole('list')).toBeNull();
  expect(group('Preferred skills').queryByRole('list')).toBeNull();
});

test('keeps the sample and its job linked separately from the student comparison', async () => {
  open('/overview/sample');
  await screen.findByText('Sample progress');
  expect(link('Review sample gaps')).toHaveAttribute('href', '/gaps/sample');
  visit('Review sample gaps');
  visit('Review target job');
  expect(link('View skill gaps')).toHaveAttribute('href', '/gaps/sample');
  visit('View skill gaps');
  expect(gap).not.toHaveBeenCalled();
  visit('View my skill gaps');
  await screen.findByText('67%');
  visit('View sample comparison');
  expect(await screen.findByText('3 of 6 required')).toBeVisible();
  expect(gap).toHaveBeenCalledTimes(1);
});

test('shows a retry instead of a sample or stale score after a failed refresh', async () => {
  open();
  await screen.findByText('67%');
  gap.mockImplementationOnce(() => Response.json({ message: 'Internal details' }, { status: 503 }));
  fireEvent.focus(window);
  expect(await screen.findByRole('alert')).toHaveTextContent('couldn’t load');
  expect(screen.queryByText(/%|Internal details/)).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Retry comparison' }));
  await screen.findByText('67%');
});

test('ignores out-of-order responses when the student returns to the tab', async () => {
  let finish;
  gap.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
  open();
  await waitFor(() => expect(gap).toHaveBeenCalledOnce());
  const { signal } = gap.mock.calls[0][0];
  fireEvent.focus(window);
  await screen.findByText('67%');
  expect(signal.aborted).toBe(true);
  await act(async () => finish(Response.json(none)));
  expect(screen.getByText('67%')).toBeVisible();
});

test('cancels a comparison on navigation and loads fresh data on return', async () => {
  gap.mockImplementationOnce(() => new Promise(() => {}));
  open();
  await waitFor(() => expect(gap).toHaveBeenCalledOnce());
  visit(/^Overview/);
  expect(gap.mock.calls[0][0].signal.aborted).toBe(true);
  await screen.findByText('67%');
  visit(/^Skill gaps/);
  expect(gap.mock.calls[1][0].signal.aborted).toBe(true);
  await screen.findByText('67%');
  expect(gap).toHaveBeenCalledTimes(3);
});

test('clears personal coverage after session expiry', async () => {
  open();
  await screen.findByText('67%');
  gap.mockImplementationOnce(expired);
  fireEvent.focus(window);
  await screen.findByText('Guest preview');
  expect(screen.queryByText('GraphQL')).toBeNull();
  expect(screen.getByText('Sample workspace')).toBeVisible();
});

test('rejects a result when the account changes during the read', async () => {
  identity.mockImplementationOnce(() => Response.json({ studentId: 42 }))
    .mockImplementation(() => Response.json({ studentId: 54 }));
  gap.mockImplementationOnce(() => Response.json(example)).mockImplementation(() => Response.json(none));
  open();
  await screen.findByText('Confirm a target job');
  expect(screen.getByText(/switched to another session/)).toBeVisible();
  expect(screen.queryByText('67%')).toBeNull();
  expect(gap).toHaveBeenCalledTimes(2);
});

test('uses the confirmed job while a draft is open and keeps that draft intact', async () => {
  open('/job');
  const category = await screen.findByLabelText('Category for GraphQL');
  fireEvent.change(category, { target: { value: 'Preferred' } });
  visit('View my skill gaps');
  await screen.findByText('67%');
  expect(screen.getByText(/Your draft stays separate/)).toBeVisible();
  expect(group('Missing from profile').getByText('GraphQL')).toBeVisible();
  visit('Review target job');
  expect(screen.getByLabelText('Category for GraphQL')).toHaveValue('Preferred');
});

test('waits for a pending profile save before reading coverage', async () => {
  let finish;
  save.mockImplementation(() => new Promise((resolve) => { finish = resolve; }));
  // Finish the initial session and profile reads before simulating a pending save.
  await act(async () => open('/profile'));
  const input = screen.getByRole('textbox', { name: 'Skill name' });
  fireEvent.change(input, { target: { value: 'React.js' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save profile' }));
  await waitFor(() => expect(save).toHaveBeenCalledOnce());
  visit(/^Skill gaps/);
  expect(screen.getByText(/Waiting for your save/)).toBeVisible();
  expect(gap).not.toHaveBeenCalled();
  await act(async () => finish(Response.json({ education: null, skills: ['Java', 'React.js'], profileRev: 2, skillRev: 2 })));
  await screen.findByText('67%');
  expect(gap).toHaveBeenCalledOnce();
});
