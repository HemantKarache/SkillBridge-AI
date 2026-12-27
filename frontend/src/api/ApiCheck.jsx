import { useState } from 'react';
import { Link } from 'react-router';
import { ArrowLeft, CircleCheck, CircleDashed, CircleX, LoaderCircle } from 'lucide-react';
import Button from '../components/ui/Button.jsx';
import { createApiClient } from './client.js';

const steps = ['Reach the SkillBridge API', 'Get a CSRF token'];
const icons = { waiting: CircleDashed, checking: LoaderCircle, passed: CircleCheck, failed: CircleX };
const colours = {
  waiting: 'text-muted', checking: 'text-action motion-safe:animate-spin',
  passed: 'text-success', failed: 'text-error',
};

function CheckRow({ label, state }) {
  const Icon = icons[state];
  return (
    <li className="flex items-center gap-3 py-3">
      <Icon className={colours[state]} size={20} aria-hidden="true" />
      <span className="grow">{label}</span>
      <span className="text-sm font-bold text-muted capitalize">{state}</span>
    </li>
  );
}

// Only linked to a route by the development server. Each check makes two fresh GETs.
export default function ApiCheck() {
  const [result, setResult] = useState(['waiting', 'waiting']);
  const busy = result.includes('checking');
  const failed = result.includes('failed');
  const passed = result.every((state) => state === 'passed');

  async function check() {
    const client = createApiClient();
    setResult(['checking', 'waiting']);
    try {
      await client.health();
    } catch {
      setResult(['failed', 'waiting']);
      return;
    }
    setResult(['passed', 'checking']);
    try {
      await client.prepare();
      setResult(['passed', 'passed']);
    } catch {
      setResult(['passed', 'failed']);
    }
  }

  return (
    <>
      <p className="eyebrow">Local development</p>
      <h1 tabIndex={-1}>API connection</h1>
      <p className="text-muted">
        Check the connection to Spring Boot. This may start a browser session.
        No student details are read or saved.
      </p>
      <div role="status" aria-atomic="true">
        <ul className="divide-y divide-divider border-y border-divider text-sm">
          {steps.map((label, index) => <CheckRow key={label} label={label} state={result[index]} />)}
        </ul>
        {failed && (
          <p className="mt-3 text-sm text-error">
            {result[0] === 'failed'
              ? 'Start the SkillBridge backend on port 8080, then try again.'
              : 'The API responded, but the token check failed. Check the backend configuration.'}
          </p>
        )}
        {passed && <p className="mt-3 text-sm text-success">Both checks passed.</p>}
      </div>
      <Button onClick={check} disabled={busy}>
        {busy ? 'Checking…' : passed ? 'Check again' : failed ? 'Try again' : 'Check connection'}
      </Button>
      <Link to="/" className="text-link"><ArrowLeft size={16} aria-hidden="true" /> Back to overview</Link>
    </>
  );
}
