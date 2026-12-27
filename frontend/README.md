# SkillBridge AI frontend

The React 19 app opens a sample student workspace. Explore a three-day plan for a Java full-stack internship, then use **My profile** to try your own seven-day study budget. The preview runs locally without Spring Boot or MySQL.

## Run locally

Use Node.js 20.19+ on the 20.x line or Node.js 22.12+ and npm. From the repository root, run the following commands.

```sh
cd frontend
npm ci
npm test
npm run build
npm run dev
```

Open [the development server](http://127.0.0.1:5173/). Stop it with **Ctrl+C**. To inspect the production build in `dist/`, run `npm run preview` and open [the preview server](http://127.0.0.1:4173/).

## Check the API connection

The guest workspace still runs on its own. The [development check](src/api/ApiCheck.jsx) makes requests only when you choose **Check connection**.

1. In one terminal, [start the development API](../docs/SkillBridge-AI-Backend-Setup.md#start-the-server) with your configured local MySQL instance. Leave Spring Boot running on port 8080.
2. In another terminal, run `npm run dev` from `frontend/` and open [the connection check](http://127.0.0.1:5173/dev/api).
3. Choose **Check connection**. **Reach the SkillBridge API** checks for the application's name and `UP` status from `GET /api/health`. **Get a CSRF token** verifies the response from `GET /api/csrf` without displaying the value. This can create a browser session. It never registers a student or submits a form.
4. If the first check fails, verify that the backend is running on `127.0.0.1:8080`. If only the second fails, check the [CSRF contract](../docs/SkillBridge-AI-Backend-Setup.md#browser-security). Choose **Try again** after correcting the problem. Keep network headers, tokens and cookies out of screenshots.
5. Both checks passing confirms API reachability and token retrieval. To test a protected write, use the backend's [session tests](../docs/SkillBridge-AI-Backend-Setup.md#run-the-session-tests). The sign-in and registration screens remain previews.

[The Vite configuration](vite.config.js) forwards requests under `/api/` to `http://127.0.0.1:8080` without changing the path. Use the same host throughout development. The proxy applies to both `npm run dev` and `npm run preview`. The diagnostic page is development-only and shows **Page not found** in the production build.

On deployment, serve the app and API on one HTTPS origin. Route `/api/` to Spring Boot before the frontend fallback. Vite's proxy does not ship with the built files. Keep database passwords in the backend environment.

### How the client works

[createApiClient](src/api/client.js) creates a client for one application instance. Share that instance across connected features. The diagnostic page creates a separate instance per check so it always exercises the network.

| Method | Request |
| --- | --- |
| `health()`, `prepare()` | Check the API and obtain the session's CSRF token respectively. Preparation returns no token to the caller. |
| `register({ email, password })` | `POST /api/accounts` returns a student ID. Registration does not log the student in. |
| `signIn({ email, password })`, `getSession()`, `signOut()` | `POST`, `GET` and `DELETE /api/session`. Logout returns no body. |
| `getProfile()`, `saveProfile(profile)` | `GET` and `PUT /api/me/profile`. Save education, skills and the last `profileRev`. |
| `getGoal()`, `saveGoal(goal)` | `GET` and `PUT /api/me/goal`. The first save sends `goalRev: 0` and expects HTTP 201. Subsequent saves use the returned revision and expect HTTP 200. |

Call `prepare()` at the start of a connected session. A write also prepares the token if needed. Concurrent callers share one pending request. The browser manages the HttpOnly cookie and the client keeps the token in memory. It sends the token in `X-CSRF-TOKEN` only for POST, PUT and DELETE. Successful sign-in and sign-out start a fresh token request. If that request fails, the next write tries to obtain a token again.

[ApiError](src/api/http.js) carries a code, an HTTP status when available and recognised field names for invalid goals. The client never replays a write automatically.

- For `AUTHENTICATION_REQUIRED`, clear private data and ask the student to sign in. For `INVALID_CREDENTIALS`, let them correct the sign-in form.
- For `INVALID_CSRF_TOKEN`, keep the draft. The next explicit submission obtains a fresh token.
- For `PROFILE_CONFLICT` or `GOAL_CONFLICT`, reload the saved version and let the student compare it with their edits.
- For `TIMEOUT` or `NETWORK_ERROR` after a write, check the saved state before retrying. A lost response does not tell you whether the server saved the request.
- For `SESSION_BUSY`, allow the current write or session transition to finish. The client never queues a write across an account change.
- To cancel a read, supply an `AbortSignal` as its argument and ignore `CANCELLED` after navigation.

## Explore the routes

| Address | Page | What to try |
| --- | --- | --- |
| `/` | Overview | Open an exercise and compare plan progress (2 of 5) with skill coverage (3 of 6). |
| `/plan` | Study plan | Open any exercise to see its completion check. |
| `/gaps` | Skill gaps | Compare the matched and missing requirements. The preferred skill Docker is excluded from coverage. |
| `/job` | Target job | Choose **Try this study goal** to start a draft with the example role and 120 minutes per day. If you already have a draft, choose **Open my draft** to return to it. |
| `/profile` | My profile | Edit the weekly goal, copy the summary or reset the form. |
| `/login`, `/register` | Sign in, Create account | Switch between the account previews or return to the workspace. These pages do not accept credentials or call the API. |
| `/dev/api` (development only) | API connection | [Check the API connection](#check-the-api-connection) without entering credentials. |
| Other paths | Page not found | Choose **Back to overview** to recover from an unknown address. |

The [sample](src/features/preview/example.js) uses Thursday 24 December 2026 as its fixed reference day. The exercises and skill matches are read-only. Editing your own draft leaves the example unchanged. The draft stays in React state while you use the links or browser Back and Forward in the same tab. Resetting or reloading clears it. Text you copy stays on your clipboard.

For deployment, configure the web server to serve `index.html` for frontend navigation requests such as `/plan` so direct links and reloads work. Keep static files and `/api/` requests outside this fallback. The in-app error page handles unknown frontend paths. It does not set the HTTP response status.

## Check the interaction

1. From **Overview**, choose **View study plan**. Check the address, page title and highlighted destination. Use Back and Forward, then reload on `/plan`.
2. Go to **My profile**, enter **Java Developer** and choose **90 min**. The weekly total should read **10 hours 30 min**. Visit **Target job** and choose **Open my draft**. The role and time should still be there.
3. Choose **Copy study goal** and paste the text into a note. If copying is unavailable, the page displays a warning. Tab to the read-only text box to select the summary and copy it manually.
4. Enter **0**. The preview should show a validation message and disable copying.
5. Choose **Reset**. The role should clear and the weekly total should return to **7 hours**.
6. Open `/wrong/path` in the address bar. Check that **Back to overview** works.

## Design system

The [Vite plugin](vite.config.js) compiles Tailwind CSS 4 when you run the development server or build the app. [styles.css](src/styles.css) loads the theme, shared controls, page layout and local fonts. The existing npm commands handle the full build.

- [theme.css](src/styles/theme.css) names the colours, type sizes, spacing, corners, shadow and breakpoints from the [visual guide](../docs/design/SkillBridge-AI-UI-UX-Design.md). For example, `--color-action` supplies the blue used by `bg-action`, `text-action` and `border-action`.
- [controls.css](src/styles/controls.css) styles the shared buttons and fields. State styles follow `disabled`, `aria-invalid` and `aria-pressed` on the controls.
- [App.css](src/app/App.css) positions the workspace navigation and the account layout. [preview.css](src/features/preview/preview.css) styles the sample pages. Keep layout rules for individual screens with those screens. Use complete utility names in JSX so Tailwind can find them at build time.

### Check the layout

Resize the browser at its default zoom. The phone layout applies first. Each prefix below adds styles from that width upwards.

| Width | What to check |
| --- | --- |
| 320–350 px | The four time presets on My profile form two rows. The form fits without horizontal scrolling. |
| 351 px and above | All four time presets fit on one row. |
| Up to 650 px | The deadline and daily time stack above the bridge. |
| Up to 800 px | Exercises appear above progress. The account pages hide the illustration. |
| 801 px and above | Exercises and progress sit side by side. The account pages show the bridge. |
| Up to 1,010 px | Five short links sit in the bottom bar. Scroll down to reach the last control above the bar. |
| 1,011 px and above | The workspace has a fixed left sidebar with full labels. |

Tab through the fields and buttons. Each focused control should have a visible outline. Select **90 min** with the keyboard and confirm the selection and total change together. Enter **0** and check that the field shows a red border and an error message. Copying should be disabled until the value is valid.

## Reusable components

The preview uses the same components that a form on another screen can import. The parent keeps the input values, decides what is valid and handles submission. The shared components render the controls and connect them to that state.

| Component | How to use it |
| --- | --- |
| [Button](src/components/ui/Button.jsx) | Choose `primary` or `secondary`. The default type is `button`, so a time preset can never submit a form by accident. Set `type="submit"` or `type="reset"` for those actions. |
| [TextField](src/components/ui/TextField.jsx) | Supply a visible `label` and native input props. Add `optional` for an optional label, `unit` for a short suffix, and `error` for a validation message. The field links its label, unit, external help and error using a supplied or generated ID. |
| [Alert](src/components/ui/Alert.jsx) | Use `success` or `warning` for status messages. Use `error` for an error to announce immediately. |
| [Card](src/components/ui/Card.jsx) | Use the default surface for a page panel or `variant="summary"` for a highlighted value. The caller provides the layout and content. |

In the reset action, `type` and `variant` are props. The text between the tags is the button's `children`. The form's `onReset` handler restores the defaults.

```jsx
<Button type="reset" variant="secondary">Reset</Button>
```

## Run the tests

Run `npm test` from `frontend/` for the whole suite. To run only the preview tests, use `npm test -- test/StudyWeek.test.jsx`.

- [API client tests](test/apiClient.test.js) exercise request formats, session changes, cancellation and errors with mocked fetch responses.
- [Connection page tests](test/ApiCheck.test.jsx) cover the guest preview, pending and failed checks, token privacy and retry.
- [Route tests](test/routes.test.jsx) open URLs with `MemoryRouter` and check navigation, focus, active links, draft retention and unknown addresses.
- [Shared control tests](test/ui.test.jsx) check keyboard activation, field labels, error descriptions, disabled buttons and messages.
- [Preview tests](test/StudyWeek.test.jsx) exercise the form with Vitest and React Testing Library in jsdom. A simulated clipboard covers success, permission denial and delayed completion without changing your clipboard.
- [Study time tests](test/studyTime.test.js) cover the calculations and validation rules.

The tests run without Spring Boot or MySQL. For responsive styling and real browser permissions, also use the manual checks above.

## Follow the code

- [main.jsx](src/main.jsx) wraps the app in `BrowserRouter` so navigation uses the browser history. [App](src/app/App.jsx) maps paths to screens with `Routes` and `Route`. It also holds the editable study draft, sets the tab title and focuses the new page heading on navigation.
- [Layouts](src/app/Layouts.jsx) share one workspace navigation and a separate account layout. Each `Outlet` displays the selected child page. `NavLink` identifies the active destination. Regular `Link` elements connect the pages.
- [Workspace pages](src/features/preview/WorkspacePages.jsx) display the fixed example. **Try this study goal** sets the draft first, then calls `useNavigate`’s navigation function to open My profile.
- [StudyWeek](src/features/profile/StudyWeek.jsx) receives the draft and reports edits to its parent. It passes the validated minutes to `WeekTotal` as a prop. The total is calculated during rendering.
- [studyTime.js](src/features/profile/studyTime.js) handles input validation, durations and copy text.

The bridge and logo come from the [SkillBridge AI prototype](../docs/design/SkillBridge-AI-UI-Prototype.html). DM Sans is served locally under the [SIL Open Font License](public/fonts/OFL.txt).
