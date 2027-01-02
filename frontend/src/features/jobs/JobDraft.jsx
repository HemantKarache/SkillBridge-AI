import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { ArrowRight, FileSearch, ListChecks, Pencil } from 'lucide-react';
import { Link } from 'react-router';
import Alert from '../../components/ui/Alert.jsx';
import Button from '../../components/ui/Button.jsx';
import JobConfirmation from './JobConfirmation.jsx';
import SkillReview, { CopyList } from './SkillReview.jsx';

const example = 'Java full-stack internship\n\nBuild REST APIs with Spring Boot and React.js. '
  + 'Work with SQL and Git. Experience with Docker is preferred.';
const limit = 20_000;

function validationError(text, count) {
  if (!/[^\s\p{Cf}\u001c-\u001f]/u.test(text)) return 'Paste a job description first.';
  if (count > limit) return 'Shorten the description to 20,000 characters or fewer.';
  if (/[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f-\u009f\p{Cs}]/u.test(text)) {
    return 'Remove unsupported characters or paste as plain text.';
  }
}

function HighlightedText({ source, skills }) {
  const parts = [];
  let cursor = 0;
  for (const { start, end } of skills) {
    if (start === undefined) continue;
    parts.push(source.slice(cursor, start));
    parts.push(<mark key={start} className="rounded bg-badge font-bold text-banner-ink">{source.slice(start, end)}</mark>);
    cursor = end;
  }
  return (
    <p className="mt-4 max-h-88 overflow-auto text-base leading-7 whitespace-pre-wrap wrap-anywhere"
      tabIndex={0} aria-label="Job description with highlighted skills">
      {parts}{source.slice(cursor)}
    </p>
  );
}

export default function JobDraft(props) {
  const { state, edit } = props.editor;
  return (
    <>
      <div className="page-heading">
        <h1 tabIndex={-1}>Target job</h1>
        <Link to="/profile#study-goal" className="text-link">Open my study goal <ArrowRight size={16} aria-hidden="true" /></Link>
      </div>
      {state.phase === 'loading' && <p role="status" className="text-muted">Loading your confirmed job…</p>}
      {state.phase === 'failed' && (
        <section className="panel max-w-lg p-6">
          <Alert variant="error" className="mb-4">{state.issue}</Alert>
          <Button variant="secondary" onClick={() => edit({ phase: 'loading' })}>Retry job</Button>
        </section>
      )}
      {state.draft && <JobEditor {...props} />}
    </>
  );
}

function JobEditor({ api, session, editor, profileSaving }) {
  const { state: { draft, phase, saved }, edit } = editor;
  const locked = phase !== 'ready';
  const onChange = useCallback((next) => {
    edit((current) => ({ draft: typeof next === 'function' ? next(current.draft) : next }));
  }, [edit]);
  const { text, review, finding } = draft;
  const [error, setError] = useState('');
  const pending = useRef(null);
  const field = useRef(null);
  const heading = useRef(null);
  const moveFocus = useRef(false);
  // Avoid allocating an array for every character of an oversized paste.
  let count = 0;
  for (const character of text) count++;
  const editing = !review || draft.editing;

  useEffect(() => () => {
    if (pending.current) {
      pending.current.abort();
      onChange((current) => ({ ...current, finding: false }));
    }
  }, [onChange]);

  useLayoutEffect(() => {
    if (!moveFocus.current) return;
    moveFocus.current = false;
    (editing ? field : heading).current?.focus();
  }, [editing]);

  function changeText(value) {
    setError('');
    onChange({ ...draft, text: value });
  }

  async function find(event) {
    event.preventDefault();
    if (pending.current || locked) return;
    const issue = validationError(text, count);
    if (issue) {
      setError(issue);
      field.current.focus();
      return;
    }

    const controller = new AbortController();
    pending.current = controller;
    setError('');
    onChange({ ...draft, finding: true });
    try {
      const skills = await api.suggestSkills(text, session.studentId, controller.signal);
      if (controller.signal.aborted) return;
      moveFocus.current = true;
      onChange({ text, review: { source: text, skills, input: '' } });
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure.status === 401 || failure.code === 'SESSION_CHANGED') {
        session.invalidate(failure.code);
        return;
      }
      const messages = {
        INVALID_DESCRIPTION: 'Check the description and paste it as plain text.',
        INVALID_CSRF_TOKEN: 'Your session changed. Choose Find skills again to refresh it.',
      };
      onChange({ ...draft, finding: false });
      setError(messages[failure.code] || 'We couldn’t check this description. Your text is still here. Try again.');
    } finally {
      pending.current = null;
    }
  }

  return (
    <div className="grid items-start gap-5 min-[1160px]:grid-cols-[1fr_1.1fr]">
      <section className="panel p-5 card:p-7">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2>Job description</h2>
          {!editing && (
            <button type="button" disabled={locked} className="text-link min-h-tap cursor-pointer disabled:opacity-50" onClick={() => {
              moveFocus.current = true;
              onChange({ ...draft, editing: true });
            }}><Pencil size={16} aria-hidden="true" /> Edit text</button>
          )}
        </div>
        {editing ? (
          <form onSubmit={find} method="post">
            <label htmlFor="posting" className="mt-2 mb-4 block text-muted">Paste the role and requirements.</label>
            <textarea ref={field} id="posting" className="field block min-h-36 resize-y" rows={8}
              value={text} onChange={(event) => changeText(event.target.value)} readOnly={finding}
              aria-describedby="posting-details posting-error" aria-invalid={Boolean(error)}
              placeholder="Paste a job posting here…" autoComplete="off" />
            <div id="posting-details" className="mt-2 flex flex-wrap justify-between gap-1 text-sm text-muted">
              {!text && (
                <button type="button" className="text-link cursor-pointer" onClick={() => {
                  changeText(example);
                  field.current.focus();
                }}>Use sample job</button>
              )}
              <span className="ml-auto">{count.toLocaleString('en-US')} / 20,000 characters</span>
            </div>
            <div id="posting-error">
              {error && <Alert variant="error" className="mt-2 text-sm">{error}</Alert>}
            </div>
            {review && <p className="mt-4 text-sm text-muted">Finding skills again will replace your current review.</p>}
            <div className="mt-5 flex gap-2">
              <Button type="submit" disabled={finding || text === review?.source}>
                <FileSearch size={18} aria-hidden="true" /> {finding ? 'Finding skills…' : 'Find skills'}
              </Button>
              {review && <Button variant="secondary" disabled={finding} className="w-auto px-4"
                onClick={() => {
                  setError('');
                  moveFocus.current = true;
                  onChange({ text: review.source, review });
                }}>Cancel</Button>}
            </div>
          </form>
        ) : <HighlightedText source={review.source} skills={review.skills} />}
        <p className="mt-5 border-t border-divider pt-4 text-sm text-muted">
          Only confirmed requirements count toward your skill gaps. Unconfirmed edits clear on reload or sign-out.
        </p>
        {saved.jobRev > 0 && (
          <Link to="/gaps" className="text-link mt-2">View my skill gaps <ArrowRight size={16} aria-hidden="true" /></Link>
        )}
        {!editing && review.skills.length > 0 && !review.input.trim() && (
          <CopyList key={JSON.stringify(review.skills)} skills={review.skills} />
        )}
      </section>
      <section className="panel p-5 card:p-7" aria-labelledby="review-heading" aria-busy={Boolean(finding)}>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 ref={heading} id="review-heading" tabIndex={-1}>Review skills</h2>
          {!editing && <span className="time-tag">{review.skills.length} / 100</span>}
        </div>
        {editing ? (
          <div className="mt-5 rounded-panel bg-summary px-5 py-8 text-center">
            <ListChecks className="mx-auto mb-3 text-action" size={32} aria-hidden="true" />
            <p className="font-bold">{review ? 'Your review is on hold' : 'Check the suggested skills'}</p>
            <p className="mt-2 text-muted">{review ? 'Cancel to return to your current list.'
              : 'You can add missing skills, remove incorrect matches and choose which ones are required.'}</p>
          </div>
        ) : (
          <>
            <fieldset className="min-w-0" disabled={locked}>
              <legend className="sr-only">Job requirements</legend>
              <SkillReview key={saved.jobRev} review={review} onChange={(next) => onChange({ text, review: next })} />
            </fieldset>
            <JobConfirmation editor={editor} api={api} session={session} profileSaving={profileSaving} />
          </>
        )}
      </section>
    </div>
  );
}
