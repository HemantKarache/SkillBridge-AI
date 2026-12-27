import StudyWeek from './StudyWeek.jsx';

export default function Profile({ draft, onChange }) {
  return (
    <>
      <h1 tabIndex={-1} className="mb-6">My profile</h1>
      <StudyWeek draft={draft} onChange={onChange} />
    </>
  );
}
