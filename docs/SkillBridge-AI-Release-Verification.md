# SkillBridge AI · First release verification

**31 December 2026 · V1–V3 · Ready for first-release review**

The profile, skill comparison and study plan workflows meet the [review criteria](SkillBridge-AI-SRS.md#7-decisions-to-review-before-implementation). All 14 [acceptance scenarios](SkillBridge-AI-SRS.md#5-acceptance-criteria) passed in the integration checks. All six quality checks ran. The earlier preview error remains unexplained. See [limitations and follow-up](#limitations-and-follow-up).

## Verification on main

At `808a538` (PR #35), **649 automated tests passed** on macOS. This total counts 370 backend tests and 279 frontend tests. The second JDK run repeats the backend suite.

| Check | Result | Duration |
| --- | --- | --- |
| Maven 3.10.2 on JDK 21.0.2 | 370 tests across 40 classes, zero failures, errors or skips. Spring Boot packaged the executable JAR. | 1 min 3 s |
| Maven 3.10.2 on JDK 27 | The same 370 tests passed. Compilation targeted Java 21 and packaging succeeded. | 1 min 10 s |
| Vitest 4.1.12 on Node.js 24.15.0 | 279 tests across 18 files passed with one worker. | 44.29 s |
| Vite 7.3.8 | Production build succeeded with 2,311 modules transformed. | 1.39 s |

Both [backend builds](../README.md#build-and-test) used `./mvnw -ntp clean verify` and started four temporary MySQL containers each. Each run completed despite HTTP 401 responses from two metadata feeds and warnings about dynamic Java agent loading. The [frontend checks](../frontend/README.md#run-the-tests) used `npm test -- --maxWorkers=1` followed by `npm run build`. Vite ignored dependency-level `use client` directives from React Router and Lucide.

## What was tested

PR #35 changed documentation only. The acceptance scenarios and preview timings below come from the earlier checks against a reconstruction of `4680843` (PR #34). The frontend tree matched `95ad489f4439c7709dd3afc400450dc2df87f808` and the Vite output included `index-DFD-3zxq.js` in both environments. The complete reconstructed backend tree was not compared with the merge.

Playwright drove Chromium and sent API requests through Vite using fictional accounts. A separate Spring Boot 4.2.1 launcher ran the compiled application modules with OpenJDK 21 and an isolated MySQL 8.4.13 database. Flyway validated migrations V1–V3. Test fixtures supplied a controlled clock and, for two checks, temporary catalogues.

The [Java internship example](SkillBridge-AI-SRS.md#6-reference-scenario-for-the-first-demo) used 30 December 2026 through 1 January 2027 in `Asia/Kolkata`. The initial schedule allocated 120, 120 and 60 minutes. Completing day one gave **40% plan progress** while skill coverage stayed at **50%**.

## Acceptance results

| ID | Result and method | Observed behaviour |
| --- | --- | --- |
| AC-01 | Pass · API | Registering the same email in uppercase returned 409. The original sign-in and saved profile still worked. |
| AC-02 | Pass · API and browser | A wrong password returned 401. Correct credentials opened the workspace. Sign-out returned to sign-in. A copy of the previous session then received 401 for the profile. |
| AC-03 | Pass · API | After two skills were edited down to one renamed skill, a new login returned the edited list, education, role, deadline and 120-minute limit. |
| AC-04 | Pass · Browser and API | A past deadline and zero minutes produced field errors. Focus moved to the first invalid field. Rejected requests left the saved goal unchanged. |
| AC-05 | Pass · API and component tests | Conflicting categories for React and React.js blocked confirmation. The corrected list counted React once, kept a manually added skill and omitted the Git suggestion. |
| AC-06 | Pass · API | React.js matched React. Java remained missing for a student with JavaScript. Preferred Git stayed separate. Coverage was 1 of 2 (50%). |
| AC-07 | Pass · Browser and API | A preferred-only job showed a review link with no percentage. Adding one required skill against an empty profile showed 0 of 1 (0%). |
| AC-08 | Pass · API | Adding React raised coverage to 4 of 6 (67%). The saved plan kept its revision and gained the `SKILLS_CHANGED` review reason. |
| AC-09 | Pass · API | The Spring Boot endpoint appeared once before both dependent exercises. Each of the five tasks had a reason, duration and completion check. |
| AC-10 | Pass · Browser and API | A two-exercise loop returned 503 with `CATALOGUE_UNAVAILABLE`. The dialog named both exercises and disabled confirmation. The approved plan, goal and two completions survived. Separately, GraphQL had no catalogue exercise and a 90-minute Hibernate task exceeded the 60-minute limit. |
| AC-11 | Pass · Browser and API | Submitting the same completion twice returned the same receipt. Reload showed 1 of 5 complete. The profile and comparison were unchanged. |
| AC-12 | Pass · Browser and API | After day two was missed, only two of three remaining tasks fit. Cancelling left the goal, schedule and both completions unchanged. The final React task needed another 60 minutes. |
| AC-13 | Pass · Browser and API | Confirming a 180-minute limit scheduled all three tasks on day three. Reload retained two earlier completions. The plan revision advanced once. |
| AC-14 | Pass · API | Adding the remaining required skills produced 100% coverage, no missing requirements and a preview with no scheduled or unscheduled work. |

## Quality results

| Check | Result | Scope and evidence |
| --- | --- | --- |
| NFR-01 · Privacy | Pass | A second account saw an empty plan. Supplying the first student's ID in a plan read or write returned 400. Using the first student's preview ID in the second session returned 409. Both plans remained unchanged. |
| NFR-02 · Credentials | Pass on sampled data | Two accounts with the same test password had distinct Argon2id hashes and salts. The checked response bodies and application log contained neither the test password nor a hash. The duplicate registration email was absent from the checked log. |
| NFR-03 · Reliability | Pass | Saved data survived reload and sign-in. A stale approval returned 409 without changing the plan. Component tests verified that a rejected profile save kept the draft and allowed an explicit retry. |
| NFR-04 · Usability | Pass in Chromium | At 375 and 1,280 CSS pixels, keyboard navigation covered registration, sign-in, profile, goal, job review, comparison, preview, approval, completion and sign-out. See the accessibility checks below. |
| NFR-05 · Response time | Pass | 20 of 20 previews appeared within two seconds. The requirement is at least 19. |
| NFR-06 · Reproducibility | Pass | Identical initial previews returned equal schedules. Repeating a preview with the Spring Boot endpoint deferred produced the same ordered work and unscheduled items. Coverage stayed unchanged. |

### Accessibility checks

The keyboard walkthrough visited 17 states at each width (375 × 812 and 1,280 × 900). A separate scan covered 14 guest, student and dialog states at each of 375 × 667 and 1,280 × 800. The pages fit without horizontal scrolling. The controls checked had accessible names, label and description references resolved, and the tab stops visited showed focus outlines.

Deferring an exercise moved focus to **Include**. Including it returned focus to **Defer**. Moving to **Cancel** before the response arrived kept focus there. Escape closed the dialog without saving and returned focus to **Adjust plan**. Each of the five exercise disclosures had a distinct accessible name.

### Safari and VoiceOver on macOS

The tester confirmed that VoiceOver announced all six sign-in controls. The tester also reported completing the [keyboard and screen reader walkthrough](../frontend/README.md#check-keyboard-and-screen-reader-access-nfr-04) for sign-in errors, the skip link, schedule review, deferral and inclusion, focus during recalculation and invalid study time.

No issues were reported during these steps. Exact spoken messages and repetition counts were not recorded for each interaction. The viewport measurements above apply to Chromium.

### Preview timing

**Median 312.6 ms · 95th percentile 381.4 ms · Slowest 391.6 ms.** The 95th percentile uses the 19th fastest of 20 runs.

| Run numbers | Elapsed milliseconds in request order |
| --- | --- |
| 1–5 | 391.6, 371.8, 334.2, 338.7, 381.4 |
| 6–10 | 335.0, 336.3, 349.4, 339.9, 311.4 |
| 11–15 | 311.9, 313.3, 309.2, 304.2, 307.8 |
| 16–20 | 308.8, 309.7, 302.3, 302.4, 301.8 |

**Machine and browser.** A shared Debian 13 x86-64 environment reported an AMD EPYC 7763 and nine available processors. Headless Chromium 158.0.8127.0 used a 1,280 × 900 viewport. Vite served the production build over loopback. Spring Boot used the development profile. These single-user results cover this machine and fixture only.

**How to repeat the measurement**

1. Use a test-only Spring `ExerciseRelease` bean. Start with the 27 published exercises. Walk the catalogue in dependency order, adding copies until the list reaches 100. Use a new prefix for each pass and apply it to both exercise keys and prerequisite keys. Keep the original skills, durations and dependency structure. Leave the shipped catalogue unchanged.
2. Create a new test student with 50 distinct profile skills. Confirm 50 required skills consisting of all 25 catalogue skills and 25 additional names. Use no overlap with the profile. Set a 180-minute daily budget from 30 December 2026 through 31 March 2027 in `Asia/Kolkata` using the controlled clock.
3. Start the timer on the **Preview my plan** click. Wait for the visible summary to report 100 of 100 exercises and for all 100 **Defer** buttons to exist in the dialog. Stop after two animation frames. This includes the 250 ms input delay, the API round trip and rendering.
4. Cancel and repeat in the same session for 20 consecutive samples, including the first request. Check that the student still has no saved plan. Compare the count at or below 2,000 ms against the target.

## Limitations and follow-up

- **Earlier preview failure.** A local development session returned HTTP 500 for `POST /api/me/plan/preview`. The original server exception was unavailable. A separate test across midnight in Kolkata reproduced the one-missed-exercise scenario with React and GraphQL. Preview, defer and include returned 200 at both widths. Escape preserved the approved plan. If the failure recurs, capture the server exception and timestamp with private values removed.
- **Test fixtures.** The controlled clock, synthetic catalogues and browser measurement scripts ran outside the repository. The documented procedure describes how to recreate those conditions. The default catalogue contains 27 exercises.
