import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { beforeEach, expect, test, vi } from 'vitest';
import App from '../src/app/App.jsx';

beforeEach(() => {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
});

function open(path) {
  const user = userEvent.setup();
  render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>);
  return user;
}

function workspace() {
  return within(screen.getByRole('navigation', { name: 'Workspace' }));
}

test.each([
  ['/', 'Overview'],
  ['/plan', 'Study plan'],
  ['/gaps', 'Skill gaps'],
  ['/job', 'Target job'],
  ['/profile', 'My profile'],
])('opens %s directly with one current workspace destination', (path, title) => {
  open(path);
  expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(title);
  expect(document.title).toBe(`${title} · SkillBridge AI`);
  expect(workspace().getAllByRole('link')).toHaveLength(5);
  expect(workspace().getByRole('link', { current: 'page' })).toHaveAttribute('href', path);
});

test('keeps the current destination on a URL with a trailing slash', () => {
  open('/plan/');
  expect(workspace().getByRole('link', { current: 'page' })).toHaveAttribute('href', '/plan');
});

test('keeps navigation in place and moves keyboard focus to the new heading', async () => {
  const user = open('/');
  const nav = screen.getByRole('navigation');
  await user.click(screen.getByRole('link', { name: 'View study plan' }));
  expect(screen.getByRole('heading', { level: 1, name: 'Study plan' })).toHaveFocus();
  expect(workspace().getByRole('link', { current: 'page' })).toHaveAttribute('href', '/plan');
  expect(screen.getByRole('navigation')).toBe(nav);
  expect(window.scrollTo).toHaveBeenCalledWith(0, 0);
  await user.click(screen.getByRole('link', { name: 'SkillBridge AI home' }));
  expect(screen.getByRole('heading', { name: 'Overview' })).toHaveFocus();
});

test('links the sample coverage to the corresponding job requirements', async () => {
  const user = open('/');
  await user.click(screen.getByRole('link', { name: 'Review skill gaps' }));
  expect(screen.getByText('3 of 6 required')).toBeInTheDocument();
  await user.click(screen.getByRole('link', { name: 'Review target job' }));
  expect(screen.getByRole('heading', { name: 'Required skills' })).toBeInTheDocument();
  expect(screen.getByText('Docker')).toBeInTheDocument();
});

test('starts a local draft from the example without changing the sample', async () => {
  const user = open('/job');
  await user.click(screen.getByRole('button', { name: 'Try this study goal' }));
  expect(screen.getByLabelText(/Target role/)).toHaveValue('Java full-stack internship');
  expect(screen.getByLabelText('Daily study time')).toHaveValue('120');
  expect(screen.getByText('14 hours')).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'Reset' }));
  await user.click(workspace().getByRole('link', { name: /Target job/ }));
  expect(screen.getByRole('button', { name: 'Try this study goal' })).toBeEnabled();
});

test('protects an edited draft when visiting another screen', async () => {
  const user = open('/profile');
  await user.type(screen.getByLabelText(/Target role/), 'QA');
  await user.click(screen.getByRole('button', { name: '90 min' }));
  await user.click(workspace().getByRole('link', { name: /Target job/ }));
  expect(screen.queryByRole('button', { name: 'Try this study goal' })).not.toBeInTheDocument();
  await user.click(screen.getByRole('link', { name: 'Open my draft' }));
  expect(screen.getByLabelText(/Target role/)).toHaveValue('QA');
  expect(screen.getByText('10 hours 30 min')).toBeInTheDocument();
});

test('links the sign-in preview to registration and back to the guest workspace', async () => {
  const user = open('/');
  await user.click(screen.getByRole('link', { name: 'Sign in' }));
  expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
  expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
  expect(document.querySelector('input')).toBeNull();
  await user.click(screen.getByRole('link', { name: 'Create account' }));
  expect(screen.getByRole('heading', { name: 'Create account' })).toHaveFocus();
  expect(screen.getByLabelText('Email address')).toBeRequired();
  expect(screen.getByLabelText('Password')).toHaveAttribute('type', 'password');
  await user.click(screen.getByRole('link', { name: 'Explore as a guest' }));
  expect(screen.getByRole('heading', { name: 'Overview' })).toHaveFocus();
});

test('recovers from an unknown nested address', async () => {
  const user = open('/unknown/deep/link');
  expect(screen.getByRole('heading', { name: 'Page not found' })).toBeInTheDocument();
  await user.click(screen.getByRole('link', { name: 'Back to overview' }));
  expect(screen.getByRole('heading', { name: 'Overview' })).toBeInTheDocument();
});
