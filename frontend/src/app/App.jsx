import { useLayoutEffect, useRef, useState } from 'react';
import { Navigate, Route, Routes, useLocation, useMatch } from 'react-router';
import ApiCheck from '../api/ApiCheck.jsx';
import { createApiClient } from '../api/client.js';
import Register from '../features/account/Register.jsx';
import SignIn from '../features/account/SignIn.jsx';
import { AccountAccess } from '../features/account/SessionUI.jsx';
import useSession from '../features/account/useSession.js';
import SkillComparison from '../features/comparison/SkillComparison.jsx';
import useConfirmedJob from '../features/jobs/useConfirmedJob.js';
import JobDraft from '../features/jobs/JobDraft.jsx';
import PersonalOverview from '../features/overview/PersonalOverview.jsx';
import PersonalPlan from '../features/plan/PersonalPlan.jsx';
import Profile from '../features/profile/Profile.jsx';
import useStudyGoal from '../features/profile/useStudyGoal.js';
import useStudentProfile from '../features/profile/useStudentProfile.js';
import { Overview, SkillGaps, StudyPlan, TargetJob } from '../features/preview/WorkspacePages.jsx';
import { AccountLayout, NotFound, WorkspaceLayout } from './Layouts.jsx';

function RouteEffects({ phase, studentId }) {
  const { pathname } = useLocation();
  const previousPath = useRef(pathname);
  const previousStudent = useRef(studentId);

  useLayoutEffect(() => {
    const heading = document.querySelector('main h1');
    if (!heading) return;
    document.title = `${heading.textContent} · SkillBridge AI`;
    const changed = previousStudent.current && previousStudent.current !== studentId;
    previousStudent.current = studentId;
    if (previousPath.current !== pathname || changed) {
      previousPath.current = pathname;
      window.scrollTo(0, 0);
      heading.focus({ preventScroll: true });
    }
  }, [pathname, phase, studentId]);

  return null;
}

export default function App() {
  const [api] = useState(createApiClient);
  const diagnostic = useMatch('/dev/api');
  const { pathname } = useLocation();
  const session = useSession(api, !diagnostic);
  return (
    <>
      <RouteEffects phase={session.phase} studentId={session.studentId} />
      {session.phase === 'signedOut' && pathname !== '/login'
        ? <Navigate to="/login" replace />
        : <Screens key={session.studentId ?? 'guest'} session={session} api={api} />}
    </>
  );
}

function Screens({ session, api }) {
  // A new identity gets a fresh draft, including after a sign-out or expiry.
  const [draft, setDraft] = useState(null);
  const [planSaving, setPlanSaving] = useState(false);
  const job = useConfirmedJob(api, session);
  const profile = useStudentProfile(api, session);
  const goal = useStudyGoal(api, session);
  const signedIn = session.phase === 'active';
  const editorSaving = [profile, goal, job].some((editor) => editor.state.phase === 'saving');
  const planProps = {
    api, session, goalEditor: goal, dirty: profile.dirty || job.dirty,
    waiting: editorSaving, saving: planSaving, setSaving: setPlanSaving,
  };
  const workspace = { ...session, saving: planSaving || editorSaving || job.state.draft?.finding };

  return (
    <Routes>
      <Route element={<WorkspaceLayout session={workspace} />}>
        <Route index element={signedIn || session.phase === 'checking'
          ? <PersonalOverview {...planProps} />
          : <Overview />
        } />
        <Route path="overview/sample" element={<Overview signedIn={signedIn} />} />
        <Route path="plan" element={signedIn || session.phase === 'checking'
          ? <PersonalPlan {...planProps} />
          : <StudyPlan />
        } />
        <Route path="plan/sample" element={<StudyPlan signedIn={signedIn} />} />
        <Route path="gaps" element={signedIn || session.phase === 'checking'
          ? <SkillComparison api={api} session={session} dirty={profile.dirty || job.dirty}
              saving={profile.state.phase === 'saving' || job.state.phase === 'saving'} />
          : <SkillGaps />
        } />
        <Route path="gaps/sample" element={<SkillGaps signedIn={signedIn} />} />
        <Route path="job" element={signedIn
          ? <JobDraft api={api} session={session} editor={job} profileSaving={profile.state.phase === 'saving'} />
          : <TargetJob hasDraft={draft !== null} onStart={setDraft} />
        } />
        <Route path="job/sample" element={<TargetJob signedIn={signedIn} hasDraft={draft !== null} onStart={setDraft} />} />
        <Route path="profile" element={
          <Profile
            draft={draft} onChange={setDraft}
            guest={session.phase === 'guest'}
            profile={signedIn ? profile : null} goal={signedIn ? goal : null}
          />
        } />
      </Route>
      <Route element={<AccountLayout />}>
        <Route element={<AccountAccess session={session} />}>
          <Route path="login" element={<SignIn session={session} />} />
          <Route path="register" element={<Register api={api} />} />
        </Route>
        {import.meta.env.DEV && <Route path="dev/api" element={<ApiCheck />} />}
        <Route path="*" element={<NotFound />} />
      </Route>
    </Routes>
  );
}
