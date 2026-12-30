import { isCalendarDate } from '../calendar.js';
import { skillKey } from '../features/profile/profileRules.js';
import { currentPlan, previewKey, proposal, receipt, taskKey } from './plan.js';
import { ApiError, request } from './http.js';

function checked(data, valid) {
  if (!valid) throw new ApiError('INVALID_RESPONSE');
  return data;
}

function student(data) {
  const { studentId } = data;
  return checked({ studentId }, Number.isSafeInteger(studentId) && studentId > 0);
}

function revision(value) {
  return Number.isSafeInteger(value) && value >= 0;
}

function profile({ education, skills, profileRev, skillRev }) {
  return checked({ education, skills, profileRev, skillRev },
    (education === null || typeof education === 'string') &&
    Array.isArray(skills) && skills.every((skill) => typeof skill === 'string') &&
    revision(profileRev) && revision(skillRev));
}

function goal({ targetRole, deadline, dailyMinutes, timeZone, goalRev }) {
  const fields = [targetRole, deadline, dailyMinutes, timeZone];
  const valid = goalRev === 0
    ? fields.every((value) => value === null)
    : revision(goalRev) && [targetRole, deadline, timeZone].every((value) => typeof value === 'string')
      && targetRole.trim().length > 0 && [...targetRole].length <= 160
      && timeZone.length > 0 && timeZone.length <= 64 && isCalendarDate(deadline)
      && Number.isInteger(dailyMinutes) && dailyMinutes >= 1 && dailyMinutes <= 1440;
  return checked({ targetRole, deadline, dailyMinutes, timeZone, goalRev }, valid);
}

// Offsets point into the exact text submitted. Reject invalid ranges before rendering.
function suggestions({ skills }, text) {
  checked(skills, Array.isArray(skills) && skills.length <= 100);
  let previousEnd = 0;
  const names = new Set();
  return skills.map((item) => {
    const { name, start, end } = item ?? {};
    const valid = typeof name === 'string' && name === name.trim() && name.length > 0
      && name.length <= 160 && !names.has(name)
      && Number.isInteger(start) && Number.isInteger(end)
      && start >= previousEnd && start < end && end <= text.length;
    names.add(name);
    previousEnd = end;
    return checked({ name, start, end }, valid);
  });
}

function confirmedJob({ description, skills, jobRev }) {
  const empty = jobRev === 0;
  checked(jobRev, revision(jobRev) && Array.isArray(skills) && (empty
    ? description === null && skills.length === 0
    : typeof description === 'string' && description.trim() && [...description].length <= 20_000
      && skills.length > 0 && skills.length <= 100));
  const keys = new Set();
  let cursor = 0;
  const reviewed = skills.map((item) => {
    const { name, importance, start, end } = item ?? {};
    const category = importance === 'REQUIRED' ? 'Required' : importance === 'PREFERRED' ? 'Preferred' : null;
    checked(name, category && typeof name === 'string' && name.trim() && [...name].length <= 160
      && !keys.has(skillKey(name)));
    keys.add(skillKey(name));
    if (start === null && end === null) return { name, category };
    checked(start, Number.isInteger(start) && Number.isInteger(end)
      && cursor <= start && start < end && end <= description.length);
    cursor = end;
    return { name, category, start, end };
  });
  return { description, skills: reviewed, jobRev };
}

function skillGap({ matchedRequired, missingRequired, preferred, matchedCount, requiredCount, coveragePercent }) {
  const groups = [matchedRequired, missingRequired, preferred];
  checked(groups, groups.every((group) => Array.isArray(group) && group.length <= 100));
  const names = [...matchedRequired, ...missingRequired, ...preferred];
  checked(names, names.length <= 100 && names.every((name) =>
    typeof name === 'string' && name.length > 0 && name.trim() === name && [...name].length <= 160
    && !/[\p{Cc}\p{Cs}]/u.test(name)) && new Set(names.map(skillKey)).size === names.length);
  return checked({ matchedRequired, missingRequired, preferred, matchedCount, requiredCount, coveragePercent },
    matchedCount === matchedRequired.length && requiredCount === matchedCount + missingRequired.length
    && coveragePercent === (requiredCount ? Math.round(100 * matchedCount / requiredCount) : null));
}

async function loadToken() {
  const { headerName, token } = await request('csrf');
  // The backend uses a single header. Never turn arbitrary server data into header names.
  if (headerName !== 'X-CSRF-TOKEN' || typeof token !== 'string' || !/^[!-~]+$/.test(token)) {
    throw new ApiError('INVALID_RESPONSE');
  }
  return token;
}

export function createApiClient() {
  // Share both the pending GET and its result. Never expose the token to a component.
  let csrf;
  let sessionStudentId;
  let writes = 0;
  let changingSession = false;

  function tokenForSession() {
    if (!csrf) {
      const pending = loadToken().catch((error) => {
        if (csrf === pending) csrf = undefined;
        throw error;
      });
      csrf = pending;
    }
    return csrf;
  }

  async function prepare() {
    await tokenForSession();
  }

  async function read(path, signal) {
    const current = csrf;
    try {
      return await request(path, { signal });
    } catch (error) {
      if (error.status === 401 && csrf === current && !signal?.aborted) {
        csrf = undefined;
        sessionStudentId = undefined;
      }
      throw error;
    }
  }

  async function getSession(signal) {
    const current = csrf;
    const session = student(await read('session', signal));
    // A different tab can replace the browser's session between requests.
    if (!signal?.aborted && !changingSession && current === csrf) {
      if (sessionStudentId !== session.studentId) csrf = undefined;
      sessionStudentId = session.studentId;
    }
    return session;
  }

  async function checkOwner(owner, signal) {
    const { studentId } = await getSession(signal);
    if (studentId !== owner) throw new ApiError('SESSION_CHANGED');
  }

  async function readOwned(path, validate, signal, owner) {
    const result = validate(await read(path, signal));
    if (owner !== undefined) await checkOwner(owner, signal);
    return result;
  }

  async function write(method, path, payload, expected = 200, owner, signal) {
    const transition = path === 'session';
    // Never queue an edit to be sent later under a different account.
    if (changingSession || (transition && writes > 0)) throw new ApiError('SESSION_BUSY');
    const body = JSON.stringify(payload);
    writes++;
    if (transition) changingSession = true;
    const current = tokenForSession();
    try {
      const token = await current;
      // Verify the browser identity after obtaining the token. A tab switch
      // must never send a previous student's draft with a new student's token.
      if (signal?.aborted) throw new ApiError('CANCELLED');
      if (owner !== undefined) await checkOwner(owner, signal);
      if (signal?.aborted) throw new ApiError('CANCELLED');
      const data = await request(path, { method, token, body, expected, signal });
      if (transition) {
        const session = method === 'POST' ? student(data) : undefined;
        sessionStudentId = session?.studentId;
        csrf = undefined;
        // The session change already succeeded. A failed refresh must not undo that
        // result. The next explicit write can try to obtain a token again.
        void prepare().catch(() => {});
        return session;
      }
      return data;
    } catch (error) {
      if (csrf === current && (transition || error.status === 401 || error.status === 403)) {
        csrf = undefined;
      }
      throw error;
    } finally {
      writes--;
      if (transition) changingSession = false;
    }
  }

  async function planWrite(method, path, payload, owner, expected, signal) {
    if (!Number.isSafeInteger(owner) || owner < 1) throw new ApiError('SESSION_CHANGED');
    const data = await write(method, path, payload, expected, owner, signal);
    await checkOwner(owner, signal);
    return data;
  }

  return {
    prepare,
    async health(signal) {
      const data = await read('health', signal);
      return checked(data, data.application === 'SkillBridge AI' && data.status === 'UP');
    },
    register: ({ email, password }) => write('POST', 'accounts', { email, password }, 201).then(student),
    signIn: ({ email, password }) => write('POST', 'session', { email, password }),
    signOut: () => write('DELETE', 'session', undefined, 204),
    getSession,
    getProfile: (signal, owner) => readOwned('me/profile', profile, signal, owner),
    saveProfile: ({ education, skills, profileRev }, owner) =>
      write('PUT', 'me/profile', { education, skills, profileRev }, 200, owner).then(profile),
    getSkillGap: (signal, owner) => readOwned('me/skill-gap', skillGap, signal, owner),
    getJob: (signal, owner) => readOwned('me/job', confirmedJob, signal, owner),
    async confirmJob({ description, skills, jobRev }, owner) {
      if (!Number.isSafeInteger(owner) || owner < 1) throw new ApiError('SESSION_CHANGED');
      const payload = {
        description, jobRev,
        skills: skills.map(({ name, category }) => ({ name, importance: category.toUpperCase() })),
      };
      const result = confirmedJob(await write('PUT', 'me/job', payload, jobRev === 0 ? 201 : 200, owner));
      return checked(result, result.jobRev > 0 && (result.jobRev === jobRev || result.jobRev === jobRev + 1));
    },
    async suggestSkills(description, owner, signal) {
      if (!Number.isSafeInteger(owner) || owner < 1) throw new ApiError('SESSION_CHANGED');
      const data = await write('POST', 'me/job/suggestions', { description }, 200, owner, signal);
      return suggestions(data, description);
    },
    getPlan: (signal, owner) => readOwned('me/plan', (data) => currentPlan(data, goal), signal, owner),
    async previewPlan({ goal: settings, deferred }, owner, signal) {
      const { targetRole, deadline, dailyMinutes, timeZone, goalRev } = settings;
      const payload = { goal: { targetRole, deadline, dailyMinutes, timeZone, goalRev }, deferred };
      const data = await planWrite('POST', 'me/plan/preview', payload, owner, 200, signal);
      return proposal(data, goal);
    },
    async approvePlan({ previewId, plan }, owner) {
      if (!previewKey(previewId)) throw new ApiError('INVALID_REQUEST');
      const data = await planWrite('PUT', 'me/plan', { previewId }, owner, plan.planRev ? 200 : 201);
      const saved = currentPlan(data, goal);
      return checked(saved, saved && saved.planRev === plan.planRev + 1);
    },
    async completeTask(id, owner) {
      if (!taskKey(id)) throw new ApiError('INVALID_REQUEST');
      const data = await planWrite('PUT', 'me/plan/tasks/' + id + '/completion', {}, owner, 200);
      return receipt(data, id);
    },
    getGoal: (signal, owner) => readOwned('me/goal', goal, signal, owner),
    async saveGoal({ targetRole, deadline, dailyMinutes, timeZone, goalRev }, owner) {
      const payload = { targetRole, deadline, dailyMinutes, timeZone, goalRev };
      const data = await write('PUT', 'me/goal', payload, goalRev === 0 ? 201 : 200, owner);
      const result = goal(data);
      return checked(result, result.goalRev > 0 && result.goalRev >= goalRev);
    },
  };
}
