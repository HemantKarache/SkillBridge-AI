// Expose only documented codes and validated details. Never forward raw error messages.
const errors = {
  400: ['INVALID_REQUEST', 'INVALID_EMAIL', 'INVALID_PASSWORD', 'INVALID_REVISION',
    'INVALID_EDUCATION', 'INVALID_SKILLS', 'INVALID_GOAL', 'INVALID_DESCRIPTION',
    'INVALID_REQUIREMENTS', 'CONFLICTING_IMPORTANCE', 'INVALID_DEFERRAL'],
  401: ['INVALID_CREDENTIALS', 'AUTHENTICATION_REQUIRED'],
  403: ['INVALID_CSRF_TOKEN'],
  404: ['NOT_FOUND', 'ACCOUNT_NOT_FOUND', 'PROFILE_NOT_FOUND', 'TASK_NOT_FOUND'],
  409: ['REGISTRATION_CONFLICT', 'ALREADY_SIGNED_IN', 'PROFILE_CONFLICT', 'GOAL_CONFLICT', 'JOB_CONFLICT',
    'PLAN_PREVIEW_REQUIRED', 'GOAL_REQUIRED', 'JOB_REVIEW_REQUIRED', 'PLAN_CONFLICT'],
  503: ['AUTHENTICATION_UNAVAILABLE', 'CATALOGUE_UNAVAILABLE'],
};
const goalFields = ['targetRole', 'deadline', 'dailyMinutes', 'timeZone'];

export class ApiError extends Error {
  constructor(code, status = 0, fields = []) {
    super(code);
    this.name = 'ApiError';
    this.code = code;
    this.status = status;
    this.fields = fields;
  }
}

function rejection(path, status, data) {
  if (path === 'me/plan/preview' && status === 500 && data?.code === 'PREVIEW_FAILED'
      && typeof data.reference === 'string' && /^PRV-[0-9a-f]{12}$/.test(data.reference)) {
    const error = new ApiError('PREVIEW_FAILED', status);
    error.reference = data.reference;
    return error;
  }
  const code = errors[status]?.includes(data?.code) ? data.code : 'HTTP_ERROR';
  const fields = code === 'INVALID_GOAL' && Array.isArray(data.fields)
    ? goalFields.filter((field) => data.fields.includes(field))
    : [];
  const error = new ApiError(code, status, fields);
  if (code === 'CATALOGUE_UNAVAILABLE' && Array.isArray(data.blockedExercises)
      && data.blockedExercises.every((title) => typeof title === 'string' && title.trim() && title.length <= 1000)) {
    error.blockedExercises = data.blockedExercises;
  }
  return error;
}

// Bound the entire exchange, including the time spent reading a response body.
export async function request(path, { method = 'GET', body, token, signal, expected = 200 } = {}) {
  const headers = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (token) headers['X-CSRF-TOKEN'] = token;

  const timeout = AbortSignal.timeout(15_000);
  const active = signal ? AbortSignal.any([signal, timeout]) : timeout;
  try {
    const response = await fetch('/api/' + path, {
      method, headers, body, signal: active,
      credentials: 'same-origin', mode: 'same-origin', redirect: 'error', cache: 'no-store',
    });
    const { status } = response;
    if (status === 204 && expected === 204) return;
    const type = response.headers.get('content-type')?.split(';')[0].trim().toLowerCase();
    let data;
    if (type === 'application/json') {
      try {
        data = await response.json();
      } catch (error) {
        if (!(error instanceof SyntaxError)) throw error;
      }
    }
    if (!response.ok) throw rejection(path, status, data);
    if (status !== expected || !data || typeof data !== 'object' || Array.isArray(data)) {
      throw new ApiError('INVALID_RESPONSE', status);
    }
    return data;
  } catch (error) {
    if (error instanceof ApiError) throw error;
    if (active.aborted) throw new ApiError(timeout.aborted ? 'TIMEOUT' : 'CANCELLED');
    throw new ApiError('NETWORK_ERROR');
  }
}
