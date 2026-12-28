import useSavedEditor from './useSavedEditor.js';
import { educationText, sameProfile, skillText } from './profileRules.js';

function editable(saved) {
  return {
    phase: 'ready', saved, education: saved.education ?? '', skills: saved.skills,
    input: '', editing: null, errors: {},
  };
}

function readError(error) {
  if (error.code === 'PROFILE_NOT_FOUND') return 'Your account has no profile. Please contact support.';
  return 'We couldn’t load your profile. Check your connection and try again.';
}

function saveError(error) {
  switch (error.code) {
    case 'PROFILE_CONFLICT':
    case 'INVALID_REVISION':
      return { phase: 'blocked', issue: 'Your saved profile changed. Review the latest version before saving again.' };
    case 'INVALID_CSRF_TOKEN':
      return { issue: 'Your session changed. Save again to refresh it.' };
    case 'INVALID_EDUCATION':
      return { errors: { education: 'Enter a single line of up to 400 characters.' } };
    case 'INVALID_SKILLS':
      return { issue: 'Check your skill names. Use up to 100 skills with 160 characters each.' };
    case 'SESSION_BUSY':
      return { issue: 'A session change is in progress. Try again when it finishes.' };
    case 'PROFILE_NOT_FOUND':
      return { issue: readError(error) };
    default:
      return { phase: 'blocked', issue: 'We couldn’t confirm the save. Review the latest version before trying again.' };
  }
}

function isDirty({ saved, editing, input, education, skills }) {
  return editing !== null || skillText(input) || !sameProfile(saved, education, skills);
}

export default function useStudentProfile(api, session) {
  const editor = useSavedEditor(session, {
    read: api.getProfile, write: api.saveProfile, editable, isDirty, readError, saveError,
    success: 'Profile saved.',
  });

  function save(skills) {
    const { education, saved } = editor.state;
    return editor.save({
      education: educationText(education) || null, skills, profileRev: saved.profileRev,
    }, { skills, input: '', editing: null });
  }

  return { ...editor, save };
}
