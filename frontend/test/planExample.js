export const goal = { targetRole: 'App developer', dailyMinutes: 120, timeZone: 'Asia/Kolkata', deadline: '2099-04-05', goalRev: 1 };
export const date = '2099-04-03';
export const at = '2099-04-03T01:00:00Z';
export const previewId = '5029287e-d076-46c3-8273-7b411af5e992';
export const rest = {
  taskId: 'http-rest', skill: 'REST APIs', title: 'Review HTTP and REST', minutes: 60, prerequisites: [],
  whySelected: 'Practise requests first.', completionCheck: 'Write a GET request.',
};
export const endpoint = {
  ...rest, taskId: 'spring-skills', skill: 'Spring Boot', title: 'Build an endpoint', prerequisites: [rest.taskId],
};
export const day = { date, availableMinutes: 120, scheduledMinutes: 120, tasks: [rest, endpoint] };
export const plan = {
  planRev: 1, progressRev: 0, approvedAt: at, today: date, minutesUsedToday: 0,
  goal, days: [day], missed: [], completed: [], unscheduled: [], gapsWithoutExercises: ['GraphQL'],
  progress: { completedCount: 0, totalCount: 2, percent: 0 }, reviewReasons: [],
};
export const proposal = { previewId, plan: { ...plan, approvedAt: null }, moves: [], deferred: [] };
export const receipt = { taskId: rest.taskId, completedAt: at, minutesUsed: rest.minutes };
export const progressed = {
  ...plan, progressRev: 1, minutesUsedToday: 60,
  completed: [{ task: rest, completedAt: at, minutesUsed: 60 }],
  days: [{ ...day, tasks: [endpoint], availableMinutes: 60, scheduledMinutes: 60 }],
  progress: { completedCount: 1, totalCount: 2, percent: 50 },
};
