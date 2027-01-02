import { useRef, useState } from 'react';
import { Check, Plus } from 'lucide-react';
import Button from '../../components/ui/Button.jsx';
import Dialog from '../../components/ui/Dialog.jsx';
import { reviewSkillList, skillKey } from './profileRules.js';

export default function SkillListDialog({ skills, initialText, add, close }) {
  const field = useRef(null);
  const [text, setText] = useState(initialText);
  const [excluded, setExcluded] = useState(new Set());
  const { additions = [], duplicates, error } = reviewSkillList(skills, text);
  const selected = additions.filter((name) => !excluded.has(skillKey(name)));
  const excess = skills.length + selected.length - 100;
  const issue = error || (excess > 0 && 'Deselect ' + excess + ' more to stay within 100 skills.');

  function toggle(name) {
    const key = skillKey(name);
    const next = new Set(excluded);
    if (next.has(key)) next.delete(key);
    else next.add(key);
    setExcluded(next);
  }

  return (
    <Dialog title="Paste skills" initialFocus={field} close={close} actions={
      <>
        <Button variant="secondary" className="w-auto px-4" onClick={close}>Cancel</Button>
        <Button className="w-auto px-4" disabled={Boolean(issue) || !selected.length} onClick={() => add(selected)}>
          <Plus size={17} aria-hidden="true" /> Add to draft
        </Button>
      </>
    }>
      <label className="font-bold text-label" htmlFor="skill-list">Skill names</label>
      <p className="mt-1 text-sm text-muted" id="skill-list-help">
        Separate names with commas or line breaks. Keep only skills you have.
      </p>
      <textarea id="skill-list" ref={field} rows={3} value={text} onChange={(event) => setText(event.target.value)}
        className="field mt-3 block resize-y" placeholder="Java, React.js, Spring Boot, SQL"
        spellCheck={false} autoComplete="off" aria-invalid={Boolean(error)}
        aria-describedby="skill-list-help skill-list-status" />
      <div id="skill-list-status" className="mt-4 text-sm" role="status" aria-atomic="true">
        {additions.length > 0 && (
          <strong>{selected.length} of {additions.length} new {additions.length === 1 ? 'skill' : 'skills'} selected</strong>
        )}
        {duplicates > 0 && (
          <p className="mt-1 text-muted">{duplicates} {duplicates === 1 ? 'duplicate' : 'duplicates'} skipped.
            {!additions.length && ' No new skills to add.'}</p>
        )}
        {issue && <p className="mt-1 text-error">{issue}</p>}
      </div>
      {additions.length > 0 && (
        <div role="group" aria-label="New skills" className="mt-3 flex flex-wrap gap-2">
          {additions.map((name) => {
            const included = !excluded.has(skillKey(name));
            const Icon = included ? Check : Plus;
            return (
              <button key={skillKey(name)} type="button" aria-pressed={included} onClick={() => toggle(name)}
                className="button button-secondary flex w-auto max-w-full items-center gap-2 px-3 text-left text-sm">
                <Icon className="shrink-0" size={16} aria-hidden="true" />
                <bdi className="min-w-0 wrap-anywhere">{name}</bdi>
              </button>
            );
          })}
        </div>
      )}
      <p className="mt-4 border-t border-divider pt-3 text-sm text-muted">
        Choose <strong>Save profile</strong> after reviewing your draft to save the changes.
      </p>
    </Dialog>
  );
}
