import { useRef, useState } from 'react';
import { Copy, Plus, X } from 'lucide-react';
import Alert from '../../components/ui/Alert.jsx';
import Button from '../../components/ui/Button.jsx';
import TextField from '../../components/ui/TextField.jsx';
import { updateSkill } from '../profile/profileRules.js';

export function CopyList({ skills }) {
  const [result, setResult] = useState('');
  const remaining = skills.filter((s) => !s.category).length;
  const summary = ['Required', 'Preferred'].map((category) => {
    const names = skills.filter((s) => s.category === category).map((s) => '• ' + s.name);
    return names.length ? [category, ...names].join('\n') : '';
  }).filter(Boolean).join('\n\n');

  async function copy() {
    try {
      await navigator.clipboard.writeText(summary);
      setResult('done');
    } catch {
      setResult('manual');
    }
  }

  return (
    <div className="mt-5 border-t border-divider pt-4">
      <p className="mb-2 text-sm text-muted" role="status">
        {remaining ? 'Choose a category for each skill to copy the list.'
          : result === 'done' ? 'Requirements copied.' : 'Your list is ready to copy.'}
      </p>
      <Button variant="secondary" className="flex items-center justify-center gap-2" disabled={Boolean(remaining)} onClick={copy}>
        <Copy size={17} aria-hidden="true" /> Copy requirements
      </Button>
      {result === 'manual' && (
        <label className="mt-3 block text-sm">
          Select and copy your requirements
          <textarea readOnly rows={5} value={summary} className="field mt-2" onFocus={(e) => e.target.select()} />
        </label>
      )}
    </div>
  );
}

export default function SkillReview({ review, onChange }) {
  const { skills, input, error = '', note = '' } = review;
  const field = useRef(null);
  const selectors = useRef([]);

  function update(changes, message = '') {
    onChange({ ...review, error: '', note: message, ...changes });
  }

  function add(event) {
    event.preventDefault();
    const names = skills.map((s) => s.name);
    const result = /[^\s\p{Cf}\u001c-\u001f]/u.test(input)
      ? updateSkill(names, input)
      : { error: 'Enter a visible skill name.' };
    if (result.error || result.skills === names) {
      update({ error: result.error || result.note });
      field.current.focus();
      return;
    }
    const name = result.skills.at(-1);
    update({ skills: [...skills, { name }], input: '' }, name + ' added.');
    field.current.focus();
  }

  function remove(index) {
    const next = selectors.current[index + 1] ?? selectors.current[index - 1] ?? field.current;
    next.focus();
    update({ skills: skills.filter((_, i) => i !== index) }, skills[index].name + ' removed.');
  }

  return (
    <>
      <p className="mt-2 text-muted">
        {skills.length ? 'Choose one category per skill. Remove any incorrect matches.'
          : 'No skills on the list yet. Add a skill from the posting below.'}
      </p>
      <ul className="mt-4 divide-y divide-divider">
        {skills.map(({ name, category }, index) => (
          <li key={name} className="flex flex-wrap items-center gap-1 py-2">
            <span className="min-w-0 flex-[1_1_7rem] pr-2 font-bold wrap-anywhere">{name}</span>
            <div className="flex max-w-full items-center gap-1">
              <select ref={(node) => { selectors.current[index] = node; }}
                className={'min-h-tap min-w-0 cursor-pointer rounded-control border border-control px-2 text-sm '
                  + (category ? 'bg-selected font-bold text-action' : 'bg-surface text-muted')}
                aria-label={'Category for ' + name} value={category || ''}
                onChange={(event) => update({
                  skills: skills.map((skill, i) => i === index ? { ...skill, category: event.target.value } : skill),
                })}>
                <option value="">Choose…</option>
                <option>Required</option>
                <option>Preferred</option>
              </select>
              <button type="button" className="grid size-11 cursor-pointer place-items-center rounded-control text-muted hover:bg-canvas hover:text-error"
                aria-label={'Remove ' + name} onClick={() => remove(index)}>
                <X size={18} aria-hidden="true" />
              </button>
            </div>
          </li>
        ))}
      </ul>
      <form onSubmit={add} className="mt-2">
        <div className="grid grid-cols-[1fr_auto] items-start gap-2">
          <div className="min-w-0">
            <TextField ref={field} label="Add a missing skill" hideLabel placeholder="Add a missing skill"
              value={input} error={error} onChange={(event) => update({ input: event.target.value })} />
          </div>
          <Button type="submit" className="flex min-h-12 items-center gap-1 px-3 text-action" variant="secondary">
            <Plus size={16} aria-hidden="true" /> Add
          </Button>
        </div>
        <span role="status" className="sr-only">{note}</span>
      </form>
      {skills.length > 0 && input.trim() && (
        <p className="mt-4 text-sm text-muted">Choose Add or clear the skill name before confirming.</p>
      )}
    </>
  );
}
