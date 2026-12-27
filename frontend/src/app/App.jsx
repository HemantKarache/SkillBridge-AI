import { useLayoutEffect, useRef, useState } from 'react';
import { Route, Routes, useLocation } from 'react-router';
import ApiCheck from '../api/ApiCheck.jsx';
import { createApiClient } from '../api/client.js';
import Register from '../features/account/Register.jsx';
import Profile from '../features/profile/Profile.jsx';
import { Overview, SkillGaps, StudyPlan, TargetJob } from '../features/preview/WorkspacePages.jsx';
import { AccountLayout, NotFound, SignInPreview, WorkspaceLayout } from './Layouts.jsx';

function RouteEffects() {
  const { pathname } = useLocation();
  const previousPath = useRef(pathname);

  useLayoutEffect(() => {
    const heading = document.querySelector('main h1');
    if (!heading) return;
    document.title = `${heading.textContent} · SkillBridge AI`;
    if (previousPath.current !== pathname) {
      previousPath.current = pathname;
      window.scrollTo(0, 0);
      heading.focus({ preventScroll: true });
    }
  }, [pathname]);

  return null;
}

export default function App() {
  const [api] = useState(createApiClient);
  // The preview draft survives route changes in this tab. Reloading clears it.
  const [draft, setDraft] = useState(null);

  return (
    <>
      <RouteEffects />
      <Routes>
        <Route element={<WorkspaceLayout />}>
          <Route index element={<Overview />} />
          <Route path="plan" element={<StudyPlan />} />
          <Route path="gaps" element={<SkillGaps />} />
          <Route path="job" element={<TargetJob hasDraft={draft !== null} onStart={setDraft} />} />
          <Route path="profile" element={<Profile draft={draft} onChange={setDraft} />} />
        </Route>
        <Route element={<AccountLayout />}>
          <Route path="login" element={<SignInPreview />} />
          <Route path="register" element={<Register api={api} />} />
          {import.meta.env.DEV && <Route path="dev/api" element={<ApiCheck />} />}
          <Route path="*" element={<NotFound />} />
        </Route>
      </Routes>
    </>
  );
}
