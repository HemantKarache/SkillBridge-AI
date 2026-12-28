import { MemoryRouter } from 'react-router';
import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, expect, test, vi } from 'vitest';
import App from '../src/app/App.jsx';

afterEach(() => vi.unstubAllGlobals());

async function openPreview() {
  vi.stubGlobal('fetch', () => Response.json({ code: 'AUTHENTICATION_REQUIRED' }, { status: 401 }));
  const user = userEvent.setup();
  render(<MemoryRouter initialEntries={['/profile']}><App /></MemoryRouter>);
  await screen.findByText('Guest preview');
  return {
    user,
    role: screen.getByRole('textbox', { name: 'Target role (optional)' }),
    time: screen.getByRole('textbox', { name: 'Daily study time' }),
    copy: screen.getByRole('button', { name: 'Copy study goal' }),
    reset: screen.getByRole('button', { name: 'Reset' }),
  };
}

test('starts at one hour a day and seven hours a week', async () => {
  const { role, time, copy } = await openPreview();
  expect(role).toHaveValue('');
  expect(time).toHaveValue('60');
  expect(time).toHaveAccessibleDescription('minutes');
  expect(screen.getByRole('button', { pressed: true })).toHaveTextContent('60 min');
  expect(screen.getByText('7 hours')).toBeInTheDocument();
  expect(copy).toBeEnabled();
});

test('switching to a preset updates the total without copying the goal', async () => {
  const { user, time } = await openPreview();
  const write = vi.spyOn(navigator.clipboard, 'writeText');
  await user.click(screen.getByRole('button', { name: '90 min' }));
  expect(time).toHaveValue('90');
  expect(screen.getByRole('button', { pressed: true })).toHaveTextContent('90 min');
  expect(screen.getByText('10 hours 30 min')).toBeInTheDocument();
  expect(write).not.toHaveBeenCalled();
});

test('prevents copying an invalid time and recovers after a custom value', async () => {
  const { user, time, copy } = await openPreview();
  await user.clear(time);
  await user.type(time, '0');
  expect(screen.getByRole('alert')).toHaveTextContent('Enter a whole number from 1 to 1,440.');
  expect(time).toBeInvalid();
  expect(copy).toBeDisabled();
  expect(screen.getByText('Check your daily time')).toBeInTheDocument();

  await user.clear(time);
  await user.type(time, '73');
  expect(time).toBeValid();
  expect(copy).toBeEnabled();
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { pressed: true })).not.toBeInTheDocument();
  expect(screen.getByText('8 hours 31 min')).toBeInTheDocument();
});

test('copies the typed role and clears confirmation when the role changes', async () => {
  const { user, role, copy } = await openPreview();
  await user.type(role, 'SDE');
  await user.click(copy);
  expect(await navigator.clipboard.readText()).toBe(
    'SDE — 1 hour per day for 7 days (7 hours total).',
  );
  expect(screen.getByRole('status')).toHaveTextContent('Study goal copied');
  await user.clear(role);
  expect(screen.getByRole('status')).toBeEmptyDOMElement();
});

test('provides a selectable fallback when the clipboard is blocked', async () => {
  const { user, copy } = await openPreview();
  vi.spyOn(navigator.clipboard, 'writeText').mockRejectedValue(new Error('Denied'));
  await user.click(copy);
  const fallback = await screen.findByRole('textbox', { name: 'Select and copy your study goal' });
  expect(screen.getByRole('status')).toHaveTextContent('Automatic copying is unavailable.');
  expect(fallback).toHaveAttribute('readonly');
  expect(fallback).toHaveValue('Study goal — 1 hour per day for 7 days (7 hours total).');
  await user.tab();
  await user.tab();
  expect(fallback).toHaveFocus();
  expect(fallback.selectionStart).toBe(0);
  expect(fallback.selectionEnd).toBe(fallback.value.length);
  await user.click(screen.getByRole('button', { name: '30 min' }));
  expect(fallback).not.toBeInTheDocument();
});

test('resets both fields and the weekly total', async () => {
  const { user, role, time, reset } = await openPreview();
  await user.type(role, 'QA');
  await user.click(screen.getByRole('button', { name: '120 min' }));
  await user.click(reset);
  expect(role).toHaveValue('');
  expect(time).toHaveValue('60');
  expect(screen.getByText('7 hours')).toBeInTheDocument();
});

function delayFirstCopy() {
  let finish;
  const pending = new Promise((resolve) => { finish = resolve; });
  const write = vi.spyOn(navigator.clipboard, 'writeText').mockReturnValueOnce(pending);
  return { write, finish };
}

test('reset dismisses a pending copy even when the original goal was unchanged', async () => {
  const { user, copy, reset } = await openPreview();
  const { write, finish } = delayFirstCopy();
  await user.click(copy);
  expect(write).toHaveBeenCalledOnce();
  await user.click(reset);
  await act(async () => { finish(); });
  expect(screen.getByRole('status')).toBeEmptyDOMElement();
});

test('an older success cannot hide a more recent manual copy instruction', async () => {
  const { user, copy } = await openPreview();
  const { write, finish } = delayFirstCopy();
  write.mockRejectedValueOnce(new Error('Denied'));
  await user.click(copy);
  await user.click(copy);
  const fallback = await screen.findByLabelText('Select and copy your study goal');
  await act(async () => { finish(); });
  expect(fallback).toBeInTheDocument();
  expect(screen.getByRole('status')).toHaveTextContent('Automatic copying is unavailable.');
});
