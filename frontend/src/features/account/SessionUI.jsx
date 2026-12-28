import { ArrowRight, CircleUserRound, LogIn, LogOut, UserRoundCheck } from 'lucide-react';
import { Link, Navigate, Outlet } from 'react-router';
import Alert from '../../components/ui/Alert.jsx';
import Button from '../../components/ui/Button.jsx';

function uncertainMessage(session) {
  if (session.uncertain === 'sign-out') return 'We couldn’t confirm sign-out. Your session may still be active.';
  if (session.uncertain === 'sign-in') return 'We couldn’t confirm sign-in. Check your session before trying again.';
  return 'We couldn’t check your session. You can still explore the sample workspace.';
}

export function SessionNotice({ session }) {
  if (session.phase === 'unknown') {
    return <Alert variant="warning" className="mb-5 text-sm">{uncertainMessage(session)}</Alert>;
  }
  if (session.notice === 'expired') {
    return (
      <Alert variant="warning" className="mb-5 text-sm">
        Your session ended. <Link className="font-bold underline" to="/login">Sign in again</Link> to continue.
      </Alert>
    );
  }
  if (session.notice === 'signedOut') {
    return <Alert className="mb-5 text-sm font-bold">You’re signed out.</Alert>;
  }
  if (session.notice === 'changed') {
    return <Alert className="mb-5 text-sm">This browser switched to another session. Local drafts were reset.</Alert>;
  }
  return null;
}

export function SessionActions({ session }) {
  const { phase, studentId } = session;
  const Icon = studentId ? UserRoundCheck : CircleUserRound;
  if (phase === 'checking' || phase === 'signingIn') {
    return <p className="account-link" role="status">{phase === 'checking' ? 'Checking…' : 'Signing in…'}</p>;
  }
  if (phase === 'unknown') {
    return <div className="account-link"><button type="button" onClick={session.check}>Check session</button></div>;
  }
  return (
    <div className="account-link">
      <Icon size={31} className={studentId ? 'hidden text-success wide:block' : 'hidden wide:block'} aria-hidden="true" />
      <div>
        <p className="hidden font-bold text-ink wide:block">{studentId ? 'Signed in' : 'Guest preview'}</p>
        {studentId ? (
          <button type="button" onClick={session.signOut} disabled={phase === 'signingOut' || session.savingProfile}>
            <LogOut size={17} aria-hidden="true" />
            {phase === 'signingOut' ? 'Signing out…' : 'Sign out'}
          </button>
        ) : (
          <Link to="/login">
            <LogIn size={17} className="wide:hidden" aria-hidden="true" />
            Sign in
            <ArrowRight size={16} className="hidden wide:block" aria-hidden="true" />
          </Link>
        )}
      </div>
    </div>
  );
}

export function AccountAccess({ session }) {
  if (session.studentId) return <Navigate to="/" replace />;
  if (session.phase === 'checking') {
    return <h1 tabIndex={-1}><span role="status">Checking session…</span></h1>;
  }
  if (session.phase === 'unknown') {
    return (
      <>
        <h1 tabIndex={-1}>Check your session</h1>
        <Alert variant="warning">{uncertainMessage(session)}</Alert>
        <Button onClick={session.check}>Check session</Button>
        <Link className="text-link self-center" to="/">Explore the workspace</Link>
      </>
    );
  }
  return <Outlet />;
}
