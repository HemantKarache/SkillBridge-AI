import { Link } from 'react-router';
import ProfileEditor from './ProfileEditor.jsx';
import StudyWeek from './StudyWeek.jsx';

export default function Profile({ draft, onChange, profile, guest }) {
  return (
    <>
      <h1 tabIndex={-1} className="mb-6">My profile</h1>
      {guest && (
        <p className="mb-4 text-muted">
          <Link className="text-link" to="/login">Sign in to save your education and skills</Link>
          {' '}or try a weekly goal below.
        </p>
      )}
      <div className={profile ? 'grid items-start gap-5 min-[1220px]:grid-cols-2' : undefined}>
        {profile && <ProfileEditor profile={profile} />}
        <StudyWeek draft={draft} onChange={onChange} />
      </div>
    </>
  );
}
