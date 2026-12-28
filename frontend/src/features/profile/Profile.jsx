import { useEffect } from 'react';
import { Link, useLocation } from 'react-router';
import StudyGoal from './StudyGoal.jsx';
import ProfileEditor from './ProfileEditor.jsx';
import StudyWeek from './StudyWeek.jsx';

export default function Profile({ draft, onChange, profile, goal, guest }) {
  const { hash } = useLocation();
  const showGoal = Boolean(goal) && hash === '#study-goal';
  const loading = profile?.state.phase === 'loading' || goal?.state.phase === 'loading';

  useEffect(() => {
    if (showGoal) document.getElementById('study-goal')?.focus({ preventScroll: true });
  }, [showGoal]);

  // In the stacked layout the profile can grow above the goal as data arrives.
  useEffect(() => {
    if (!showGoal) return;
    const heading = document.getElementById('study-goal');
    if (!heading || document.activeElement !== heading) return;
    const top = heading.getBoundingClientRect().top;
    if (top < 0 || top > window.innerHeight / 2) heading.scrollIntoView?.({ block: 'start' });
  }, [showGoal, loading]);

  return (
    <>
      <h1 tabIndex={-1} className="mb-6">My profile</h1>
      {guest && (
        <p className="mb-4 text-muted">
          <Link className="text-link" to="/login">Sign in to save your profile and study goal</Link>
          {' '}or try a weekly goal below.
        </p>
      )}
      <div className={profile ? 'grid items-start gap-5 min-[1220px]:grid-cols-2' : undefined}>
        {profile && <ProfileEditor profile={profile} />}
        {goal ? <StudyGoal editor={goal} /> : <StudyWeek draft={draft} onChange={onChange} />}
      </div>
    </>
  );
}
