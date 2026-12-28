import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import App from '../src/app/App.jsx';

const posting = 'React.js, React and SQL';
const matches = [{ name: 'React', start: 0, end: 8 }, { name: 'SQL', start: 20, end: 23 }];
const denied = (status, code) => Response.json({ code, message: 'Internal details' }, { status });
let identity, csrf, suggest;

beforeEach(() => {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  identity = vi.fn(() => Response.json({ studentId: 42 }));
  csrf = vi.fn(() => Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test-token' }));
  suggest = vi.fn(() => Response.json({ skills: matches }));
  vi.stubGlobal('fetch', (path, options) => {
    if (path === '/api/session') return identity();
    if (path === '/api/csrf') return csrf();
    if (path === '/api/me/job/suggestions') return suggest(options);
    throw new Error('Unexpected request');
  });
});

afterEach(() => vi.unstubAllGlobals());

function open() {
  const user = userEvent.setup();
  render(<MemoryRouter initialEntries={['/job']}><App /></MemoryRouter>);
  return user;
}

const description = () => screen.findByLabelText(/Paste the role/);
const button = (name) => screen.getByRole('button', { name });
const category = (name) => screen.getByLabelText('Category for ' + name);
const missing = () => screen.getByLabelText('Add a missing skill');
const change = (input, value) => fireEvent.change(input, { target: { value } });

async function review(text = posting) {
  const user = open();
  change(await description(), text);
  fireEvent.click(button('Find skills'));
  await screen.findByLabelText('Add a missing skill');
  return user;
}

test('leaves the example job and study goal available to guests', async () => {
  identity.mockImplementation(() => denied(401, 'AUTHENTICATION_REQUIRED'));
  open();
  await screen.findByText('Guest preview');
  expect(button('Try this study goal')).toBeEnabled();
  expect(screen.queryByLabelText(/Paste the role/)).toBeNull();
  expect(csrf).not.toHaveBeenCalled();
});

test('checks invisible input, control characters and the Unicode limit before requesting a token', async () => {
  open();
  const field = await description();
  for (const value of ['\t \u200b', 'Java\u0000', '🧑'.repeat(20_001)]) {
    change(field, value);
    fireEvent.click(button('Find skills'));
    expect(field).toHaveFocus();
    expect(field).toHaveAttribute('aria-invalid', 'true');
  }
  expect(csrf).not.toHaveBeenCalled();
  expect(screen.getByText('20,001 / 20,000 characters')).toBeVisible();
  change(field, '🧑'.repeat(20_000));
  expect(field).toHaveAttribute('aria-invalid', 'false');
  suggest.mockImplementationOnce(() => Response.json({ skills: [] }));
  fireEvent.click(button('Find skills'));
  await screen.findByText(/No skills on the list/);
});

test('fills the sample without submitting or overwriting typed text', async () => {
  open();
  const field = await description();
  fireEvent.click(button('Use sample job'));
  expect(field.value).toContain('Java full-stack internship');
  expect(field).toHaveFocus();
  expect(screen.queryByText('Use sample job')).toBeNull();
  expect(suggest).not.toHaveBeenCalled();
});

test('uses the original text for highlights, renders markup literally and leaves categories undecided', async () => {
  const text = '🚀 <img src=x> React.js and React';
  const start = text.indexOf('React');
  suggest.mockImplementationOnce(() => Response.json({ skills: [{ name: 'React', start, end: start + 8 }] }));
  await review(text);
  const source = screen.getByLabelText('Job description with highlighted skills');
  expect(source.textContent).toBe(text);
  expect(source.querySelector('img')).toBeNull();
  expect(source.querySelector('mark')).toHaveTextContent('React.js');
  expect(screen.getByText('Review skills')).toHaveFocus();
  expect(category('React')).toHaveValue('');
  expect(button('Copy requirements')).toBeDisabled();
});

test('removes the source highlight, blocks a repeated alias and adds a custom name by keyboard', async () => {
  const user = await review();
  fireEvent.click(button('Remove SQL'));
  expect(category('React')).toHaveFocus();
  expect(document.querySelectorAll('mark')).toHaveLength(1);
  change(missing(), 'reactJS');
  fireEvent.click(button('Add'));
  expect(screen.getByText('That skill is already on your list.')).toBeVisible();
  change(missing(), ' GraphQL ');
  await user.keyboard('{Enter}');
  expect(category('GraphQL')).toHaveValue('');
  expect(missing()).toHaveFocus();
  expect(screen.getByText('2 / 100')).toBeVisible();
});

test('allows manual review when the catalogue misses every skill', async () => {
  suggest.mockImplementationOnce(() => Response.json({ skills: [] }));
  await review('Elixir');
  expect(screen.queryByText('Copy requirements')).toBeNull();
  change(missing(), 'Elixir');
  fireEvent.click(button('Add'));
  expect(category('Elixir')).toHaveValue('');
  fireEvent.click(button('Remove Elixir'));
  expect(missing()).toHaveFocus();
});

test('copies only the completed list in category order and clears stale feedback', async () => {
  await review();
  const copy = vi.spyOn(navigator.clipboard, 'writeText').mockResolvedValue();
  change(category('React'), 'Preferred');
  expect(button('Copy requirements')).toBeDisabled();
  change(category('SQL'), 'Required');
  change(missing(), 'GraphQL');
  expect(screen.queryByText('Copy requirements')).toBeNull();
  change(missing(), '');
  fireEvent.click(button('Copy requirements'));
  await screen.findByText('Requirements copied.');
  expect(copy).toHaveBeenCalledWith('Required\n• SQL\n\nPreferred\n• React');
  change(category('SQL'), 'Preferred');
  expect(screen.queryByText('Requirements copied.')).toBeNull();
});

test('offers manual copying when the clipboard is blocked', async () => {
  await review();
  vi.spyOn(navigator.clipboard, 'writeText').mockRejectedValue(new Error('Blocked'));
  change(category('React'), 'Required');
  fireEvent.click(button('Remove SQL'));
  fireEvent.click(button('Copy requirements'));
  const fallback = await screen.findByLabelText('Select and copy your requirements');
  expect(fallback).toHaveValue('Required\n• React');
  expect(fallback).toHaveAttribute('readonly');
});

test('cancelling a text change restores the review and new suggestions replace it only on success', async () => {
  await review();
  change(category('React'), 'Preferred');
  fireEvent.click(button('Edit text'));
  expect(await description()).toHaveFocus();
  expect(button('Find skills')).toBeDisabled();
  change(await description(), 'New');
  fireEvent.click(button('Cancel'));
  expect(category('React')).toHaveValue('Preferred');
  fireEvent.click(button('Edit text'));
  expect(await description()).toHaveValue(posting);
  change(await description(), 'Git');
  suggest.mockImplementationOnce(() => Response.json({ skills: [{ name: 'Git', start: 0, end: 3 }] }));
  fireEvent.click(button('Find skills'));
  await screen.findByLabelText('Category for Git');
  expect(screen.queryByLabelText('Category for React')).toBeNull();
});

test('keeps a draft separate from the job used in the sample coverage', async () => {
  await review();
  change(category('SQL'), 'Required');
  fireEvent.click(screen.getByRole('link', { name: /^Skill gaps/ }));
  const example = screen.getByRole('link', { name: 'Review target job' });
  expect(example).toHaveAttribute('href', '/job/sample');
  fireEvent.click(example);
  expect(screen.getByText('Sample workspace')).toBeVisible();
  fireEvent.click(screen.getByRole('link', { name: /^Target job/ }));
  expect(category('SQL')).toHaveValue('Required');
  expect(suggest).toHaveBeenCalledTimes(1);
});

test('blocks duplicate submissions and cancels an in-flight lookup on navigation', async () => {
  let finish;
  suggest.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
  open();
  const input = await description();
  change(input, posting);
  fireEvent.submit(input.form);
  fireEvent.submit(input.form);
  await waitFor(() => expect(suggest).toHaveBeenCalledTimes(1));
  expect(button('Finding skills…')).toBeDisabled();
  expect(button('Sign out')).toBeDisabled();
  fireEvent.click(screen.getByRole('link', { name: /^Overview/ }));
  expect(suggest.mock.calls[0][0].signal.aborted).toBe(true);
  await act(async () => finish(Response.json({ skills: matches })));
  fireEvent.click(screen.getByRole('link', { name: /^Target job/ }));
  expect(await description()).toHaveValue(posting);
  expect(button('Find skills')).toBeEnabled();
});

test('preserves text on a failed request, refreshes the token on explicit retry and hides server messages', async () => {
  suggest.mockImplementationOnce(() => denied(403, 'INVALID_CSRF_TOKEN'))
    .mockRejectedValueOnce(new TypeError('Network'));
  open();
  change(await description(), posting);
  fireEvent.click(button('Find skills'));
  await screen.findByText(/Choose Find skills again/);
  expect(screen.queryByText('Internal details')).toBeNull();
  expect(suggest).toHaveBeenCalledTimes(1);
  fireEvent.click(button('Find skills'));
  await screen.findByText(/Your text is still here/);
  expect(csrf).toHaveBeenCalledTimes(2);
  expect(await description()).toHaveValue(posting);
  fireEvent.click(button('Find skills'));
  await screen.findByLabelText('Category for React');
});

test('removes the private draft when the session expires', async () => {
  suggest.mockImplementationOnce(() => denied(401, 'AUTHENTICATION_REQUIRED'));
  open();
  change(await description(), posting);
  fireEvent.click(button('Find skills'));
  await screen.findByText('Guest preview');
  expect(screen.queryByDisplayValue(posting)).toBeNull();
});

test('discards text without sending it after another tab changes the account', async () => {
  open();
  change(await description(), posting);
  identity.mockImplementation(() => Response.json({ studentId: 99 }));
  fireEvent.click(button('Find skills'));
  await waitFor(() => expect(screen.getByLabelText(/Paste the role/)).toHaveValue(''));
  expect(suggest).not.toHaveBeenCalled();
});
