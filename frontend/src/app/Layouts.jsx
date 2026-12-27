import {
  ArrowLeft, ArrowRight, BriefcaseBusiness, ChartNoAxesColumn, CircleUserRound,
  LayoutDashboard, ListChecks, LogIn, UserRound,
} from 'lucide-react';
import { Link, NavLink, Outlet } from 'react-router';
import bridge from '../assets/bridge.svg';
import Card from '../components/ui/Card.jsx';

const destinations = [
  { path: '/', label: 'Overview', short: 'Home', icon: LayoutDashboard },
  { path: '/plan', label: 'Study plan', short: 'Plan', icon: ListChecks },
  { path: '/gaps', label: 'Skill gaps', short: 'Gaps', icon: ChartNoAxesColumn },
  { path: '/job', label: 'Target job', short: 'Job', icon: BriefcaseBusiness },
  { path: '/profile', label: 'My profile', short: 'Profile', icon: UserRound },
];

function Brand() {
  return (
    <Link to="/" className="brand" aria-label="SkillBridge AI home">
      <img src="/mark.svg" width="36" height="36" alt="" />
      SkillBridge <span>AI</span>
    </Link>
  );
}

export function WorkspaceLayout() {
  return (
    <div className="workspace">
      <a className="skip-link" href="#content">Skip to content</a>
      <header className="sidebar">
        <Brand />
        <p className="nav-label eyebrow">Workspace</p>
        <nav aria-label="Workspace" className="destinations">
          {destinations.map(({ path, label, short, icon: Icon }) => (
            <NavLink key={path} to={path} end={path === '/'} className="destination">
              <Icon size={21} aria-hidden="true" />
              <span className="hidden wide:inline">{label}</span>
              <span className="wide:hidden">{short}</span>
            </NavLink>
          ))}
        </nav>
        <div className="account-link">
          <CircleUserRound className="hidden wide:block" size={33} aria-hidden="true" />
          <div>
            <p className="hidden font-bold text-ink wide:block">Guest preview</p>
            <Link to="/login">
              <LogIn size={17} className="wide:hidden" aria-hidden="true" />
              Sign in
              <ArrowRight size={16} className="hidden wide:block" aria-hidden="true" />
            </Link>
          </div>
        </div>
      </header>
      <main className="workspace-content" id="content" tabIndex={-1}>
        <Outlet />
      </main>
    </div>
  );
}

export function AccountLayout() {
  return (
    <main className="preview-page">
      <Card className="preview-card">
        <header className="welcome">
          <Brand />
          <div className="relative z-1 mt-11.5 mb-5.5 hidden split:block">
            <p className="welcome-title">A study plan built around your time.</p>
            <p className="mt-4 max-w-[35ch] text-[1.05rem] text-banner-ink">
              Explore a sample internship or try a weekly study goal of your own.
            </p>
          </div>
          <img className="bridge" src={bridge} width="720" height="270" alt="" />
        </header>
        <section className="account-body">
          <Outlet />
        </section>
      </Card>
    </main>
  );
}

export function AccountPreview({ register = false }) {
  return (
    <>
      <p className="eyebrow">Guest preview</p>
      <h1 tabIndex={-1}>{register ? 'Create account' : 'Sign in'}</h1>
      <p className="text-muted">
        {register
          ? 'Registration is unavailable in this preview. Try a study goal without creating an account.'
          : 'Sign-in is unavailable in this preview. You can still explore a sample study plan.'}
      </p>
      <Link className="button button-primary" to={register ? '/profile' : '/'}>
        {register ? 'Plan your week' : 'Explore the workspace'} <ArrowRight size={17} aria-hidden="true" />
      </Link>
      <Link className="text-link" to={register ? '/login' : '/register'}>
        {register ? 'Sign in' : 'Create account'}
      </Link>
    </>
  );
}

export function NotFound() {
  return (
    <>
      <p className="eyebrow">404</p>
      <h1 tabIndex={-1}>Page not found</h1>
      <p className="text-muted">Check the address or return to your study overview.</p>
      <Link className="button button-primary" to="/" replace>
        <ArrowLeft size={17} aria-hidden="true" /> Back to overview
      </Link>
    </>
  );
}
