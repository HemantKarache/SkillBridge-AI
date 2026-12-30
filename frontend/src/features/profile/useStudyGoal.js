import { fieldMessages, initialGoal, isDirty } from './goalRules.js';
import useSavedEditor from './useSavedEditor.js';

function editable(saved) {
  const { targetRole, deadline, timeZone, dailyMinutes } = saved;
  const values = saved.goalRev
    ? { targetRole, deadline, timeZone, dailyMinutes: String(dailyMinutes) }
    : initialGoal();
  return { phase: 'ready', saved, values, defaults: values, errors: {} };
}

function readError() {
  return 'We couldn’t load your study goal. Check your connection and try again.';
}

function saveError(error) {
  switch (error.code) {
    case 'PLAN_PREVIEW_REQUIRED':
      return { needsPlan: true };
    case 'GOAL_CONFLICT':
    case 'INVALID_REVISION':
      return { phase: 'blocked', issue: 'Your study goal changed elsewhere. Review the latest goal before saving again.' };
    case 'INVALID_GOAL':
      if (!error.fields?.length) return { issue: 'Check your study goal and try again.' };
      return { errors: Object.fromEntries(error.fields.map((name) => [name, fieldMessages[name]])) };
    case 'INVALID_CSRF_TOKEN':
      return { issue: 'Your session changed. Save again to refresh it.' };
    case 'SESSION_BUSY':
      return { issue: 'A session change is in progress. Try again when it finishes.' };
    case 'INVALID_REQUEST':
      return { issue: 'The server could not accept this study goal. Check the fields and try again.' };
    default:
      return { phase: 'blocked', issue: 'We couldn’t confirm the save. Review the latest goal before trying again.' };
  }
}

export default function useStudyGoal(api, session) {
  const editor = useSavedEditor(session, {
    read: api.getGoal, write: api.saveGoal, editable, isDirty, readError, saveError,
    success: 'Study goal saved.',
  });
  return { ...editor, acceptApproved: (goal) => editor.edit({ ...editable(goal), needsPlan: false }) };
}
