export const emptyGoal = { goalRev: 0, targetRole: null, deadline: null, dailyMinutes: null, timeZone: null };
export const noJob = {
  matchedRequired: [], missingRequired: [], preferred: [],
  matchedCount: 0, requiredCount: 0, coveragePercent: null,
};

// Editor and session tests can visit Home without relying on failed requests.
export function emptyOverview(path) {
  if (path === '/api/me/plan') return Response.json({ plan: null });
  if (path === '/api/me/skill-gap') return Response.json(noJob);
  if (path === '/api/me/goal') return Response.json(emptyGoal);
  throw new Error('Unexpected request');
}
