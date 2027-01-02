import { useState } from 'react';
import { ChartNoAxesColumn, ChevronDown, CircleCheck, ListPlus } from 'lucide-react';
import useStudentRead from '../../api/useStudentRead.js';
import Alert from '../../components/ui/Alert.jsx';
import Ring from '../../components/ui/Ring.jsx';
import { skillKey } from '../profile/profileRules.js';

function coverage(skills, known) {
  const matched = [];
  const missing = [];
  for (const { name, category } of skills) {
    if (category !== 'Required') continue;
    if (known.has(skillKey(name))) matched.push(name);
    else missing.push(name);
  }
  const count = matched.length + missing.length;
  return { matched, missing, count, percent: count ? Math.round(100 * matched.length / count) : null };
}

function SkillList({ names, title, icon: Icon, tone }) {
  if (!names.length) return null;
  return (
    <div className="mt-3">
      <h3 className={'flex items-center gap-1.5 font-bold ' + tone}>
        <Icon size={16} aria-hidden="true" />{title}
      </h3>
      <ul aria-label={title} className="mt-2 flex flex-wrap gap-1.5">
        {names.map((name) => (
          <li key={name} className="max-w-full rounded-lg bg-summary px-2.5 py-1 wrap-anywhere"><bdi>{name}</bdi></li>
        ))}
      </ul>
    </div>
  );
}

function Preview({ api, session, profileSaving, skills, original }) {
  const { result, retry } = useStudentRead(api.getProfile, session, profileSaving);
  if (profileSaving || !result) {
    return <p role="status" className="text-muted">{profileSaving ? 'Waiting for your profile save…' : 'Checking saved skills…'}</p>;
  }
  if (result.failed) {
    return (
      <>
        <Alert variant="error">Couldn’t load your saved skills. Your job draft is still here.</Alert>
        <button type="button" className="text-link" onClick={retry}>Retry preview</button>
      </>
    );
  }

  // Derive both scores from the same profile, including while categories change.
  const known = new Set(result.data.skills.map(skillKey));
  const draft = coverage(skills, known);
  const before = coverage(original, known);
  return (
    <>
      <div role="status" className="flex flex-wrap items-center gap-3">
        <div className="w-21 shrink-0"><Ring green percent={draft.percent} /></div>
        <div className="min-w-0 flex-[1_1_8rem]">
          <p className="eyebrow">Draft coverage</p>
          <p className="mt-1 font-bold">
            {draft.matched.length} of {draft.count} required {draft.count === 1 ? 'skill' : 'skills'} matched
          </p>
          {before.count > 0 && (
            <p className="mt-1 text-muted">Before edits · {before.matched.length} of {before.count} ({before.percent}%)</p>
          )}
        </div>
      </div>
      <SkillList names={draft.missing} title="Missing from profile" icon={ListPlus} tone="text-warning" />
      <SkillList names={draft.matched} title="Matched requirements" icon={CircleCheck} tone="text-success" />
      <p className="mt-3 border-t border-divider pt-3 text-muted">
        Compares required skills with your saved profile. Your saved job and study plan stay unchanged.
      </p>
    </>
  );
}

export default function JobMatch(props) {
  const [expanded, setExpanded] = useState(false);
  return (
    <div className="mb-3 rounded-panel border border-divider">
      <button type="button" aria-expanded={expanded} onClick={() => setExpanded((open) => !open)}
        className="flex min-h-tap w-full cursor-pointer items-center gap-2 rounded-panel
          bg-selected px-3 py-2 text-left font-bold text-action hover:underline">
        <ChartNoAxesColumn size={17} className="shrink-0" aria-hidden="true" />
        Preview skill match
        <ChevronDown size={17} className={'ml-auto shrink-0' + (expanded ? ' rotate-180' : '')} aria-hidden="true" />
      </button>
      {expanded && (
        <section aria-label="Draft skill match" className="p-3 card:p-4">
          <Preview {...props} />
        </section>
      )}
    </div>
  );
}
