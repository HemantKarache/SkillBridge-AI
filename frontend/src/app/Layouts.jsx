import {
  ArrowLeft, BriefcaseBusiness, ChartNoAxesColumn,
  LayoutDashboard, ListChecks, UserRound,
} from 'lucide-react';
import { Link, NavLink, Outlet, useMatch } from 'react-router';
import bridge from '../assets/bridge.svg';
import { SessionActions, SessionNotice } from '../features/account/SessionUI.jsx';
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

export function WorkspaceLayout({ session }) {
  const sampleOverview = useMatch('/overview/sample');
  return (
    <div className="workspace">
      <a className="skip-link" href="#content">Skip to content</a>
      <header className="sidebar">
        <Brand />
        <p className="nav-label eyebrow">Workspace</p>
        <nav aria-label="Workspace" className="destinations">
          {destinations.map(({ path, label, short, icon: Icon }) => {
            const sample = path === '/' && sampleOverview;
            const Destination = sample ? Link : NavLink;
            return (
              <Destination key={path} to={path} className="destination" aria-current={sample ? 'page' : undefined}>
                <Icon size={21} aria-hidden="true" />
                <span className="hidden wide:inline">{label}</span>
                <span className="wide:hidden">{short}</span>
              </Destination>
            );
          })}
        </nav>
        <SessionActions session={session} />
      </header>
      <main className="workspace-content" id="content" tabIndex={-1}>
        <SessionNotice session={session} />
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
