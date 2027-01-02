import { useLayoutEffect, useRef, useState } from 'react';
import { Check, CircleCheck, ClipboardList, LoaderCircle, Pencil, Plus, Save, X } from 'lucide-react';
import Alert from '../../components/ui/Alert.jsx';
import Button from '../../components/ui/Button.jsx';
import useEditorFocus from '../../components/ui/useEditorFocus.js';
import TextField from '../../components/ui/TextField.jsx';
import SkillListDialog from './SkillListDialog.jsx';
import { educationError, educationText, sameProfile, skillSeparator, skillText, updateSkill } from './profileRules.js';

function ReviewChanges({ profile }) {
  const { state, edit, useLatest, keepDraft } = profile;
  if (state.phase === 'compare') {
    const { education, skills } = state.latest;
    return (
      <div className="mt-5 rounded-panel bg-summary p-4 text-sm wrap-anywhere">
        <h3 tabIndex={-1} data-editor-result className="font-bold">Latest saved profile</h3>
        <p className="mt-2"><strong>Education</strong> · {education || 'None'}</p>
        <p><strong>Skills</strong> · {skills.join(', ') || 'None'}</p>
        <p className="my-3 text-muted" role="status">
          Compare this with your draft above. Keeping your draft lets you edit it before replacing the saved version.
        </p>
        <div className="flex flex-col gap-2 card:flex-row">
          <Button variant="secondary" onClick={useLatest}>Use saved version</Button>
          <Button onClick={keepDraft}>Keep my draft</Button>
        </div>
      </div>
    );
  }
  return (
    <Button className="mt-4" disabled={state.phase === 'reviewing'} onClick={() => edit({ phase: 'reviewing' })}>
      {state.phase === 'reviewing' ? 'Loading latest…' : 'Review latest version'}
    </Button>
  );
}

function SkillList({ skills, editing, onRename, onRemove }) {
  return (
    <ul aria-label="Your skills" className="mt-3 flex flex-wrap gap-2">
      {skills.map((skill, index) => (
        <li key={skill} className={'flex max-w-full items-center rounded-control bg-selected text-sm font-bold text-action'
          + (editing === index ? ' ring-2 ring-action' : '')}>
          <button
            type="button" aria-label={'Rename ' + skill} onClick={() => onRename(index)}
            className="flex min-h-10 min-w-0 cursor-pointer items-center gap-2 rounded-control py-1.5 pr-2 pl-3 text-left hover:underline"
            disabled={editing !== null}
          >
            <span className="wrap-anywhere">{skill}</span>
            <Pencil size={14} className="shrink-0" aria-hidden="true" />
          </button>
          <button
            type="button" aria-label={'Remove ' + skill} onClick={() => onRemove(index)}
            disabled={editing !== null}
            className="grid size-10 shrink-0 cursor-pointer place-items-center rounded-control hover:text-error"
          >
            <X size={17} aria-hidden="true" />
          </button>
        </li>
      ))}
    </ul>
  );
}

export default function ProfileEditor({ profile }) {
  const { state, dirty, edit, save, discard } = profile;
  const { phase, education, skills, input, editing, errors, saved, issue, note } = state;
  const editor = useEditorFocus(phase);
  const educationField = useRef(null);
  const skillField = useRef(null);
  const renaming = editing !== null;
  const [pasted, setPasted] = useState(null);
  const busy = phase === 'saving';

  useLayoutEffect(() => {
    if (renaming && document.activeElement === skillField.current) skillField.current.select();
  }, [renaming]);

  function openList(text) {
    if (skillText(input)) {
      edit({ errors: { skill: 'Add or clear the skill you typed before pasting a list.' } });
      skillField.current.focus();
      return;
    }
    setPasted(text);
  }

  function addList(selected) {
    edit({
      skills: [...skills, ...selected], input: '',
      note: selected.length === 1 ? '1 skill added to your draft.' : selected.length + ' skills added to your draft.',
    });
    setPasted(null);
  }

  function addSkill() {
    const result = updateSkill(skills, input, editing);
    if (result.error) edit({ errors: { skill: result.error } });
    else edit({ ...result, input: '', editing: null });
    skillField.current.focus();
  }

  function cancelRename() {
    edit({ editing: null, input: '' });
    skillField.current.focus();
  }

  function rename(index) {
    if (skillText(input)) {
      edit({ errors: { skill: 'Add or clear the skill you typed before renaming another.' } });
    } else {
      edit({ editing: index, input: skills[index] });
    }
    skillField.current.focus();
  }

  function remove(index) {
    edit({ skills: skills.filter((_, i) => i !== index), note: 'Skill removed from your draft.' });
    skillField.current.focus();
  }

  function submit(event) {
    event.preventDefault();
    if (phase !== 'ready' || !dirty || pasted !== null) return;
    const problem = educationError(education);
    const result = renaming || skillText(input) ? updateSkill(skills, input, editing) : { skills };
    if (problem || result.error) {
      edit({ errors: { education: problem, skill: result.error } });
      (problem ? educationField : skillField).current.focus();
    } else if (sameProfile(saved, education, result.skills)) {
      edit({ input: '', editing: null, note: result.note || 'No changes to save.' });
    } else {
      void save(result.skills);
    }
  }

  return (
    <section className="panel w-full max-w-[620px] p-5 card:p-8" aria-labelledby="profile-heading">
      <h2 id="profile-heading">Education and skills</h2>
      {phase === 'loading' && <p role="status" className="mt-4 text-muted">Loading your profile…</p>}
      {phase === 'failed' && (
        <>
          <Alert variant="error" className="my-4">{issue}</Alert>
          <Button variant="secondary" onClick={() => edit({ phase: 'loading' })}>Try again</Button>
        </>
      )}
      {saved && (
        <form ref={editor} onSubmit={submit} noValidate autoComplete="off" method="post" aria-label="Edit profile">
          <p className="mt-2 text-muted">You can leave either section blank. Save your changes to use them next time.</p>
          <fieldset disabled={phase !== 'ready'} className="min-w-0">
            <TextField
              ref={educationField} label="Education" optional value={education}
              placeholder="e.g. BE Computer Engineering" aria-describedby="education-count"
              onChange={(event) => edit({ education: event.target.value })}
              error={errors.education}
            />
            <p id="education-count" className="mt-1 text-right text-caption text-muted">
              {[...educationText(education)].length} / 400 characters
            </p>
            <div className="mt-3 flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <h3 className="font-bold text-label">Your skills</h3>
                <span className="time-tag">{skills.length} / 100</span>
              </div>
              {!renaming && (
                <button type="button" className="text-link cursor-pointer text-sm" aria-haspopup="dialog" onClick={() => openList('')}>
                  <ClipboardList size={16} aria-hidden="true" /> Paste skills
                </button>
              )}
            </div>
            {skills.length > 0 && <SkillList skills={skills} editing={editing} onRename={rename} onRemove={remove} />}
            <div className="mt-3 flex items-start gap-2">
              <div className="min-w-0 flex-1">
                <TextField
                  ref={skillField} hideLabel label={renaming ? 'New skill name' : 'Skill name'}
                  value={input} placeholder="e.g. Java" error={errors.skill}
                  aria-describedby="skill-help"
                  onChange={(event) => edit({ input: event.target.value })}
                  onPaste={(event) => {
                    const text = event.clipboardData.getData('text/plain');
                    if (renaming || !skillSeparator.test(text)) return;
                    event.preventDefault();
                    openList(text);
                  }}
                  onKeyDown={(event) => {
                    if (event.nativeEvent.isComposing) return;
                    if (event.key === 'Enter') {
                      event.preventDefault();
                      addSkill();
                    }
                    if (renaming && event.key === 'Escape') cancelRename();
                  }}
                />
              </div>
              <Button variant="secondary" className="flex min-h-12 w-auto items-center justify-center gap-1.5 px-3.5 text-action" onClick={addSkill}>
                {renaming ? <Check size={17} aria-hidden="true" /> : <Plus size={17} aria-hidden="true" />}
                {renaming ? 'Update' : 'Add'}
              </Button>
            </div>
            <p id="skill-help" className="mt-2 text-sm text-muted">
              {renaming ? 'Edit the name, then choose Update.' : 'Select a skill to rename it. React and React.js count as one skill.'}
            </p>
            {renaming && <button type="button" className="text-link cursor-pointer text-sm" onClick={cancelRename}>Cancel rename</button>}
          </fieldset>
          {issue && <Alert tabIndex={-1} data-editor-result variant="error" className="mt-4 text-sm">{issue}</Alert>}
          {phase === 'ready' || busy ? (
            <div className="mt-5 border-t border-divider pt-4">
              <div role="status" tabIndex={-1} data-editor-result className="mb-3 flex min-h-5 items-center gap-1.5 text-sm text-muted">
                {busy ? 'Saving changes…' : dirty ? 'Unsaved changes' : (
                  <><CircleCheck className="text-success" size={17} aria-hidden="true" /> {note || 'Up to date'}</>
                )}
                {dirty && note && <span className="text-muted">· {note}</span>}
              </div>
              <div className="grid gap-2.5 card:grid-cols-[1fr_auto]">
                <Button type="submit" disabled={busy || !dirty}>
                  {busy ? <LoaderCircle size={17} className="motion-safe:animate-spin" aria-hidden="true" /> : <Save size={17} aria-hidden="true" />}
                  {busy ? 'Saving…' : 'Save profile'}
                </Button>
                <Button variant="secondary" className="px-4" disabled={busy || !dirty} onClick={discard}>Discard changes</Button>
              </div>
            </div>
          ) : <ReviewChanges profile={profile} />}
        </form>
      )}
      {pasted !== null && phase === 'ready' && (
        <SkillListDialog skills={skills} initialText={pasted} add={addList} close={() => setPasted(null)} />
      )}
    </section>
  );
}
