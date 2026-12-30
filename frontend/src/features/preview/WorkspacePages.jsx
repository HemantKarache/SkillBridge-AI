import {
  ArrowRight, BookOpen, CalendarDays, Check, ChevronDown, Clock3, CodeXml, Terminal,
} from 'lucide-react';
import { Link, useNavigate } from 'react-router';
import bridge from '../../assets/bridge.svg';
import Ring from '../../components/ui/Ring.jsx';
import Button from '../../components/ui/Button.jsx';
import { days, job, today } from './example.js';

function GoalLink({ className }) {
  return <Link className={className} to="/profile#study-goal">Open my study goal</Link>;
}

function SampleHeading({ children }) {
  return (
    <div className="page-heading">
      <h1 tabIndex={-1}>{children}</h1>
      <span className="sample-label">Sample workspace</span>
    </div>
  );
}

function DayPanel({ day, overview = false }) {
  return (
    <section className="panel flex flex-col">
      <div className="panel-heading">
        <h2>
          {day === today && !overview && <span className="text-action">Today · </span>}
          {overview ? 'Today’s exercises' : day.date}
        </h2>
        <span className="time-tag">{day.exercises.length * 60} min</span>
      </div>
      <div className="grow px-5">
        {day.exercises.map(({ title, skill, check, done }) => {
          const Icon = done ? Check : skill === 'React' ? CodeXml : Terminal;
          return (
            <details key={title} className="exercise">
              <summary>
                <span className={`skill-icon ${done ? 'complete' : skill === 'React' ? 'react' : ''}`}>
                  <Icon size={20} aria-hidden="true" />
                </span>
                <span className="grow">
                  <strong>{title}</strong>
                  <span className="exercise-meta">{skill} · 60 min{done && ' · Completed'}</span>
                </span>
                <ChevronDown size={17} className="chevron shrink-0 text-muted" aria-hidden="true" />
              </summary>
              <p className="exercise-check"><strong>Check your work. </strong>{check}</p>
            </details>
          );
        })}
      </div>
      {overview && (
        <p className="next-day"><strong>Tomorrow</strong> · {days[2].exercises[0].title}</p>
      )}
    </section>
  );
}

function ProgressRing({ label, value, total, unit, green = false }) {
  const percent = Math.round(value / total * 100);
  return (
    <div className="metric">
      <Ring percent={percent} green={green} />
      <strong>{label}</strong>
      <span>{value} of {total} {unit}</span>
    </div>
  );
}

function Coverage() {
  return (
    <ProgressRing label="Skill coverage" value={job.matched.length}
      total={job.matched.length + job.missing.length} unit="required" green />
  );
}

export function Overview({ signedIn }) {
  const exercises = days.flatMap((day) => day.exercises);
  return (
    <>
      <SampleHeading>Overview</SampleHeading>
      <section className="goal-banner">
        <img src={bridge} alt="" width="720" height="270" />
        <div>
          <p className="eyebrow">{signedIn ? 'Sample goal' : 'Current goal'}</p>
          <h2>{job.role}</h2>
          <div className="goal-meta">
            <span><CalendarDays size={16} aria-hidden="true" /> By {days[2].date}</span>
            <span><Clock3 size={16} aria-hidden="true" /> {job.minutes} min / day</span>
          </div>
          <Link className="button button-primary w-fit px-4" to={signedIn ? '/plan/sample' : '/plan'}>
            <BookOpen size={17} aria-hidden="true" /> {signedIn ? 'View sample plan' : 'View study plan'}
          </Link>
        </div>
      </section>
      <div className="overview-panels">
        <DayPanel day={today} overview />
        <section className="panel flex flex-col">
          <div className="panel-heading"><h2>{signedIn ? 'Sample progress' : 'Your progress'}</h2></div>
          <div className="metrics">
            <ProgressRing label="Study plan" value={exercises.filter((item) => item.done).length}
              total={exercises.length} unit="complete" />
            <Coverage />
          </div>
          <Link className="panel-link" to={signedIn ? '/gaps/sample' : '/gaps'}>
            {signedIn ? 'Review sample gaps' : 'Review skill gaps'} <ArrowRight size={16} aria-hidden="true" />
          </Link>
        </section>
      </div>
      <p className="preview-note">
        This example uses a three-day plan.{' '}
        {signedIn ? (
          <>
            <Link className="mr-5" to="/">Back to my overview</Link>
            <Link className="mr-5" to="/plan">View my study plan</Link>
            <GoalLink className="mr-5" />
            <Link to="/gaps">View my skill gaps</Link>
          </>
        ) : <Link to="/profile">Try your own weekly goal</Link>}
      </p>
    </>
  );
}

export function StudyPlan({ signedIn }) {
  return (
    <>
      <SampleHeading>Study plan</SampleHeading>
      <p className="page-intro">{job.role} · {job.minutes} minutes per day. Open an exercise to see how to check your work.</p>
      <div className="plan-days">
        {days.map((day) => <DayPanel key={day.date} day={day} />)}
      </div>
      {signedIn ? <Link className="text-link mt-5" to="/plan">View my study plan</Link> : (
        <Link to="/profile" className="text-link mt-5">Plan your own week <ArrowRight size={16} aria-hidden="true" /></Link>
      )}
    </>
  );
}

function Skills({ label, items }) {
  return (
    <div className="skill-group">
      <h3>{label}</h3>
      <ul>{items.map((skill) => <li key={skill}>{skill}</li>)}</ul>
    </div>
  );
}

export function SkillGaps({ signedIn }) {
  return (
    <>
      <SampleHeading>Skill gaps</SampleHeading>
      <p className="page-intro">The sample student knows Java, SQL, Git and JavaScript. Here’s how those skills match the internship.</p>
      <section className="panel coverage-panel">
        <Coverage />
        <div>
          <h2>{job.role}</h2>
          <Skills label="Already matched" items={job.matched} />
          <Skills label="Required skills to practise" items={job.missing} />
          <Skills label="Preferred · excluded from coverage" items={job.preferred} />
          {signedIn && <Link to="/gaps" className="text-link mt-5 mr-5">View my skill gaps</Link>}
          <Link to={signedIn ? '/job/sample' : '/job'} className="text-link mt-5">Review target job <ArrowRight size={16} aria-hidden="true" /></Link>
        </div>
      </section>
    </>
  );
}

export function TargetJob({ signedIn, hasDraft, onStart }) {
  const navigate = useNavigate();

  function tryGoal() {
    onStart({ role: job.role, daily: String(job.minutes) });
    navigate('/profile');
  }

  return (
    <>
      <SampleHeading>Target job</SampleHeading>
      <section className="panel max-w-[720px] p-5 card:p-7">
        <h2>{job.role}</h2>
        <p className="mt-2 text-muted">Build a Spring Boot API and display its data in React. Handle failed requests and let the user retry.</p>
        <Skills label="Required skills" items={[...job.matched, ...job.missing]} />
        <Skills label="Preferred skills" items={job.preferred} />
        <div className="mt-7 flex flex-wrap items-center gap-x-5 gap-y-2">
          <Link to={signedIn ? '/gaps/sample' : '/gaps'} className="button button-primary w-fit px-4">View skill gaps</Link>
          {signedIn ? <GoalLink className="text-link" /> : hasDraft
            ? <Link className="text-link" to="/profile">Open my draft</Link>
            : <Button variant="secondary" className="w-fit px-4" onClick={tryGoal}>Try this study goal</Button>}
        </div>
      </section>
    </>
  );
}
