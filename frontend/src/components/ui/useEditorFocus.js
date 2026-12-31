import { useLayoutEffect, useRef } from 'react';

// A save or conflict check disables its trigger. Return to the response in
// this editor only if the student hasn't already moved to a different control.
export default function useEditorFocus(phase) {
  const editor = useRef(null);
  const previous = useRef(phase);

  useLayoutEffect(() => {
    const from = previous.current;
    previous.current = phase;
    if (from !== 'saving' && from !== 'reviewing') return;
    const active = document.activeElement;
    if (active !== document.body && !(editor.current.contains(active) && active.matches(':disabled'))) return;
    editor.current.querySelector('[aria-invalid="true"], [data-editor-result]')?.focus();
  }, [phase]);

  return editor;
}
