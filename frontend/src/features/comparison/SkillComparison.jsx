import { useEffect, useState } from 'react';
import { ArrowRight, CircleCheck, ListPlus, Star } from 'lucide-react';
import { Link } from 'react-router';
import bridge from '../../assets/bridge.svg';
import Alert from '../../components/ui/Alert.jsx';
import Button from '../../components/ui/Button.jsx';
import Ring from '../../components/ui/Ring.jsx';

function useComparison(api, { studentId, invalidate }, saving) {
  const [result, setResult] = useState(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (!studentId || saving) return;
    let pending;
    async function refresh(event) {
      if (event && (document.hidden || (event.type === 'pageshow' && !event.persisted))) return;
      pending?.abort();
      pending = new AbortController();
      const { signal } = pending;
      setResult(null);
      try {
        const comparison = await api.getSkillGap(signal, studentId);
        if (!signal.aborted) setResult({ comparison });
      } catch (error) {
        if (signal.aborted) return;
        if (error.status === 401 || error.code === 'SESSION_CHANGED') return invalidate(error.code);
        setResult({ failed: true });
      }
    }

    void refresh();
    window.addEventListener('focus', refresh);
    window.addEventListener('pageshow', refresh);
    document.addEventListener('visibilitychange', refresh);
    return () => {
      pending?.abort();
      window.removeEventListener('focus', refresh);
      window.removeEventListener('pageshow', refresh);
      document.removeEventListener('visibilitychange', refresh);
    };
  }, [api, studentId, invalidate, saving, attempt]);

  return { result, retry: () => setAttempt((value) => value + 1) };
}

function Summary({ comparison }) {
  const { coveragePercent, matchedCount, requiredCount, preferred } = comparison;
  if (!requiredCount) {
    const hasJob = preferred.length > 0;
    return (
      <section className="goal-banner">
        <img src={bridge} alt="" width="720" height="270" />
        <div>
          <p className="eyebrow">Required skill coverage</p>
          <h2>{hasJob ? 'No required skills' : 'Confirm a target job'}</h2>
          <p className="mt-2 mb-5 max-w-[45ch] text-banner-ink">
            {hasJob ? 'All skills are preferred. Review the categories before calculating coverage.'
              : 'Paste a job description and confirm its requirements to compare them with your saved skills.'}
          </p>
          <Link className="button button-primary w-fit px-4" to="/job">
            {hasJob ? 'Review target job' : 'Set up target job'} <ArrowRight size={17} aria-hidden="true" />
          </Link>
        </div>
      </section>
    );
  }

  return (
    <section className="relative isolate mb-5 overflow-hidden rounded-card bg-banner p-5 fields:p-7">
      <img className="absolute inset-y-0 right-0 -z-1 hidden h-full w-[42%] object-cover object-right-bottom
        [mask-image:linear-gradient(to_right,transparent,black_45%)] split:block" src={bridge} width="720" height="270" alt="" />
      <div className="flex flex-col items-center gap-4 text-center card:flex-row card:gap-6 card:text-left split:max-w-[62%]">
        <div className="w-29 shrink-0 rounded-full bg-surface p-2">
          <Ring green percent={coveragePercent} />
        </div>
        <div>
          <p className="eyebrow">Required skill coverage</p>
          <h2 className="mt-1 text-2xl font-bold tracking-tight">
            {matchedCount} of {requiredCount} required {requiredCount === 1 ? 'skill' : 'skills'} matched
          </h2>
          <p className="mt-2 max-w-[45ch] text-sm text-banner-ink">
            This compares your saved skills with your confirmed job. It doesn’t measure proficiency.
          </p>
        </div>
      </div>
    </section>
  );
}

function Group({ title, skills, icon: Icon, tone, empty, children }) {
  return (
    <section className="panel flex flex-col" aria-label={title}>
      <div className="panel-heading flex-nowrap">
        <h2 className="flex items-center gap-2 max-card:text-base">
          <Icon className={tone + ' shrink-0'} size={20} aria-hidden="true" /> {title}
        </h2>
        <span className="time-tag">{skills.length}</span>
      </div>
      <div className="grow p-5">
        {skills.length ? (
          <ul className="flex flex-wrap gap-2">
            {skills.map((name) => (
              <li key={name} className="max-w-full rounded-lg bg-summary px-3 py-2 text-sm font-bold wrap-anywhere">
                <bdi>{name}</bdi>
              </li>
            ))}
          </ul>
        ) : <p className="text-sm text-muted">{empty}</p>}
      </div>
      {children}
    </section>
  );
}

function Results({ comparison }) {
  const { requiredCount, matchedRequired, missingRequired, preferred } = comparison;
  return (
    <>
      <Summary comparison={comparison} />
      {requiredCount > 0 && (
        <Link className="text-link mb-4" to="/plan">Open my study plan <ArrowRight size={16} aria-hidden="true" /></Link>
      )}
      {requiredCount > 0 && (
        <div className="mb-5 grid gap-5 fields:grid-cols-2">
          <Group title="Missing from profile" skills={missingRequired} icon={ListPlus} tone="text-action"
            empty="All required skills are on your profile.">
            <Link className="panel-link" to="/profile">Edit my skills <ArrowRight size={16} aria-hidden="true" /></Link>
          </Group>
          <Group title="Matched requirements" skills={matchedRequired} icon={CircleCheck} tone="text-success"
            empty="None of the required skills match your saved profile yet.">
            <Link className="panel-link" to="/job">Review target job <ArrowRight size={16} aria-hidden="true" /></Link>
          </Group>
        </div>
      )}
      {(requiredCount > 0 || preferred.length > 0) && (
        <Group title="Preferred skills" skills={preferred} icon={Star} tone="text-muted"
          empty="No skills marked as preferred.">
          <p className="px-5 pb-5 text-sm text-muted">Preferred skills don’t affect your coverage.</p>
        </Group>
      )}
    </>
  );
}

export default function SkillComparison({ api, session, saving, dirty }) {
  const { result, retry } = useComparison(api, session, saving);
  return (
    <>
      <div className="page-heading">
        <h1 tabIndex={-1}>Skill gaps</h1>
        <Link className="text-link text-sm" to="/gaps/sample">
          View sample comparison <ArrowRight size={16} aria-hidden="true" />
        </Link>
      </div>
      {dirty && !saving && (
        <Alert variant="warning" className="mb-5 text-sm">
          Only saved profile skills and confirmed job requirements count. Your draft stays separate.
        </Alert>
      )}
      {saving || !result ? (
        <p role="status" className="text-muted">{saving ? 'Waiting for your save…' : 'Checking your skill gaps…'}</p>
      ) : result.failed ? (
        <section className="panel max-w-lg p-6">
          <Alert variant="error" className="mb-4">We couldn’t load your skill gaps. Check your connection and try again.</Alert>
          <Button variant="secondary" onClick={retry}>Retry comparison</Button>
        </section>
      ) : <Results comparison={result.comparison} />}
    </>
  );
}
