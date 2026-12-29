// @vitest-environment node
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { createApiClient } from '../src/api/client.js';
import { ApiError } from '../src/api/http.js';

const credentials = { email: 'sample@example.test', password: '  example only  ' };
const student = { studentId: 42 };
const profile = { education: null, skills: ['Java'], profileRev: 2, skillRev: 1 };
const goal = {
  targetRole: 'Developer', deadline: '2030-06-30', dailyMinutes: 90,
  timeZone: 'Asia/Kolkata', goalRev: 1,
};
const token = (value = 'first') => ({ headerName: 'X-CSRF-TOKEN', token: value });
let api;
let send;

beforeEach(() => {
  api = createApiClient();
  send = vi.fn();
  vi.stubGlobal('fetch', send);
});

afterEach(() => vi.unstubAllGlobals());

function reply(body, status = 200) {
  send.mockResolvedValueOnce(Response.json(body, { status }));
}

test('reads without a CSRF round trip or client-supplied identity', async () => {
  reply(student);
  reply(profile);
  reply(goal);
  expect(await api.getSession()).toEqual(student);
  expect(await api.getProfile()).toEqual(profile);
  expect(await api.getGoal()).toEqual(goal);
  expect(send.mock.calls.map(([url]) => url)).toEqual(['/api/session', '/api/me/profile', '/api/me/goal']);
  for (const [, options] of send.mock.calls) {
    expect(options).toMatchObject({
      method: 'GET', credentials: 'same-origin', mode: 'same-origin',
      cache: 'no-store', redirect: 'error', body: undefined,
    });
    expect(options.headers).toEqual({ Accept: 'application/json' });
  }
});

test('registration sends the unchanged password only in JSON after getting a token', async () => {
  reply(token());
  reply(student, 201);
  expect(await api.register({ ...credentials, studentId: 99 })).toEqual(student);
  expect(send.mock.calls[0][0]).toBe('/api/csrf');
  expect(send.mock.calls[0][1].headers).toEqual({ Accept: 'application/json' });
  expect(send).toHaveBeenNthCalledWith(2, '/api/accounts', expect.objectContaining({
    method: 'POST', credentials: 'same-origin', cache: 'no-store', redirect: 'error',
    headers: { Accept: 'application/json', 'Content-Type': 'application/json', 'X-CSRF-TOKEN': 'first' },
    body: JSON.stringify(credentials),
  }));
});

test('concurrent preparation and edits share a single token request', async () => {
  reply(token());
  reply(profile);
  reply(goal);
  const prepared = api.prepare();
  const saved = api.saveProfile({ ...profile, studentId: 8 });
  const changed = api.saveGoal({ ...goal, studentId: 8 });
  expect(send).toHaveBeenCalledTimes(1);
  await expect(prepared).resolves.toBeUndefined();
  expect(await saved).toEqual(profile);
  expect(await changed).toEqual(goal);
  const [, [profileUrl, a], [goalUrl, b]] = send.mock.calls;
  expect([profileUrl, goalUrl]).toEqual(['/api/me/profile', '/api/me/goal']);
  for (const options of [a, b]) {
    expect(options.method).toBe('PUT');
    expect(options.headers['X-CSRF-TOKEN']).toBe('first');
  }
  expect(JSON.parse(a.body)).toEqual({ education: null, skills: ['Java'], profileRev: 2 });
  expect(JSON.parse(b.body)).toEqual(goal);
});

test('withholds a goal when the account changed during the read', async () => {
  reply(goal);
  reply({ studentId: 84 });
  await expect(api.getGoal(undefined, student.studentId)).rejects.toMatchObject({ code: 'SESSION_CHANGED' });
});

test('rejects an empty creation response and a revision older than the submitted goal', async () => {
  reply(token());
  reply({ targetRole: null, deadline: null, dailyMinutes: null, timeZone: null, goalRev: 0 }, 201);
  await expect(api.saveGoal({ ...goal, goalRev: 0 })).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
  reply(goal);
  await expect(api.saveGoal({ ...goal, goalRev: 2 })).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
});

test('accepts the empty goal at revision zero and the 201 response on creation', async () => {
  const empty = { targetRole: null, deadline: null, dailyMinutes: null, timeZone: null, goalRev: 0 };
  reply(empty);
  reply(token());
  reply(goal, 201);
  expect(await api.getGoal()).toEqual(empty);
  expect(await api.saveGoal({ ...goal, goalRev: 0 })).toEqual(goal);
});

test('refreshes after login and logout, including a bodyless DELETE and 204', async () => {
  reply(token('initial'));
  reply(student);
  reply(token('signed-in'));
  send.mockResolvedValueOnce(new Response(null, { status: 204 }));
  reply(token('signed-out'));
  reply(student, 201);
  expect(await api.signIn(credentials)).toEqual(student);
  expect(await api.signOut()).toBeUndefined();
  expect(send).toHaveBeenCalledTimes(5);
  await api.register(credentials);
  expect(send.mock.calls.map(([url, options]) =>
    [url, options.method, options.headers['X-CSRF-TOKEN']])).toEqual([
    ['/api/csrf', 'GET', undefined],
    ['/api/session', 'POST', 'initial'],
    ['/api/csrf', 'GET', undefined],
    ['/api/session', 'DELETE', 'signed-in'],
    ['/api/csrf', 'GET', undefined],
    ['/api/accounts', 'POST', 'signed-out'],
  ]);
  const logout = send.mock.calls[3][1];
  expect(logout.body).toBeUndefined();
  expect(logout.headers['Content-Type']).toBeUndefined();
});

test('replaces a cached CSRF token after another tab switches students', async () => {
  reply(token('initial'));
  reply(student);
  reply(token('old-student'));
  reply({ studentId: 84 });
  reply(token('new-student'));
  send.mockResolvedValueOnce(new Response(null, { status: 204 }));
  reply(token('guest'));
  await api.signIn(credentials);
  expect(await api.getSession()).toEqual({ studentId: 84 });
  await api.signOut();
  expect(send.mock.calls[5][1].headers['X-CSRF-TOKEN']).toBe('new-student');
});

test('keeps a confirmed login when refreshing fails and can prepare again', async () => {
  reply(token());
  reply(student);
  send.mockRejectedValueOnce(new TypeError('offline'));
  reply(token('recovered'));
  expect(await api.signIn(credentials)).toEqual(student);
  await vi.waitFor(async () => {
    await api.prepare();
    expect(send).toHaveBeenCalledTimes(4);
  });
});

test('does not queue an edit across a session change', async () => {
  reply(token());
  reply(student);
  reply(token('after'));
  const signingIn = api.signIn(credentials);
  await expect(api.saveProfile(profile)).rejects.toMatchObject({ code: 'SESSION_BUSY' });
  await signingIn;
  expect(send.mock.calls.some(([, options]) => options.method === 'PUT')).toBe(false);
});

test('blocks logout during an outstanding save', async () => {
  reply(token());
  reply(goal);
  const saving = api.saveGoal(goal);
  await expect(api.signOut()).rejects.toMatchObject({ code: 'SESSION_BUSY' });
  await saving;
  expect(send).toHaveBeenCalledTimes(2);
});

test.each([
  ['missing token', { headerName: 'X-CSRF-TOKEN' }],
  ['unexpected header', { ...token(), headerName: 'Authorization' }],
  ['line break', token('one\ntwo')],
  ['blank token', token(' ')],
])('stops before sending credentials on %s', async (_, invalid) => {
  reply(invalid);
  await expect(api.register(credentials)).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
  expect(send).toHaveBeenCalledTimes(1);
  reply(token());
  await api.prepare();
  expect(send.mock.calls[1][0]).toBe('/api/csrf');
});

test('rejects a stale token without replay and obtains a new one on explicit resubmission', async () => {
  reply(token());
  reply({ code: 'INVALID_CSRF_TOKEN' }, 403);
  await expect(api.saveGoal(goal)).rejects.toMatchObject({ status: 403, code: 'INVALID_CSRF_TOKEN' });
  expect(send).toHaveBeenCalledTimes(2);
  reply(token('new'));
  reply(goal);
  await api.saveGoal(goal);
  expect(send.mock.calls[3][1].headers['X-CSRF-TOKEN']).toBe('new');
});

test('discards the cached token on session expiry', async () => {
  reply(token());
  reply({ code: 'AUTHENTICATION_REQUIRED' }, 401);
  reply(token('replacement'));
  await api.prepare();
  await expect(api.getSession()).rejects.toMatchObject({ code: 'AUTHENTICATION_REQUIRED', status: 401 });
  await api.prepare();
  expect(send.mock.calls[2][0]).toBe('/api/csrf');
});

test('keeps revision conflicts separate from authentication errors', async () => {
  reply(token());
  reply({ code: 'PROFILE_CONFLICT' }, 409);
  await expect(api.saveProfile(profile)).rejects.toMatchObject({ code: 'PROFILE_CONFLICT', status: 409 });
  expect(send).toHaveBeenCalledTimes(2);
});

test('returns only documented goal fields and never echoes submitted values', async () => {
  reply(token());
  reply({ code: 'INVALID_GOAL', fields: ['deadline', 'private', 'deadline'], detail: 'private' }, 400);
  const error = await api.saveGoal(goal).catch((failure) => failure);
  expect(error).toBeInstanceOf(ApiError);
  expect(error).toMatchObject({ fields: ['deadline'], code: 'INVALID_GOAL', status: 400 });
  expect(JSON.stringify(error)).not.toContain('private');
});

test('discards raw server messages and unexpected error codes', async () => {
  reply({ code: 'secret', message: 'private' }, 500);
  await expect(api.getSession()).rejects.toMatchObject({ code: 'HTTP_ERROR', status: 500, fields: [] });
  send.mockResolvedValueOnce(new Response('<b>private</b>', { status: 502 }));
  await expect(api.health()).rejects.toMatchObject({ code: 'HTTP_ERROR', status: 502 });
});

test.each([
  ['the SPA fallback', () => new Response('<html></html>')],
  ['malformed JSON', () => new Response('{', { headers: { 'Content-Type': 'application/json' } })],
  ['an empty body', () => new Response(null, { status: 204 })],
  ['an invalid ID', () => Response.json({ studentId: true })],
])('treats %s as an invalid session response', async (_, makeResponse) => {
  send.mockResolvedValueOnce(makeResponse());
  await expect(api.getSession()).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
});

test('does not retry a save when the response is lost', async () => {
  reply(token());
  send.mockRejectedValueOnce(new TypeError('connection lost'));
  await expect(api.saveProfile(profile)).rejects.toMatchObject({ code: 'NETWORK_ERROR', status: 0 });
  expect(send).toHaveBeenCalledTimes(2);
});

test('distinguishes cancellation from a timeout', async () => {
  send.mockImplementation((_, { signal }) => Promise.reject(signal.reason));
  await expect(api.getSession(AbortSignal.abort())).rejects.toMatchObject({ code: 'CANCELLED' });
  vi.spyOn(AbortSignal, 'timeout').mockReturnValue(AbortSignal.abort());
  await expect(api.health()).rejects.toMatchObject({ code: 'TIMEOUT' });
});

test('posts just the original description after checking the session and token', async () => {
  const description = '  Java\r\n';
  const match = { name: 'Java', start: 2, end: 6 };
  reply(token());
  reply(student);
  reply({ skills: [{ ...match, category: 'Required' }] });
  expect(await api.suggestSkills(description, 42)).toEqual([match]);
  expect(send.mock.calls.map(([url]) => url)).toEqual(['/api/csrf', '/api/session', '/api/me/job/suggestions']);
  expect(send.mock.calls[2][1]).toMatchObject({
    method: 'POST', headers: { 'X-CSRF-TOKEN': 'first' }, body: JSON.stringify({ description }),
  });
});

test('rejects duplicate names, invalid ranges and overlapping job highlights', async () => {
  reply(token());
  const java = { name: 'Java', start: 0, end: 4 };
  for (const skills of [null, [null], [{ ...java, name: '' }], [{ ...java, end: 9 }],
    [{ ...java, start: -1 }], [{ ...java, end: 0 }], [{ ...java, start: 0.5 }],
    [java, { ...java, start: 5, end: 8 }], [java, { name: 'SQL', start: 3, end: 8 }]]) {
    reply(student);
    reply({ skills });
    await expect(api.suggestSkills('Java SQL', 42)).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
  }
});

test('withholds a job description after an account switch', async () => {
  await expect(api.suggestSkills('Private job')).rejects.toMatchObject({ code: 'SESSION_CHANGED' });
  expect(send).not.toHaveBeenCalled();
  reply(token());
  reply({ studentId: 99 });
  await expect(api.suggestSkills('Private job', 42)).rejects.toMatchObject({ code: 'SESSION_CHANGED' });
  expect(send).toHaveBeenCalledTimes(2);
});

test('cancelling while fetching a token prevents a later job submission', async () => {
  const controller = new AbortController();
  reply(token());
  const result = api.suggestSkills('Private job', 42, controller.signal);
  controller.abort();
  await expect(result).rejects.toMatchObject({ code: 'CANCELLED' });
  expect(send).toHaveBeenCalledTimes(1);
});

const comparison = {
  matchedRequired: ['React'], missingRequired: ['Java'], preferred: ['Git'],
  matchedCount: 1, requiredCount: 2, coveragePercent: 50,
};

test('reads the skill comparison without a body or CSRF request and verifies ownership', async () => {
  reply({ ...comparison, description: 'unneeded' });
  reply(student);
  expect(await api.getSkillGap(undefined, 42)).toEqual(comparison);
  expect(send.mock.calls.map(([path]) => path)).toEqual(['/api/me/skill-gap', '/api/session']);
  expect(send.mock.calls[0][1]).toMatchObject({ method: 'GET', cache: 'no-store', body: undefined });
});

test('rejects inconsistent coverage, invalid groups and duplicate canonical skills', async () => {
  for (const change of [
    { matchedRequired: null }, { preferred: [2] }, { missingRequired: [''] }, { preferred: ['React.js'] },
    { preferred: ['Git', 'GIT'] }, { matchedCount: true }, { requiredCount: 3 }, { coveragePercent: 51 },
    { preferred: ['x'.repeat(161)] }, { preferred: Array.from({ length: 99 }, (_, i) => 'Skill ' + i) },
    { missingRequired: [], matchedRequired: [], matchedCount: 0, requiredCount: 0, coveragePercent: 0 },
  ]) {
    reply({ ...comparison, ...change });
    await expect(api.getSkillGap()).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
  }
});
