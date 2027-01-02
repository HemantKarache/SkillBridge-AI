import { CircleCheck, Save } from 'lucide-react';
import Alert from '../../components/ui/Alert.jsx';
import Button from '../../components/ui/Button.jsx';
import useEditorFocus from '../../components/ui/useEditorFocus.js';
import JobMatch from './JobMatch.jsx';

function Compare({ editor }) {
  const { state: { latest, phase }, edit, useLatest, keepDraft } = editor;
  if (phase !== 'compare') {
    return (
      <Button className="mt-3" disabled={phase === 'reviewing'} onClick={() => edit({ phase: 'reviewing' })}>
        {phase === 'reviewing' ? 'Checking…' : 'Review latest job'}
      </Button>
    );
  }
  return (
    <div className="mt-4 rounded-panel bg-summary p-4 text-sm wrap-anywhere">
      <h3 tabIndex={-1} data-editor-result className="font-bold">Latest confirmed job</h3>
      {latest.jobRev ? (
        <>
          <p tabIndex={0} className="my-2 max-h-40 overflow-auto whitespace-pre-wrap">{latest.description}</p>
          <ul tabIndex={0} className="max-h-52 overflow-auto">
            {latest.skills.map(({ name, category }) => <li key={name}>{name} · {category}</li>)}
          </ul>
        </>
      ) : <p>No job confirmed yet.</p>}
      <p className="my-3 text-muted" role="status">Keeping your draft lets you edit it before confirming again.</p>
      <div className="grid gap-2 card:grid-cols-2">
        <Button variant="secondary" onClick={useLatest}>Use saved job</Button>
        <Button onClick={keepDraft}>Keep my draft</Button>
      </div>
    </div>
  );
}

export default function JobConfirmation({ editor, api, session, profileSaving }) {
  const { state, dirty, save, discard } = editor;
  const { saved, phase, note, issue, draft: { review } } = state;
  const { skills, input, source } = review;
  const ready = skills.length > 0 && !input.trim() && skills.every((s) => s.category);
  const required = skills.filter((s) => s.category === 'Required').length;
  const saving = phase === 'saving';
  const confirmation = useEditorFocus(phase);
  return (
    <div ref={confirmation} className="mt-5 border-t border-divider pt-4 text-sm">
      {issue && <Alert tabIndex={-1} data-editor-result variant="error" className="mb-3">{issue}</Alert>}
      {phase === 'ready' || saving ? (
        <>
          <div role="status" tabIndex={-1} data-editor-result className="mb-3 flex flex-wrap items-center justify-between gap-2 text-muted">
            {saving ? 'Saving requirements…' : dirty ? 'Unconfirmed changes' : (
              <span className="flex items-center gap-1.5">
                <CircleCheck className="text-success" size={17} aria-hidden="true" />
                {note || 'Confirmed job'}
              </span>
            )}
            {ready && <span>{required} required · {skills.length - required} preferred</span>}
          </div>
          {dirty && ready && !required && (
            <p className="mb-3 text-muted">All skills are preferred. Check the categories before confirming.</p>
          )}
          {dirty && ready && required > 0 && !saving && (
            <JobMatch api={api} session={session} profileSaving={profileSaving} skills={skills} original={saved.skills} />
          )}
          <div className="grid gap-2 min-[470px]:grid-cols-[1fr_auto]">
            <Button className="px-3" disabled={saving || !ready || !dirty}
              onClick={() => save({ description: source, skills, jobRev: saved.jobRev })}>
              <Save size={17} aria-hidden="true" /> {saving ? 'Saving…' : 'Confirm requirements'}
            </Button>
            {dirty && <Button variant="secondary" className="px-4" disabled={saving} onClick={discard}>
              Discard edits
            </Button>}
          </div>
        </>
      ) : <Compare editor={editor} />}
    </div>
  );
}
