# SkillBridge AI frontend

The React 19 app opens [your overview](#check-your-overview) when signed in and a sample workspace for guests. Explore a three-day plan for a Java full-stack internship, then use **My profile** to try your own seven-day study budget. The guest preview runs locally without Spring Boot or MySQL. [Registration](#register-a-student), [sign-in](#sign-in-and-sign-out), [profile editing](#edit-a-student-profile), [saved study goals](#save-a-study-goal), [job review and confirmation](#review-a-target-job), [personal skill gaps](#compare-your-skills) and [personal study plans](#use-your-study-plan) use both.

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

The workspace checks the browser session when it opens. If Spring Boot is offline, a warning appears and you can still use the sample. The [development check](src/api/ApiCheck.jsx) makes requests only when you choose **Check connection**.

1. In one terminal, [start the development API](../docs/SkillBridge-AI-Backend-Setup.md#run-the-development-api) with your configured local MySQL instance. Leave Spring Boot running on port 8080.
2. In another terminal, run `npm run dev` from `frontend/` and open [the connection check](http://127.0.0.1:5173/dev/api).
3. Choose **Check connection**. **Reach the SkillBridge API** checks for the application's name and `UP` status from `GET /api/health`. **Get a CSRF token** verifies the response from `GET /api/csrf` without displaying the value. This can create a browser session. It never registers a student or submits a form.
4. If the first check fails, verify that the backend is running on `127.0.0.1:8080`. If only the second fails, check the [CSRF contract](../docs/SkillBridge-AI-Backend-Setup.md#browser-security). Choose **Try again** after correcting the problem. Keep network headers, tokens and cookies out of screenshots.
5. Both checks passing confirms API reachability and token retrieval. To try a write with the same backend, [register a student](#register-a-student).

[The Vite configuration](vite.config.js) forwards requests under `/api/` to `http://127.0.0.1:8080` without changing the path. Use the same host throughout development. The proxy applies to both `npm run dev` and `npm run preview`. The diagnostic page is development-only and shows **Page not found** in the production build.

On deployment, serve the app and API on one HTTPS origin. Route `/api/` to Spring Boot before the frontend fallback. Vite's proxy does not ship with the built files. Keep database passwords in the backend environment.

## Register a student

The [registration form](src/features/account/Register.jsx) sends real requests. A successful submission creates a persistent account and an empty profile in the configured development database. Use a fictional address and a unique test password. For a check without database writes, run the [frontend tests](#run-the-tests) instead.

1. Start Spring Boot and Vite as described [above](#check-the-api-connection). Open [Create account](http://127.0.0.1:5173/register) directly or choose **Sign in** and then **Create account** from the guest workspace.
2. Submit an empty form. Check that the first invalid field receives focus and that both fields show instructions. Correct the email and try a short password. Invalid submissions stay in the browser.
3. Use an unused address such as `learner+demo1@example.test` and a password of 15–128 characters. Choose **Create account** once. The app obtains a CSRF token if needed and sends only the email and password in the JSON body of `POST /api/accounts`.
4. Look for **Account created**. The service returns HTTP 201 with a student ID. The form disappears and focus moves to the confirmation. Choose **Sign in** to use the account. **Explore as a guest** opens the sample workspace. Registration does not sign you in or copy your guest draft to the new profile.
5. Optionally, return to the form and try the same email with different capitalisation. The API returns HTTP 409. Check that the form highlights the email field. Use a fictional address. The [backend log checks](../docs/SkillBridge-AI-Backend-Setup.md#duplicate-registration) cover repeated and simultaneous registrations.

The [input checks](src/features/account/registration.js) mirror the [server rules](../docs/SkillBridge-AI-Backend-Setup.md#student-registration). The email key is trimmed and lowercased. The password keeps its spaces and case. Each Unicode code point counts once. The server validates the submitted values again.

After a rejected CSRF token, submitting again requests a new token. The form never automatically resends a registration. If a response is lost, the account may already exist. Check the result before trying again. Keep credentials, cookies, request bodies and tokens out of screenshots.

## Sign in and sign out

Use a local test account. The [session API](../docs/SkillBridge-AI-Backend-Setup.md#student-sessions) has no login rate limit yet. Keep this setup local.

1. Open [Sign in](http://127.0.0.1:5173/login). For an existing account, try a wrong password once. The form gives the same error for a wrong password and an unknown email. Correct the password and press Enter. Spaces and case matter.
2. Check that Overview opens. Look for **Signed in** and **Sign out** in the sidebar, or **Sign out** at the top on a narrow screen. New accounts see setup links. Returning students see saved information. Signing in clears the guest draft.
3. Open **My profile** and reload. The page stays open and the session is restored. While signed in, opening `/login` or `/register` returns you to Overview.
4. Choose **Sign out**. The browser replaces the current page with `/login`. Check for **You’re signed out.** and the sign-in form. Choose **Explore as a guest** to open the sample workspace. Going back or reloading must keep you signed out.
5. To check expiry, sign in again and open the workspace in another tab in the same browser. Sign out there. Return to the first tab and look for **Your session ended**. Choose **Sign in again** to return to the form.

[useSession](src/features/account/useSession.js) reads `GET /api/session` on startup, on return to the tab and on signed-in navigation. The development diagnostic page stays manual. No background timer keeps an idle session alive. Spring Boot expires sessions after 30 idle minutes or a server restart. A check that returns `AUTHENTICATION_REQUIRED` switches the workspace to guest mode. Replacing the student, ending the session or losing verification of a signed-in session clears local drafts.

A connection failure cannot tell us whether a sign-in or sign-out took effect. **Check session** reads the current state without repeating a write. If the check confirms sign-out, the sign-in form opens. If **Sign out** is still visible, choose it to finish signing out. The app keeps the returned student ID in memory and leaves the session cookie to the browser. It does not put passwords, IDs or tokens in browser storage or URLs.

## Edit a student profile

Use a local test account. **Save profile** updates education and skills together in the development database. The study goal on the same page has its own Save button. Saving skills updates your personal comparison the next time you open **Skill gaps**. The sample workspace stays unchanged.

1. [Sign in](#sign-in-and-sign-out) and open [My profile](http://127.0.0.1:5173/profile). A new account starts with blank education and no skills. Guests can try the weekly planner without loading a student profile.
2. Enter `BE Computer Engineering`. Add `Java` and `React.js` with Enter or **Add**. Try `react` and check that you still have two skills. Type `Git` and choose **Save profile**. This includes the last name you typed. Reload and check that all three skills return.
3. Select a skill to rename it. Choose **Update** or press Escape to cancel. Use the × button to remove a skill. **Discard changes** restores the last loaded or saved values. Unsaved changes survive in-app navigation for the same student. Reloading or signing out clears them.
4. Save a change, sign out, then sign back in. Check that the saved values return. To clear the profile, empty the education field, remove every skill and choose **Save profile**.

Education is optional and can contain up to 400 characters. You can save up to 100 skills of up to 160 characters each. The [matching rules](src/features/profile/profileRules.js) ignore case and recognise aliases such as `JS` and `JavaScript`. Renaming a skill to match an existing entry combines them and keeps the existing spelling.

### Paste several skills

1. In **My profile**, choose **Paste skills** or paste a list into the empty **Skill name** field. Finish any single skill or rename first.
2. With `Java` and `React.js` already on your list, paste `Java, React, SQL, Spring Boot, JS, JavaScript`. Check that three duplicates are skipped and that `SQL`, `Spring Boot` and `JS` are selected. You can also separate names with line breaks, tabs, semicolons, bullets or vertical bars. Spaces inside a skill name stay intact.
3. Select a name to leave it out. **Cancel** or Escape closes the review and keeps your earlier edits. Try again and choose **Add to draft**. Verify that **Discard changes** restores the saved list.
4. Repeat with skills you have and choose **Save profile**. Reload and check the saved names. Only a saved profile changes the coverage shown under **Skill gaps**.

The review runs in the browser and accepts up to 100 distinct new skills at a time. Correct invalid names or deselect extras to keep the profile within its 100-skill limit. The pasted text stays in the dialog. Saving sends the profile fields with the final skill list.

### Check two tabs

Open the same saved profile in two tabs. Edit both, save in the first tab, then try to save in the second. The [profile API](../docs/SkillBridge-AI-Backend-Setup.md#student-profile-api) rejects an older `profileRev` with HTTP 409. Choose **Review latest version** to compare the saved profile with your draft.

- **Use saved version** discards your draft.
- **Keep my draft** lets you edit your version against the latest revision. Only **Save profile** replaces the saved education and skills.

A lost save response also requires a review. The app never automatically repeats the write. A failed initial read offers **Try again** so an empty form cannot accidentally replace saved data.

## Save a study goal

[Sign in](#sign-in-and-sign-out) with a local test account and open [My profile](http://127.0.0.1:5173/profile#study-goal). **Save study goal** writes to the development database. It leaves education and skills alone. The example study plan stays unchanged. Try the following steps before approving your first plan.

1. A new goal starts with a blank role, the device time zone, a deadline six days from today and 60 minutes per day. Opening the page creates no goal. Today and the deadline both count, giving seven days.
2. Enter `Java Developer`, choose `Asia/Kolkata` and set the deadline six days after today in that zone. Choose **120 min**. Check that **Available study time** shows **14 hours**. Choose **Save study goal** and reload.
3. Set **90 min**. For the same seven days the total should read **10 hours 30 min**. **Discard goal edits** restores 120 minutes. Select 90 again and save. Sign out and back in to check the new value.
4. Try a blank role, an unknown time zone or zero minutes. Choose **Save study goal** and check the field messages. A saved goal with a past deadline stays visible until you choose a new date and save.

Use a single line of up to 160 Unicode code points for the role, a time zone recognised by the browser and server, a deadline of today or later in that zone and 1–1,440 whole minutes per day. The total uses calendar days, including days when clocks change. The editor recalculates the dates on window focus and once a minute without requesting student data.

To try a conflict, open the same goal in two tabs, edit both and save the first tab. A save in the second tab should offer **Review latest goal**. Compare the two versions and choose **Use saved goal** to discard your edits or **Keep my goal draft** to continue editing. Keeping a draft makes no write until you save again. A lost save response also requires review.

After approving a plan, changes to the deadline, time zone or daily minutes need a schedule review. Choose **Save study goal** and then **Preview goal changes**. Review the dates and select **Confirm plan** to save both together. Cancelling leaves the draft in My profile. If the saved goal changed in another tab, compare it with the draft before trying again.

Unsaved edits survive navigation within this tab. Reloading or changing accounts clears them. Guests keep the local weekly planner and can copy the summary without using the [study goal API](../docs/SkillBridge-AI-Backend-Setup.md#study-goal-api).

## Review a target job

On a V1 development database, [apply the V2 grants](../docs/SkillBridge-AI-Backend-Setup.md#upgrade-a-v1-installation) first. Sign in with a test account and open **Target job**. Use a fictional posting of up to 20,000 characters. Choosing **Find skills** sends the text to the local [suggestions API](../docs/SkillBridge-AI-Backend-Setup.md#job-skill-suggestions). The API uses a small catalogue. Review every suggestion because a mention may be optional, negated or unrelated to the role.

1. Start with an account that has no confirmed job. Choose **Use sample job** and **Find skills**. Check that the seven suggestions follow the posting and that the original spelling `React.js` is highlighted for React.
2. Try adding `ReactJS`. Expect one React entry. Replace the duplicate input with a missing skill such as GraphQL and press Enter. Remove a suggestion and check that its highlight disappears.
3. Choose **Required** or **Preferred** for each remaining skill. **Copy requirements** groups the list by category. If the browser blocks copying, select the text in the fallback field.
4. Choose **Edit text**, change the posting and cancel. The previous review should return. A successful search for new text replaces it. A failed search lets you retry or cancel.
5. Choose **Confirm requirements**. This saves the full description and 1 to 100 reviewed skills together. The app accepts a list with only preferred skills. Check for **Requirements confirmed.** and reload. Sign out and back in. Verify the saved categories, added skill and removed suggestion.
6. Remove a skill and choose **Discard edits**. The last confirmed version should return. Choose **View my skill gaps** to compare the confirmed requirements with your saved profile.

Each student has one confirmed job. Another confirmation replaces it. Finding and copying skills leave the saved version unchanged. Drafts survive in-app navigation in this tab and clear on reload, sign-out or an account change. Copied text can stay on the system clipboard after sign-out.

To try a conflict, open the same confirmed job in two tabs, edit both and confirm the first. In the second, try to confirm and choose **Review latest job**. Compare the description and categories before choosing **Use saved job** or **Keep my draft**. Keeping a draft does not submit it. Confirm again to save your edits. If the connection drops during confirmation, check the latest job before retrying. A lost response may follow a successful save.

### Preview a job before confirming it

In **Target job**, edit a posting or its requirements. Categorise every skill, including at least one **Required** skill, and add or clear any pending name. With unconfirmed changes, choose **Preview skill match** above the confirmation button.

- The preview compares the draft’s required skills with your saved profile. Preferred skills and unsaved profile edits have no effect. When the original job had required skills, **Before edits** shows its coverage using the same profile.
- Try changing a category. The match updates immediately while the list is complete and has required skills. Returning to the tab refreshes the saved skills. A failed read offers **Retry preview** and preserves your edits.
- Choose **Discard edits** to return to the original job. Only **Confirm requirements** saves a new target. Previewing leaves the approved plan, progress and saved skill gaps unchanged.

## Compare your skills

Sign in and open **Skill gaps** at `/gaps`. The [comparison page](src/features/comparison/SkillComparison.jsx) requests the [saved comparison](../docs/SkillBridge-AI-Backend-Setup.md#skill-gap-api) when you open it or return to the tab. It waits for a pending profile or job save. Drafts, study goals and completed exercises do not contribute to coverage.

Try the following checks with a test account.

1. Before confirming any job, look for **Set up target job**. A job with only preferred skills shows a review prompt and no percentage.
2. Confirm Git, GraphQL, Java, React, REST APIs and Spring Boot as required. Mark Docker as preferred. An empty profile shows 0 of 6 and 0%.
3. Save Git, Java, MySQL, React.js and Spring Boot on **My profile**. Look for **4 of 6 required skills matched** and **67%**. React.js matches React. GraphQL and REST APIs are missing. Docker appears separately.
4. Switch GraphQL to preferred and visit **Skill gaps** before confirming. You should still see 67% with a draft notice. Return to the job and confirm. The new score is 4 of 5, or 80%.
5. Add REST API to your profile and save. Check that coverage reaches 100% with no missing skills. Reload and check again.
6. Choose **View sample comparison**. The sample remains 3 of 6 and links to the sample job. Choose **View my skill gaps** to return to your saved results.

If a request fails, use **Retry comparison**. Signing out clears personal results and restores the guest example. The percentage describes overlap with skills you entered. It cannot tell you how proficient you are.

## Use your study plan

Start Spring Boot with [V3 and the application grants](../docs/SkillBridge-AI-Backend-Setup.md#upgrade-a-v2-installation). Use a fresh local test account for this walkthrough. Confirming a plan and marking an exercise complete write to MySQL. Completed exercises keep their credit across revisions.

1. Leave your profile skills empty. [Save a goal](#save-a-study-goal) for a Java full-stack internship in `Asia/Kolkata` with 120 minutes a day and a deadline six days from today.
2. [Confirm a job](#review-a-target-job) with just React and GraphQL as required skills. Add GraphQL manually if necessary. From **Skill gaps**, choose **Open my study plan** or use **Study plan** in the navigation.
3. Choose **Preview my plan**. React and its prerequisites should give five exercises. GraphQL has no catalogue exercise and appears under **Independent practice**. Only saved skills and confirmed requirements affect the preview.
4. Defer **Review HTTP and REST**. The remaining exercises depend on it. Check the reasons they cannot fit, then choose **Include** to restore the prerequisite. Select **Confirm plan** and reload to check the saved dates.
5. Open **Build a Spring Boot endpoint**. Follow its prerequisite link and read the completion check. Once you have done the work, choose **Mark complete**. Complete the endpoint next. The plan should show 2 of 5 complete (40%). These actions leave your profile skills unchanged.
6. Choose **Adjust plan** and change the daily minutes. **Cancel** or Escape leaves the saved schedule unchanged. Repeat and choose **Confirm plan** to save the revised goal and dates. Check that both completed exercises still count.
7. Choose **View sample plan** to explore the example separately and **View my study plan** to return.

When you open **Study plan** after missing a day and the deadline is still open, the app previews revised dates automatically. Review the moves and confirm to save them. With an expired deadline, use **Adjust plan** to select a new date. Deferred exercises stay in the progress total. Skills without exercises do not count towards that total.

If the plan changed elsewhere or the preview expired, check the latest schedule and open a fresh preview. If a save response is lost, the page requests the saved plan again. Check your plan and completion history before retrying.

### Print or save an approved plan

On **Study plan**, choose **Print or save PDF**. Pick a printer or a PDF destination in the browser's print dialog. The PDF option depends on your device. You can read the saved file when the app is offline.

The checklist uses the approved plan shown on screen. It includes exercise instructions, remaining prerequisites, original dates for missed work, reasons for unscheduled work, completed exercises and independent practice. Unconfirmed changes stay out of the copy. Cancel a missed-day preview to print the original schedule, or confirm the new dates first if you want to keep them.

Printing leaves progress unchanged. Record completions in the app and save a fresh copy after changes. The file contains your goal and exercise details, so store it somewhere private.

### When a preview fails

Choose **See issue** on a narrow screen to jump to the error. **Retry preview** reuses the settings and deferrals in the open dialog. **Confirm plan** stays disabled until a fresh preview is ready. When the exercises return, choose **Defer** to leave an exercise off the schedule or **Include** to bring it back. **Cancel** closes the review without saving.

If an error reference appears, copy it before retrying. Use it to find the matching entry in the [backend log](../docs/SkillBridge-AI-Backend-Setup.md). A network error or an older server may give no reference. Keep cookies, tokens and personal details out of bug reports.

### When the exercise catalogue is unavailable

A prerequisite loop prevents a new schedule. The preview lists the affected exercises, including any that depend on the loop. On a narrow screen, choose **See issue** to jump to the explanation. **Confirm plan** stays disabled. **Retry preview** keeps the edited settings and deferrals. **Cancel** closes the review and returns to the saved plan, if one exists.

If approval fails because the catalogue is unavailable, the app reloads the saved version. Open a fresh preview when the catalogue is available again. If the saved version itself cannot load, choose **Retry plan** later. Overview can still show skill coverage. A skill without a matching exercise continues to appear under **Independent practice**.

## Check your overview

Sign in and open **Overview** (**Home** on a phone). With a new account, follow the links to save a goal, enter profile skills and confirm the job requirements. Opening Overview reads saved information. Drafts stay in their editors.

1. After the [study plan walkthrough](#use-your-study-plan), keep the two completions and the empty profile. Check for 2 of 5 complete (40%) and 0 of 2 required skills (0%). GraphQL stays under **Independent practice**. The two percentages use different totals.
2. Check the deadline, daily minutes and time zone. Today comes from the saved plan response. With both exercises completed today, a 180-minute budget leaves 60 minutes. The next date is the next day with scheduled work, which can be several days away.
3. Open a scheduled exercise to see its completion check and any prerequisites. Use **Mark complete** only after doing the work. The page reloads the saved plan, including the updated time and progress. This action does not edit your profile.
4. Save React as a skill on the test profile, then return home. Coverage should now be 1 of 2 (50%). The existing schedule keeps its progress. Choose **Review schedule** to go to the plan before approving changes.
5. Choose **View sample overview** and **Back to my overview**. Check that the sample and saved results stay separate. Sign out, then choose **Explore as a guest** to return to the guest workspace.

If today has no remaining exercises and the plan is still active, check **Today** for missed work. The card lists up to three missed exercises with their original dates and estimates. The total includes all missed exercises, even those beyond the first three. Choose **Review schedule** to see the proposed dates, then **Cancel** to keep the saved plan.

Overview reads the plan and skill comparison independently. If no plan exists it also requests the saved goal. **Retry plan** and **Retry coverage** repeat only the affected reads. Opening Home never sends a plan preview, approval or completion request.

### Check study activity

On the signed-in Overview, scroll to **Study activity** after approving a plan. Each completion credits the exercise's original estimated minutes. The app uses your saved study time zone across all plans.

1. With a fresh plan and no history, check that all seven days show zero. Complete two 60-minute exercises on the same day. Expect 120 minutes, two exercises and one active day.
2. Use Tab to reach a day, then Enter or Space to select it. Check the date, titles and minutes. Choose an empty date and check the empty message. Repeat on a narrow screen.
3. Approve a replacement plan that removes a completed exercise. That day's credits should stay visible for the rest of the seven-day window. Progress reflects only the current plan.
4. Check that a streak ending yesterday stays current until today ends. The longest streak includes earlier weeks. Sign out and check that the sample workspace shows no personal history.

## How the client works

[createApiClient](src/api/client.js) creates a client for one application instance. [App](src/app/App.jsx) creates one instance and shares it across registration, session management, profile editing, study goals, jobs, comparisons and plans. The diagnostic page creates a separate instance per check so it always exercises the network.

| Method | Request |
| --- | --- |
| `health()`, `prepare()` | Check the API and obtain the session's CSRF token respectively. Preparation returns no token to the caller. |
| `register({ email, password })` | `POST /api/accounts` returns a student ID. Registration does not log the student in. |
| `signIn({ email, password })`, `getSession()`, `signOut()` | `POST`, `GET` and `DELETE /api/session`. Logout returns no body. |
| `getProfile(signal, owner)`, `saveProfile(profile, owner)` | `GET` and `PUT /api/me/profile`. The editor passes the current student ID for a local session check. The write sends only `education`, `skills` and `profileRev`. |
| `getGoal(signal, owner)`, `saveGoal(goal, owner)` | `GET` and `PUT /api/me/goal`. The first save sends `goalRev: 0` and expects HTTP 201. Subsequent saves use the returned revision and expect HTTP 200. |
| `suggestSkills(description, owner, signal)` | `POST /api/me/job/suggestions`. Check the current student before sending text. Validate the names and highlight positions before rendering. |
| `getSkillGap(signal, owner)` | `GET /api/me/skill-gap`. Check unique skill groups, counts, coverage and session ownership before showing the result. |
| `getJob(signal, owner)` | `GET /api/me/job`. Validate the description, revision, unique skills, categories and highlight positions. |
| `confirmJob(job, owner)` | [`PUT /api/me/job`](../docs/SkillBridge-AI-Backend-Setup.md#confirmed-job-api). Send the description, names, importance and last reviewed revision. |
| `getPlan(signal, owner)` | `GET /api/me/plan` returns the approved schedule or a null plan. |
| `previewPlan({ goal, deferred }, owner, signal)` | `POST /api/me/plan/preview` calculates a proposal using the goal revision and deferred exercise IDs. |
| `approvePlan(proposal, owner)` | `PUT /api/me/plan` sends just the preview ID. The first approval returns HTTP 201 and revisions return HTTP 200. |
| `completeTask(id, owner)` | `PUT /api/me/plan/tasks/{id}/completion` sends an empty JSON object. Check the receipt and reload the plan. |

Each editor checks the session after reading its data and again after obtaining a token before a save. If the browser has switched accounts, the app clears the previous draft and checks the new session. The backend identifies the student from the session cookie.

A write obtains the token if needed. You can also call `prepare()` explicitly. Concurrent callers share one pending request. The browser manages the HttpOnly cookie and the client keeps the token in memory. It sends the token in `X-CSRF-TOKEN` only for POST, PUT and DELETE. Successful sign-in and sign-out start a fresh token request. A session check that finds a different student discards the cached token. If that request fails, the next write tries to obtain a token again.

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
| `/` | Overview | See today's exercises, recorded minutes, plan progress and skill coverage. Guests see the example. |
| `/overview/sample` | Sample overview | Explore the example internship without loading personal scores. |
| `/plan` | Study plan | Preview, approve or revise a personal schedule and record completed work. Guests see the example. |
| `/plan/sample` | Sample study plan | Open any example exercise to see its completion check. |
| `/gaps` | Skill gaps | Signed-in students see their own comparison. Guests see the example. |
| `/gaps/sample` | Sample skill gaps | Compare the sample profile with the internship. Docker is preferred and excluded from coverage. |
| `/job` | Target job | Guests can try the example role at 120 minutes per day or return to a draft. Signed-in students can [review and confirm their own posting](#review-a-target-job). |
| `/job/sample` | Sample target job | Review the internship used for the sample skill gaps. **Open my study goal** takes signed-in students to their goal without copying the example. |
| `/profile` | My profile | Save education, skills and a separate study goal when signed in. Try a weekly goal as a guest. |
| `/login` | Sign in | [Sign in](#sign-in-and-sign-out), create an account or continue as a guest. |
| `/register` | Create account | [Register a student](#register-a-student) or explore as a guest. |
| `/dev/api` (development only) | API connection | [Check the API connection](#check-the-api-connection) without entering credentials. |
| Other paths | Page not found | Choose **Back to overview** to recover from an unknown address. |

The [sample](src/features/preview/example.js) uses Thursday 24 December 2026 as its fixed reference day. The exercises and skill matches are read-only. Editing a study goal leaves the example unchanged. The guest weekly draft stays in React state while you use the links or browser Back and Forward in the same tab. Resetting, reloading or switching accounts clears it. Text you copy stays on your clipboard.

For deployment, configure the web server to serve `index.html` for frontend navigation requests such as `/plan` so direct links and reloads work. Keep static files and `/api/` requests outside this fallback. The in-app error page handles unknown frontend paths. It does not set the HTTP response status.

## Check the interaction

1. As a guest, open **Overview** and choose **View study plan**. Check the address, page title and highlighted destination. Use Back and Forward, then reload on `/plan`.
2. Go to **My profile**, enter **Java Developer** and choose **90 min**. The weekly total should read **10 hours 30 min**. Visit **Target job** and choose **Open my draft**. The role and time should still be there.
3. Choose **Copy study goal** and paste the text into a note. If copying is unavailable, the page displays a warning. Tab to the read-only text box to select the summary and copy it manually.
4. Enter **0**. The preview should show a validation message and disable copying.
5. Choose **Reset**. The role should clear and the weekly total should return to **7 hours**.
6. Open `/wrong/path` in the address bar. Check that **Back to overview** works.

### Check keyboard and screen reader access (NFR-04)

Use the [study plan walkthrough](#use-your-study-plan) with a test account. Check both 375 px and 1,280 px at default zoom. Use Tab and Shift+Tab to move, Enter to follow links and Space to activate buttons. At each step check for a visible focus outline, no horizontal scrolling and no controls hidden by the bottom navigation or dialog footer.

1. On Overview, press Tab to reveal **Skip to content**. Activate it and press Tab again. The next link should be in the main content. Navigate to another page and check that focus moves to its heading.
2. Submit an empty sign-in form. Check that the first invalid field receives focus and that each field has its own error description. Repeat with an invalid deadline or daily study time on My profile.
3. Save a profile, a study goal and confirmed job requirements. Check that focus moves to the result. With an approved plan, changing the goal should focus **Preview goal changes**. If you move to another field while waiting, the response should leave focus there.
4. In the schedule review, tab through all parts of **Deadline**, including the calendar button if present. Use **See schedule** on a narrow screen. Check that Tab and Shift+Tab cannot reach workspace controls behind the dialog.
5. Before recording any completions, defer **Review HTTP and REST**. Focus should move to **Include** for that exercise when the preview arrives. Include it again and check that focus returns to **Defer**. Repeat while tabbing to **Cancel** during recalculation. Focus should stay on **Cancel**.
6. Press Escape to return to the opener without saving. Reopen the review and confirm the plan. Check that focus moves to the result. Repeat the check after marking an exercise complete on Overview or Study plan.

On a Mac, repeat with Safari keyboard navigation enabled and VoiceOver running. Listen for the dialog title, the exercise name with each **Exercise details** control, the updated schedule count, and any validation errors. Record any missing or repeated announcements. Automated DOM tests cannot verify spoken output.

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
| 1,220 px and above | The signed-in profile and study goal editors sit side by side. |

Tab through the fields and buttons. Each focused control should have a visible outline. Select **90 min** with the keyboard and confirm the selection and total change together. As a guest, enter **0** and check that the field shows a red border and an error message. Copying should be disabled until the value is valid.

## Reusable components

The preview uses the same components that a form on another screen can import. The parent can manage the values in state or read them from the form on submit. It decides what is valid and handles submission. The shared components render the controls and connect them to that state.

| Component | How to use it |
| --- | --- |
| [Button](src/components/ui/Button.jsx) | Choose `primary` or `secondary`. The default type is `button`, so a time preset can never submit a form by accident. Set `type="submit"` or `type="reset"` for those actions. |
| [TextField](src/components/ui/TextField.jsx) | Supply a visible `label` and native input props. Add `optional` for an optional label, `unit` for a short suffix, or `endAction` for a trailing control. Use `error` for a validation message. The field links its label, unit, external help and error using a supplied or generated ID. |
| [Alert](src/components/ui/Alert.jsx) | Use `success` or `warning` for status messages. Use `error` for an error to announce immediately. |
| [Card](src/components/ui/Card.jsx) | Use the default surface for a page panel or `variant="summary"` for a highlighted value. The caller provides the layout and content. |

In the reset action, `type` and `variant` are props. The text between the tags is the button's `children`. The form's `onReset` handler restores the defaults.

```jsx
<Button type="reset" variant="secondary">Reset</Button>
```

## Run the tests

Run `npm test` from `frontend/` for the whole suite. For the guest weekly planner, use `npm test -- test/StudyWeek.test.jsx`. For personal study plans, use `npm test -- --maxWorkers=1 test/PersonalPlan.test.jsx test/planClient.test.js`.

- [Overview tests](test/Overview.test.jsx) cover setup, account changes, completions, time budgets, independent progress and coverage, missed work and recovery after failed reads.
- [Study plan tests](test/PersonalPlan.test.jsx) cover previews, approval, deferral, missed dates, completion, session expiry, goal edits and conflicts. [Plan client tests](test/planClient.test.js) check payloads, session ownership and response validation.
- [Skill comparison tests](test/SkillComparison.test.jsx) cover scoring displays, empty states, sample links, drafts, pending saves, retries, late responses and account changes.
- [Target job tests](test/JobDraft.test.jsx) cover input, highlights, manual review, draft coverage, copying, navigation, authentication changes, confirmation, reload and conflict recovery.
- [Study goal tests](test/StudyGoal.test.jsx) cover loading, editing, account changes, conflicting saves and recovery. [Calendar and input tests](test/goalRules.test.js) check local dates, time zones, leap days and input limits.
- [Profile tests](test/Profile.test.jsx) cover editing, list review, retries, competing saves, session changes and cancelled reads. [Rule tests](test/profileRules.test.js) check aliases, limits and Unicode text.
- [Session tests](test/session.test.jsx) cover sign-in, restoring a session, the sign-out redirect, Back and guest navigation, stale requests, account changes and recovery from lost responses.
- [Registration form tests](test/Register.test.jsx) use the real client with mocked HTTP responses to check submission, focus, errors, recovery and navigation. [Input tests](test/registration.test.js) cover email and password boundaries.
- [API client tests](test/apiClient.test.js) exercise request formats, session changes, cancellation and errors with mocked fetch responses.
- [Connection page tests](test/ApiCheck.test.jsx) cover the guest preview, pending and failed checks, token privacy and retry.
- [Route tests](test/routes.test.jsx) open URLs with `MemoryRouter` and check navigation, focus, active links, draft retention and unknown addresses.
- [Shared control tests](test/ui.test.jsx) check keyboard activation, field labels, error descriptions, disabled buttons and messages.
- [Preview tests](test/StudyWeek.test.jsx) exercise the form with Vitest and React Testing Library in jsdom. A simulated clipboard covers success, permission denial and delayed completion without changing your clipboard.
- [Study time tests](test/studyTime.test.js) cover the calculations and validation rules.

The tests run without Spring Boot or MySQL. For responsive styling and real browser permissions, also use the manual checks above.

## Follow the code

- [main.jsx](src/main.jsx) wraps the app in `BrowserRouter` so navigation uses the browser history. [App](src/app/App.jsx) maps paths to screens with `Routes` and `Route`. It also sets the tab title and focuses the new page heading on navigation. The screens hold drafts for the current student.
- [Layouts](src/app/Layouts.jsx) share one workspace navigation and a separate account layout. Each `Outlet` displays the selected child page. `NavLink` identifies the active destination. Regular `Link` elements connect the pages.
- [PersonalOverview](src/features/overview/PersonalOverview.jsx) combines the approved plan with the saved skill comparison. [useStudentRead](src/api/useStudentRead.js) refreshes saved data for Overview, Skill gaps and the [job match preview](src/features/jobs/JobMatch.jsx).
- [PersonalPlan](src/features/plan/PersonalPlan.jsx) shows the approved schedule. [PlanReview](src/features/plan/PlanReview.jsx) keeps proposed edits separate. [usePlan](src/features/plan/usePlan.js) loads the latest saved plan after writes.
- [Workspace pages](src/features/preview/WorkspacePages.jsx) display the fixed example. For guests, **Try this study goal** sets the draft first, then calls `useNavigate`’s navigation function to open My profile.
- [JobDraft](src/features/jobs/JobDraft.jsx) sends the posting and highlights suggestions. [SkillReview](src/features/jobs/SkillReview.jsx) lets students correct, classify and copy the list. [JobConfirmation](src/features/jobs/JobConfirmation.jsx) and [useConfirmedJob](src/features/jobs/useConfirmedJob.js) manage saves and compare revisions.
- [ProfileEditor](src/features/profile/ProfileEditor.jsx) handles the form and compares conflicting versions. [SkillListDialog](src/features/profile/SkillListDialog.jsx) previews pasted names before adding them to the draft. [useStudentProfile](src/features/profile/useStudentProfile.js) loads the signed-in profile on demand and manages the draft and saved revision.
- [StudyGoal](src/features/profile/StudyGoal.jsx) edits the target role, deadline, time zone and time budget. [useStudyGoal](src/features/profile/useStudyGoal.js) and the profile editor share [useSavedEditor](src/features/profile/useSavedEditor.js) but keep independent drafts and revisions.
- [StudyWeek](src/features/profile/StudyWeek.jsx) receives the draft and reports edits to its parent. It passes the validated minutes to `WeekTotal` as a prop. The total is calculated during rendering.
- [studyTime.js](src/features/profile/studyTime.js) handles input validation, durations and copy text.

The bridge and logo come from the [SkillBridge AI prototype](../docs/design/SkillBridge-AI-UI-Prototype.html). DM Sans is served locally under the [SIL Open Font License](public/fonts/OFL.txt).
