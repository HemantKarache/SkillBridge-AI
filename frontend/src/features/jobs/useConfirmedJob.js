import useSavedEditor from '../profile/useSavedEditor.js';

function editable(saved) {
  const draft = { text: saved.description ?? '' };
  if (saved.jobRev) draft.review = { source: saved.description, skills: saved.skills, input: '' };
  return { phase: 'ready', saved, draft };
}

// Order and generated highlights are presentation details, not changes to the job.
function isDirty({ saved, draft }) {
  if (draft.editing || draft.finding || draft.text !== (saved.description ?? '')) return true;
  if (!draft.review) return Boolean(saved.jobRev);
  const { input, skills } = draft.review;
  if (input || skills.length !== saved.skills.length) return true;
  const original = new Map(saved.skills.map(({ name, category }) => [name, category]));
  return skills.some(({ name, category }) => !original.has(name) || original.get(name) !== category);
}

function readError() {
  return 'We couldn’t load your confirmed job. Check your connection and try again.';
}

function saveError(error) {
  switch (error.code) {
    case 'JOB_CONFLICT':
    case 'INVALID_REVISION':
      return { phase: 'blocked', issue: 'This job changed in another tab. Compare the saved job with your draft.' };
    case 'INVALID_CSRF_TOKEN':
      return { issue: 'Your session token expired. Confirm again to refresh it.' };
    case 'CONFLICTING_IMPORTANCE':
      return { issue: 'Choose one category for each skill, including names for the same skill.' };
    case 'INVALID_DESCRIPTION':
      return { issue: 'Edit the text and enter a valid job description.' };
    case 'INVALID_REQUIREMENTS':
      return { issue: 'Check each skill name and choose Required or Preferred for each one.' };
    case 'INVALID_REQUEST':
    case 'SESSION_BUSY':
      return { issue: 'We couldn’t accept these requirements. Check your draft and try again.' };
    default:
      return { phase: 'blocked', issue: 'We couldn’t verify the save. Check the latest job before trying again.' };
  }
}

export default function useConfirmedJob(api, session) {
  return useSavedEditor(session, {
    path: '/job', read: api.getJob, write: api.confirmJob,
    editable, isDirty, readError, saveError, success: 'Requirements confirmed.',
  });
}
