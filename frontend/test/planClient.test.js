// @vitest-environment node
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { createApiClient } from '../src/api/client.js';
import { plan, day, rest, goal, proposal, previewId, receipt } from './planExample.js';

let client, fetcher;
const reply = (data, status = 200) => fetcher.mockResolvedValueOnce(Response.json(data, { status }));
const owner = { studentId: 17 };
const token = { headerName: 'X-CSRF-TOKEN', token: 'plan-test' };

beforeEach(() => {
  client = createApiClient();
  fetcher = vi.fn();
  vi.stubGlobal('fetch', fetcher);
});
afterEach(() => vi.unstubAllGlobals());

test('sends the editable goal, then only the preview ID for approval', async () => {
  reply(owner);
  await client.getSession();
  reply(token);
  reply(owner);
  reply({ ...proposal, plan: { ...proposal.plan, planRev: 0 } });
  reply(owner);
  const preview = await client.previewPlan({ goal: { ...goal, studentId: 23 }, deferred: [], days: [day] }, 17);
  expect(fetcher.mock.calls[3][0]).toBe('/api/me/plan/preview');
  expect(JSON.parse(fetcher.mock.calls[3][1].body)).toEqual({ goal, deferred: [] });
  reply(owner);
  reply({ plan }, 201);
  reply(owner);
  expect(await client.approvePlan(preview, 17)).toEqual(plan);
  expect(fetcher.mock.calls[6]).toMatchObject(['/api/me/plan', {
    method: 'PUT', body: JSON.stringify({ previewId }), headers: { 'X-CSRF-TOKEN': 'plan-test' },
  }]);
});

test('checks ownership on both sides of a completion and sends an empty JSON object', async () => {
  reply(token);
  reply(owner);
  reply(receipt);
  reply({ studentId: 18 });
  await expect(client.completeTask('http-rest', 17)).rejects.toMatchObject({ code: 'SESSION_CHANGED' });
  expect(fetcher.mock.calls[2]).toMatchObject(['/api/me/plan/tasks/http-rest/completion', { method: 'PUT', body: '{}' }]);
});

test('a switched account prevents the proposed goal from being sent', async () => {
  reply(token);
  reply({ studentId: 21 });
  await expect(client.previewPlan({ goal, deferred: [] }, 17)).rejects.toMatchObject({ code: 'SESSION_CHANGED' });
  expect(fetcher).toHaveBeenCalledTimes(2);
});

test('rejects invalid task paths, preview IDs and missing owners before requesting a token', async () => {
  await expect(client.completeTask('../goal', 17)).rejects.toMatchObject({ code: 'INVALID_REQUEST' });
  await expect(client.approvePlan({ previewId: 'oops' }, 17)).rejects.toMatchObject({ code: 'INVALID_REQUEST' });
  await expect(client.completeTask(rest.taskId)).rejects.toMatchObject({ code: 'SESSION_CHANGED' });
  expect(fetcher).not.toHaveBeenCalled();
});

test('rejects mismatched receipts', async () => {
  reply(token);
  reply(owner);
  reply({ ...receipt, taskId: 'other' });
  reply(owner);
  await expect(client.completeTask(rest.taskId, 17)).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
});

test.each([
  ['duplicate tasks', { days: [{ ...day, tasks: [rest, rest] }] }],
  ['bad progress', { progress: { completedCount: 0, totalCount: 2, percent: 5 } }],
  ['wrong total time', { days: [{ ...day, scheduledMinutes: 60 }] }],
  ['preview as saved', { approvedAt: null }],
  ['missing date', { days: [] }],
  ['malformed gaps', { gapsWithoutExercises: [{}] }],
])('rejects a plan with %s', async (_, invalid) => {
  reply({ plan: { ...plan, ...invalid } });
  await expect(client.getPlan(undefined, 17)).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
});

test('rejects an inconsistent preview before confirmation', async () => {
  reply(token);
  reply(owner);
  reply({ ...proposal, deferred: [rest.taskId] });
  reply(owner);
  await expect(client.previewPlan({ goal, deferred: [] }, 17)).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
});

test('only recognises catalogue failures with the documented status and never copies raw diagnostics', async () => {
  const body = { code: 'CATALOGUE_UNAVAILABLE', blockedExercises: ['Write a query'], message: 'Stack trace' };
  reply(body, 500);
  await expect(client.getPlan()).rejects.toMatchObject({ code: 'HTTP_ERROR', message: 'HTTP_ERROR' });
  reply(body, 503);
  await expect(client.getPlan()).rejects.toMatchObject({
    code: body.code, status: 503, blockedExercises: body.blockedExercises, message: body.code,
  });
});

test('accepts only a valid failure reference on a failed preview', async () => {
  const payload = { code: 'PREVIEW_FAILED', reference: 'PRV-b7c612340def', message: 'Private detail' };
  const fromPreview = (body, status) => {
    reply(owner);
    reply(body, status);
    return client.previewPlan({ goal, deferred: [] }, 17);
  };
  reply(owner);
  await client.getSession();
  reply(token);
  await expect(fromPreview(payload, 500)).rejects.toMatchObject({
    status: 500, code: 'PREVIEW_FAILED', reference: payload.reference, message: 'PREVIEW_FAILED',
  });
  for (const reference of ['PRV-b7c612340def\nprivate', 'private', [payload.reference], null]) {
    await expect(fromPreview({ ...payload, reference }, 500)).rejects.toMatchObject({ code: 'HTTP_ERROR' });
  }
  await expect(fromPreview(payload, 503)).rejects.toMatchObject({ code: 'HTTP_ERROR' });
  reply(payload, 500);
  await expect(client.getPlan()).rejects.toMatchObject({ code: 'HTTP_ERROR' });
});

test.each([
  ['a missing date', (week) => week.days.pop()],
  ['a repeated date', (week) => { week.days[2].date = week.days[1].date; }],
  ['negative minutes', (week) => week.days[3].exercises.push({ title: 'Review SQL', minutes: -15 })],
  ['a malformed title', (week) => week.days[3].exercises.push({ title: {}, minutes: 15 })],
  ['inconsistent streaks', (week) => { week.currentStreak = 2; }],
])('keeps the approved plan when activity contains %s', async (_, change) => {
  const dates = ['2099-03-28', '2099-03-29', '2099-03-30', '2099-03-31', '2099-04-01', '2099-04-02', '2099-04-03'];
  const activity = { currentStreak: 0, longestStreak: 0, days: dates.map((date) => ({ date, exercises: [] })) };
  change(activity);
  reply({ plan: { ...plan, activity } });
  reply(owner);
  expect(await client.getPlan(undefined, 17)).toEqual({ ...plan, activity: null });
});
