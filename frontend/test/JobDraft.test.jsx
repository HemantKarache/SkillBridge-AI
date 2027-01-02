import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import App from '../src/app/App.jsx';
import { emptyOverview } from './overviewExample.js';

const posting = 'React.js, React and SQL';
const matches = [{ name: 'React', start: 0, end: 8 }, { name: 'SQL', start: 20, end: 23 }];
const denied = (status, code) => Response.json({ code, message: 'Internal details' }, { status });
const empty = { description: null, jobRev: 0, skills: [] };
const stored = {
  description: posting, jobRev: 1,
  skills: [
    { ...matches[0], importance: 'REQUIRED' },
    { name: 'GraphQL', importance: 'PREFERRED', start: null, end: null },
  ],
};
const savedSkills = (...skills) => Response.json({ education: null, skills, profileRev: 1, skillRev: 1 });
let identity, csrf, suggest, read, confirm, profile;

beforeEach(() => {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  profile = vi.fn(() => savedSkills('React.js', 'JS'));
  identity = vi.fn(() => Response.json({ studentId: 42 }));
  csrf = vi.fn(() => Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test-token' }));
  suggest = vi.fn(() => Response.json({ skills: matches }));
  read = vi.fn(() => Response.json(empty));
  confirm = vi.fn(({ body }) => {
    const job = JSON.parse(body);
    const skills = job.skills.map((row) => ({
      start: null, end: null, ...matches.find((match) => match.name === row.name), ...row,
    }));
    return Response.json({ ...job, skills, jobRev: job.jobRev + 1 }, { status: job.jobRev ? 200 : 201 });
  });
  vi.stubGlobal('fetch', (path, options) => {
    if (path === '/api/session') return identity();
    if (path === '/api/csrf') return csrf();
    if (path === '/api/me/profile') return profile(options);
    if (path === '/api/me/job') return (options.method === 'GET' ? read : confirm)(options);
    if (path === '/api/me/job/suggestions') return suggest(options);
    if (options.method === 'GET') return emptyOverview(path);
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
  expect(read).not.toHaveBeenCalled();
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
  fireEvent.click(screen.getByRole('link', { name: /^Overview/ }));
  expect(screen.getByText(/Overview uses saved information/)).toBeVisible();
  fireEvent.click(screen.getByRole('link', { name: 'View sample overview' }));
  fireEvent.click(screen.getByRole('link', { name: 'Review sample gaps' }));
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

const confirmButton = () => button('Confirm requirements');

async function openSavedJob() {
  read.mockImplementation(() => Response.json(stored));
  open();
  await screen.findByLabelText('Category for React');
}

test('waits for the saved job and retries a failed load without starting a blank draft', async () => {
  read.mockRejectedValueOnce(new TypeError('Offline'));
  open();
  await screen.findByText(/couldn’t load your confirmed job/);
  expect(screen.queryByLabelText(/Paste the role/)).toBeNull();
  fireEvent.click(button('Retry job'));
  expect(await description()).toHaveValue('');
  expect(read).toHaveBeenCalledTimes(2);
  expect(confirm).not.toHaveBeenCalled();
});

test('restores saved categories and highlights, including manual additions and removed suggestions', async () => {
  await openSavedJob();
  expect(category('React')).toHaveValue('Required');
  expect(category('GraphQL')).toHaveValue('Preferred');
  expect(screen.queryByLabelText('Category for SQL')).toBeNull();
  expect(document.querySelectorAll('mark')).toHaveLength(1);
  expect(document.querySelector('mark')).toHaveTextContent('React.js');
  expect(confirmButton()).toBeDisabled();
  expect(suggest).not.toHaveBeenCalled();
  expect(csrf).not.toHaveBeenCalled();
});

test('requires a complete nonempty review and sends only names, categories, source and revision', async () => {
  await review();
  expect(confirmButton()).toBeDisabled();
  change(category('React'), 'Required');
  fireEvent.click(button('Remove SQL'));
  change(missing(), 'GraphQL');
  expect(confirmButton()).toBeDisabled();
  fireEvent.click(button('Add'));
  expect(confirmButton()).toBeDisabled();
  change(category('GraphQL'), 'Preferred');
  expect(confirm).not.toHaveBeenCalled();
  fireEvent.click(confirmButton());
  await screen.findByText('Requirements confirmed.');
  const [options] = confirm.mock.calls[0];
  expect(options.method).toBe('PUT');
  expect(options.headers['X-CSRF-TOKEN']).toBe('test-token');
  expect(JSON.parse(options.body)).toEqual({
    description: posting, jobRev: 0,
    skills: [{ name: 'React', importance: 'REQUIRED' }, { name: 'GraphQL', importance: 'PREFERRED' }],
  });
  expect(confirmButton()).toBeDisabled();
  expect(screen.getByText('1 required · 1 preferred')).toBeVisible();
  change(category('GraphQL'), 'Required');
  fireEvent.click(confirmButton());
  await waitFor(() => expect(confirm).toHaveBeenCalledTimes(2));
  expect(JSON.parse(confirm.mock.calls[1][0].body).jobRev).toBe(1);
  await screen.findByText('Requirements confirmed.');
});

test('rejects invisible manual names and prevents confirming an empty list', async () => {
  await review();
  fireEvent.click(button('Remove React'));
  fireEvent.click(button('Remove SQL'));
  change(missing(), '\u200b');
  fireEvent.click(button('Add'));
  expect(screen.getByText('Enter a visible skill name.')).toBeVisible();
  change(missing(), '');
  expect(confirmButton()).toBeDisabled();
  fireEvent.click(button('Discard edits'));
  expect(await description()).toHaveValue('');
  expect(confirm).not.toHaveBeenCalled();
});

test('allows an explicitly preferred-only job and restores the confirmed values on discard', async () => {
  await openSavedJob();
  change(category('React'), 'Preferred');
  expect(screen.getByText(/All skills are preferred/)).toBeVisible();
  expect(confirmButton()).toBeEnabled();
  change(missing(), 'React.js');
  fireEvent.click(button('Add'));
  fireEvent.click(button('Discard edits'));
  expect(screen.queryByText(/already on your list/)).toBeNull();
  expect(category('React')).toHaveValue('Required');
  expect(missing()).toHaveValue('');
  expect(confirmButton()).toBeDisabled();
  expect(confirm).not.toHaveBeenCalled();
});

test('prevents duplicate confirmations, editing and sign-out while saving', async () => {
  let finish;
  confirm.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
  await openSavedJob();
  change(category('GraphQL'), 'Required');
  const save = confirmButton();
  fireEvent.click(save);
  fireEvent.click(save);
  await waitFor(() => expect(confirm).toHaveBeenCalledTimes(1));
  expect(button('Sign out')).toBeDisabled();
  expect(button('Edit text')).toBeDisabled();
  expect(category('React')).toBeDisabled();
  expect(button('Discard edits')).toBeDisabled();
  await act(async () => finish(Response.json({ ...stored, jobRev: 2,
    skills: stored.skills.map((s) => ({ ...s, importance: 'REQUIRED' })) })));
  expect(button('Sign out')).toBeEnabled();
  expect(confirmButton()).toBeDisabled();
});

test('keeps a conflicting draft and only submits the reviewed revision after another click', async () => {
  await openSavedJob();
  confirm.mockImplementationOnce(() => denied(409, 'JOB_CONFLICT'));
  read.mockImplementationOnce(() => Response.json({ ...stored, jobRev: 2, skills: [stored.skills[0]] }));
  change(category('GraphQL'), 'Required');
  fireEvent.click(confirmButton());
  await screen.findByText(/job changed in another tab/);
  expect(category('GraphQL')).toBeDisabled();
  fireEvent.click(button('Review latest job'));
  await screen.findByText('Latest confirmed job');
  fireEvent.click(button('Keep my draft'));
  expect(category('GraphQL')).toHaveValue('Required');
  expect(confirm).toHaveBeenCalledTimes(1);
  fireEvent.click(confirmButton());
  await screen.findByText('Requirements confirmed.');
  expect(JSON.parse(confirm.mock.calls[1][0].body).jobRev).toBe(2);
});

test('handles a lost response and a failed comparison without replaying the save', async () => {
  await openSavedJob();
  confirm.mockRejectedValueOnce(new TypeError('Network'));
  read.mockRejectedValueOnce(new TypeError('Network'));
  fireEvent.click(button('Remove GraphQL'));
  fireEvent.click(confirmButton());
  await screen.findByText(/couldn’t verify the save/);
  fireEvent.click(button('Review latest job'));
  await screen.findByText(/couldn’t load your confirmed job/);
  fireEvent.click(button('Review latest job'));
  await screen.findByText('Latest confirmed job');
  fireEvent.click(button('Use saved job'));
  expect(category('GraphQL')).toHaveValue('Preferred');
  expect(confirm).toHaveBeenCalledTimes(1);
  expect(confirmButton()).toBeDisabled();
});

test('refreshes an expired CSRF token only when the student confirms again', async () => {
  await openSavedJob();
  confirm.mockImplementationOnce(() => denied(403, 'INVALID_CSRF_TOKEN'));
  fireEvent.click(button('Remove GraphQL'));
  fireEvent.click(confirmButton());
  await screen.findByText(/Confirm again to refresh/);
  expect(confirm).toHaveBeenCalledTimes(1);
  expect(screen.queryByText('Internal details')).toBeNull();
  fireEvent.click(confirmButton());
  await screen.findByText('Requirements confirmed.');
  expect(csrf).toHaveBeenCalledTimes(2);
});

test('prevents a job save under a new identity and discards the previous review', async () => {
  await openSavedJob();
  change(category('React'), 'Preferred');
  identity.mockImplementation(() => Response.json({ studentId: 99 }));
  read.mockImplementation(() => Response.json(empty));
  fireEvent.click(confirmButton());
  expect(await description()).toHaveValue('');
  expect(screen.queryByLabelText('Category for React')).toBeNull();
  expect(confirm).not.toHaveBeenCalled();
});

test('does not render a malformed or ambiguous job as a confirmed review', async () => {
  const react = stored.skills[0];
  for (const skills of [[], [react, { ...react, name: 'React.js', start: null, end: null }],
    [{ ...react, importance: 'MAYBE' }], [{ ...react, end: 200 }], [{ ...react, end: null }]]) {
    read.mockImplementationOnce(() => Response.json({ ...stored, skills }));
  }
  open();
  for (let i = 0; i < 5; i++) {
    await screen.findByText(/couldn’t load your confirmed job/);
    expect(screen.queryByLabelText('Category for React')).toBeNull();
    fireEvent.click(button('Retry job'));
  }
  expect(await description()).toHaveValue('');
  expect(confirm).not.toHaveBeenCalled();
});

test('places focus on the result of a keyboard confirmation', async () => {
  await openSavedJob();
  change(category('GraphQL'), 'Required');
  confirmButton().focus();
  await userEvent.setup().keyboard('{Enter}');
  const message = await screen.findByText('Requirements confirmed.');
  expect(message.closest('[role="status"]')).toHaveFocus();
  expect(confirm).toHaveBeenCalledOnce();
});

const matchButton = () => button('Preview skill match');
const preview = () => screen.queryByRole('region', { name: 'Draft skill match' });

test('compares a new posting on demand and updates required coverage without another read', async () => {
  const user = await review();
  change(category('React'), 'Required');
  expect(screen.queryByText('Preview skill match')).toBeNull();
  change(category('SQL'), 'Required');
  change(missing(), 'JavaScript');
  fireEvent.click(button('Add'));
  change(category('JavaScript'), 'Required');
  expect(profile).not.toHaveBeenCalled();
  matchButton().focus();
  await user.keyboard('{Enter}');
  await screen.findByText('67%');
  expect(matchButton()).toHaveAttribute('aria-expanded', 'true');
  const result = within(preview());
  expect(result.getByText('2 of 3 required skills matched')).toBeVisible();
  expect(result.getByRole('list', { name: 'Missing from profile' })).toHaveTextContent('SQL');
  const matched = within(result.getByRole('list', { name: 'Matched requirements' }));
  expect(matched.getAllByRole('listitem').map((item) => item.textContent)).toEqual(['React', 'JavaScript']);
  expect(result.queryByText(/Before edits/)).toBeNull();
  change(category('SQL'), 'Preferred');
  expect(result.getByText('100%')).toBeVisible();
  expect(result.queryByText('SQL')).toBeNull();
  expect(result.queryByText('Missing from profile')).toBeNull();
  expect(profile).toHaveBeenCalledOnce();
  expect(profile.mock.calls[0][0]).toMatchObject({ method: 'GET' });
  expect(confirm).not.toHaveBeenCalled();
});

test('compares with the original job, then discards the draft without saving', async () => {
  await openSavedJob();
  expect(screen.queryByText('Preview skill match')).toBeNull();
  change(category('GraphQL'), 'Required');
  fireEvent.click(matchButton());
  await screen.findByText('50%');
  expect(within(preview()).getByText('Before edits · 1 of 1 (100%)')).toBeVisible();
  fireEvent.click(button('Discard edits'));
  expect(preview()).toBeNull();
  expect(category('GraphQL')).toHaveValue('Preferred');
  expect(confirmButton()).toBeDisabled();
  expect(confirm).not.toHaveBeenCalled();
  expect(csrf).not.toHaveBeenCalled();
});

test('clears a score for an unfinished edit, a preferred-only job and on explicit confirmation', async () => {
  await review();
  change(category('React'), 'Preferred');
  change(category('SQL'), 'Required');
  fireEvent.click(matchButton());
  await screen.findByText('0%');
  expect(within(preview()).getByText('0 of 1 required skill matched')).toBeVisible();
  change(missing(), 'Git');
  expect(preview()).toBeNull();
  change(missing(), '');
  change(category('SQL'), 'Preferred');
  expect(screen.queryByText('Preview skill match')).toBeNull();
  expect(confirmButton()).toBeEnabled();
  change(category('React'), 'Required');
  fireEvent.click(matchButton());
  await screen.findByText('100%');
  fireEvent.click(confirmButton());
  await screen.findByText('Requirements confirmed.');
  expect(preview()).toBeNull();
  expect(confirm).toHaveBeenCalledOnce();
});

test('keeps edits when preview fails and refreshes saved skills when the tab returns', async () => {
  await openSavedJob();
  profile.mockImplementationOnce(() => Response.json({ skills: 'private value' }));
  change(category('GraphQL'), 'Required');
  fireEvent.click(matchButton());
  await screen.findByText(/Couldn’t load your saved skills/);
  expect(screen.queryByText(/private value/)).toBeNull();
  expect(category('GraphQL')).toHaveValue('Required');
  expect(confirmButton()).toBeEnabled();
  fireEvent.click(button('Retry preview'));
  await screen.findByText('50%');
  profile.mockImplementationOnce(() => savedSkills('ReactJS', 'graphql'));
  fireEvent.focus(window);
  await screen.findByText('100%');
  expect(confirm).not.toHaveBeenCalled();
});

test('a late profile read cannot restore an old match after closing the preview', async () => {
  await openSavedJob();
  let finish;
  profile.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
  change(category('GraphQL'), 'Required');
  fireEvent.click(matchButton());
  expect(screen.getByText('Checking saved skills…')).toBeVisible();
  fireEvent.click(matchButton());
  expect(profile.mock.calls[0][0].signal.aborted).toBe(true);
  fireEvent.click(matchButton());
  await screen.findByText('50%');
  await act(async () => finish(savedSkills()));
  expect(within(preview()).getByText('50%')).toBeVisible();
  expect(confirm).not.toHaveBeenCalled();
});

test('does not show a different student’s skills if the account changes during preview', async () => {
  await openSavedJob();
  change(category('GraphQL'), 'Required');
  identity.mockImplementation(() => Response.json({ studentId: 99 }));
  read.mockImplementation(() => Response.json(empty));
  fireEvent.click(matchButton());
  expect(await description()).toHaveValue('');
  expect(preview()).toBeNull();
  expect(screen.queryByLabelText('Category for GraphQL')).toBeNull();
  expect(confirm).not.toHaveBeenCalled();
});

test('waits for a profile save in progress and then compares with the saved skills', async () => {
  let finish;
  const writing = vi.fn(() => new Promise((resolve) => { finish = resolve; }));
  profile.mockImplementation(({ method }) => method === 'PUT' ? writing() : savedSkills('React'));
  await openSavedJob();
  change(category('GraphQL'), 'Required');
  fireEvent.click(screen.getByRole('link', { name: /^My profile/ }));
  change(await screen.findByRole('textbox', { name: 'Skill name' }), 'GraphQL');
  fireEvent.click(button('Save profile'));
  await waitFor(() => expect(writing).toHaveBeenCalledOnce());
  fireEvent.click(screen.getByRole('link', { name: /^Target job/ }));
  fireEvent.click(matchButton());
  expect(screen.getByText(/Waiting for your profile save/)).toBeVisible();
  expect(profile).toHaveBeenCalledTimes(2);
  profile.mockImplementation(() => savedSkills('React', 'GraphQL'));
  await act(async () => finish(savedSkills('React', 'GraphQL')));
  await screen.findByText('100%');
  expect(profile).toHaveBeenCalledTimes(3);
  expect(confirm).not.toHaveBeenCalled();
});
