import { useLayoutEffect, useRef } from 'react';
import { X } from 'lucide-react';

export default function Dialog({ title, wide, saving, close, actions, children, initialFocus, className = '' }) {
  const ref = useRef(null);
  useLayoutEffect(() => {
    const dialog = ref.current;
    // A missed-day review can open on page load without a trigger.
    const trigger = document.activeElement === document.body
      ? document.querySelector('main h1') : document.activeElement;
    dialog.showModal();
    initialFocus?.current?.focus();
    return () => {
      dialog.close();
      if (trigger?.isConnected) trigger.focus?.({ preventScroll: true });
    };
  }, [initialFocus]);

  return (
    <dialog ref={ref} aria-labelledby="dialog-title" className={'app-dialog ' + (wide ? 'max-w-5xl ' : 'max-w-lg ') + className}
      onCancel={(event) => { event.preventDefault(); if (!saving) close(); }}>
      <div className="flex items-center justify-between gap-3 border-b border-divider px-5 py-3">
        <h2 id="dialog-title" className="text-xl font-bold tracking-tight">{title}</h2>
        <button type="button" disabled={saving} onClick={close} aria-label="Close"
          className="grid size-11 shrink-0 cursor-pointer place-items-center rounded-full text-muted hover:bg-summary">
          <X size={20} aria-hidden="true" />
        </button>
      </div>
      <div className="min-h-0 scroll-py-3 overflow-y-auto overscroll-contain p-4 focus-visible:outline-offset-[-4px] card:p-6">{children}</div>
      <div className="flex flex-wrap items-center justify-end gap-2 border-t border-divider px-4 py-3 card:px-6">
        {actions}
      </div>
    </dialog>
  );
}
