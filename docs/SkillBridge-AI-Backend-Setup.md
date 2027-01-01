# SkillBridge AI backend setup

Choose the workflow that matches your task. Both use JDK 21 and the Maven Wrapper in `backend/`.

| Task | Database | What you need |
| --- | --- | --- |
| [Run the tests](#run-the-tests) | Temporary `skillbridge_test` on a Docker-assigned port | A running Docker engine |
| [Start the API](#run-the-development-api) | Persistent `skillbridge` on `127.0.0.1:3307` | MySQL 8.4 with TLS and two local accounts |

The [HTML prototype](design/SkillBridge-AI-UI-Prototype.html) runs independently of both.

## Run the tests

Start Docker and use a terminal with no active `dev` profile or development database variables. Colima users should follow the [terminal setup](#colima-on-macos) below first. From the repository root, run the following commands.

```sh
cd backend
docker info --format 'Docker Engine {{.ServerVersion}}'
./mvnw -v
./mvnw -ntp clean verify
```

Check that Maven reports Java 21. The first run downloads dependencies and container images. [MySqlTestConfiguration](../backend/src/test/java/io/github/hemantkarache/skillbridge/MySqlTestConfiguration.java) starts `mysql:8.4.13.1` with a generated password. Spring Boot obtains the connection from the container. Flyway applies all three migrations to the empty test database.

### Colima on macOS

For the default Colima profile, start the VM with `colima start --network-address` if it is stopped. Run these commands in the shell you will use for Maven. Refresh the address after a VM restart.

```sh
export DOCKER_HOST="unix://$HOME/.colima/default/docker.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE="/var/run/docker.sock"
export TESTCONTAINERS_HOST_OVERRIDE="$(colima list | awk '$1 == "default" && $2 == "Running" && $NF ~ /^[0-9.]+$/ {print $NF}')"
colima status
printf 'Testcontainers host %s\n' "$TESTCONTAINERS_HOST_OVERRIDE"
```

If the address is blank, check `colima list` before continuing. The default profile needs a reachable IP address. See the [Testcontainers Colima instructions](https://java.testcontainers.org/supported_docker_environment/#colima) for other configurations.

### What the tests cover

Expect 376 tests in a full `clean verify` run, with zero failures, errors or skips.

| Test class | Cases | Behaviour verified |
| --- | ---: | --- |
| `SkillbridgeApplicationTests` | 1 | The Spring application context loads. |
| `HealthControllerTest` | 1 | MockMvc receives HTTP 200 and the expected JSON from `GET /api/health`. |
| `DatabaseIntegrationTest` | 1 | Flyway records V1 through V3 in order and all ten application tables exist. |
| `DatabaseConstraintTest` | 20 | MySQL enforces keys, relationships, field checks and revision rules. The suite checks study limits and transaction rollback. |
| [AccountMappingTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/AccountMappingTest.java) | 1 | The account keeps its generated ID, normalised email and creation time after Hibernate reloads it. A direct SQL query checks the stored hash field. |
| [AccountRepositoryTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/AccountRepositoryTest.java) | 6 | Lookups by ID and email, missing accounts, email normalisation, existence checks across creation and deletion, and duplicate rejection. |
| [PasswordConfigurationTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/identity/PasswordConfigurationTest.java) | 3 | Check the Argon2id settings, column capacity, exact matching and independently salted encodings. |
| [RegistrationRulesTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/identity/RegistrationRulesTest.java) | 14 | Check email format and length, password boundaries, blank input and malformed Unicode. |
| [DuplicateEmailLogFilterTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/identity/DuplicateEmailLogFilterTest.java) | 4 | Check duplicate email warnings, attached SQL exceptions, unrelated diagnostics and logger scope. |
| [StudentRegistrationServiceTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/StudentRegistrationServiceTest.java) | 5 | Check committed rows, exact password matching, invalid input, duplicate protection, rollback, two competing requests and log privacy. |
| [ApiSecurityTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/identity/ApiSecurityTest.java) | 7 | Check anonymous token retrieval, missing and invalid headers, parameter rejection, route restrictions and JSON errors. |
| [AccountControllerTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/identity/AccountControllerTest.java) | 11 | Check the JSON contract, errors, media types, input types, redaction and rejection of client-supplied IDs. |
| [AccountRegistrationApiTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/AccountRegistrationApiTest.java) | 6 | Exercise the security filters, controller and service against MySQL. Check registration, password matching, duplicates, input validation and rejection of missing or cross-session tokens. |
| [SessionControllerTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/identity/SessionControllerTest.java) | 11 | Verify CSRF checks, JSON input, sign-in, session restoration, credential erasure and generic errors with a mock account repository. |
| [SessionApiTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/SessionApiTest.java) | 5 | Send HTTP requests to the embedded server. Check cookie rotation, failed login, logout, stale tokens and isolation between two students using MySQL. |
| [ProfileUpdateTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/profile/ProfileUpdateTest.java) | 10 | Validate revisions, optional education, skill names, aliases, Unicode and input limits. |
| [ProfileControllerTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/identity/ProfileControllerTest.java) | 12 | Check signed-in reads and writes, CSRF, ownership, JSON types, no-store responses and errors. |
| [ProfileApiTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/ProfileApiTest.java) | 8 | Exercise login, profile editing, student isolation, missing data, rollback and concurrent saves against MySQL. |
| [ProfileMappingTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/ProfileMappingTest.java) | 3 | The profile shares its account ID, loads education and distinct revisions, and can be removed without deleting the account. |
| [ProfileRepositoryTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/ProfileRepositoryTest.java) | 3 | Save and reload an empty profile, handle an account with no profile and retrieve distinct education summaries by student ID. |
| [JobUpdateTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/jobs/JobUpdateTest.java) | 10 | Check aliases, conflicting categories, manual entries, revisions, text limits and highlights. |
| [JobApiTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/JobApiTest.java) | 9 | Verify permissions, reads and replacements, session isolation and concurrent confirmations in MySQL. |
| [SkillMatcherTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/comparison/SkillMatcherTest.java) | 11 | Check aliases, distinct skills, rounding, manual names, empty results and ordering. |
| [SkillGapApiTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/SkillGapApiTest.java) | 7 | Check authentication, ownership, saved changes across sessions, response fields and unchanged revisions. |
| [JobSkillFinderTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/jobs/JobSkillFinderTest.java) | 9 | Check the catalogue, aliases, word boundaries, match order and text positions. |
| [JobSuggestionsControllerTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/identity/JobSuggestionsControllerTest.java) | 9 | Check authentication, CSRF, input limits and exact responses. |
| [ExerciseCatalogueTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/catalogue/ExerciseCatalogueTest.java) | 17 | Check isolated release validation, release lookup, exercise content, storage limits, dependency order, missing references, cycles and immutable data. |
| [ExerciseSelectorTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/planning/ExerciseSelectorTest.java) | 13 | Check missing skills, aliases, shared prerequisites, completed work, empty results and unsupported skills. |
| [SkillNameTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/catalogue/SkillNameTest.java) | 11 | Match the seven prototype aliases, preserve unknown names and reject blank names or overlong values. |
| [ProfileSkillIdTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/profile/ProfileSkillIdTest.java) | 3 | Compare composite keys, check hash-based set membership and require an assigned student ID. |
| [ProfileSkillRepositoryTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/ProfileSkillRepositoryTest.java) | 4 | Reload an alias, list one student's skills in key order, delete a single entry and reject duplicate inserts. |
| [StudyPlanSchedulerTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/planning/StudyPlanSchedulerTest.java) | 21 | Check priority, whole exercises, holds, day limits, missed days, completed work, deferrals and immutable previews. |
| [StudyWindowTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/planning/StudyWindowTest.java) | 13 | Check local deadlines, historical estimates, midnight boundaries, daylight saving, skipped dates and invalid inputs. |
| [StudyActivityTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/planning/StudyActivityTest.java) | 5 | Check empty weeks, local midnight, repeated hours, streaks across weeks and credits for archived exercises. |
| [StudyGoalTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/planning/StudyGoalTest.java) | 15 | Check role length, local dates, zones, daily limits and revision changes. |
| [StudyGoalRepositoryTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/StudyGoalRepositoryTest.java) | 5 | Reload a goal, handle a missing goal, keep students' edits separate, reject invalid changes and renew an expired goal. |
| [StudyGoalUpdateTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/planning/StudyGoalUpdateTest.java) | 11 | Validate dates, minutes, revisions, input types and field errors at local midnight. |
| [StudyGoalControllerTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/identity/StudyGoalControllerTest.java) | 11 | Check sign-in, CSRF, request shape, ownership, response fields and HTTP status. |
| [StudyGoalApiTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/StudyGoalApiTest.java) | 11 | Verify persistence across sessions, invalid edits, expired goals, student isolation, rollback, competing saves and the preview requirement. |
| [StudyPlanPersistenceTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/planning/StudyPlanPersistenceTest.java) | 21 | Reload plans, preserve credit, check ownership and constraints, roll back a failed approval and test competing writes. |
| [StudyPlanApiTest](../backend/src/test/java/io/github/hemantkarache/skillbridge/StudyPlanApiTest.java) | 28 | Exercise the four HTTP routes with real sessions, CSRF, approval conflicts, deferred work, missed days, completion retries, activity history and account isolation, catalogue failures and preview error reporting. |

For example, the database accepts 1 and 1,440 minutes per day and rejects 0 and 1,441. The [rollback test](../backend/src/test/java/io/github/hemantkarache/skillbridge/DatabaseConstraintTest.java) inserts an account and then attempts an invalid profile in the same transaction. Once the transaction ends, the test checks that no account remains for that email.

The container uses its own credentials. [Verify development account permissions](#verify-the-setup) separately.

## Account persistence

The [Account entity](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/Account.java) maps to the existing `accounts` table from Flyway V1. MySQL generates `student_id`. The constructor records `created_at` in UTC to microsecond precision and expects an already encoded password hash. Repository fixtures use placeholder strings. The [registration service](#student-registration) encodes real inputs before creating an account.

### Choosing a lookup method

The [AccountRepository](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/AccountRepository.java) interface extends `JpaRepository<Account, Long>`. Choose the method according to the input you have.

| Input | Find the account | Check whether it exists |
| --- | --- | --- |
| Generated student ID | `findById(id)` | `existsById(id)` |
| Email entered by a user | `findByEmail(email)` | `existsByEmail(email)` |
| Already normalised email key | `findByEmailKey(key)` | `existsByEmailKey(key)` |

The email helpers call `Account.normalizeEmail` before delegating to the key queries. For example, an account created with `Learner@Example.TEST` can be found with `findByEmail(" LEARNER@example.test ")`. Both inputs produce the key `learner@example.test`. A missing account gives `Optional.empty()` for a lookup and `false` for an existence check.

### Run the seven account tests

From `backend/`, use the same JDK and Docker settings as the [full suite](#run-the-tests). The [Surefire test filter](https://maven.apache.org/surefire/maven-surefire-plugin/examples/single-test.html) selects the two account test classes.

```sh
./mvnw -ntp '-Dtest=AccountMappingTest,AccountRepositoryTest' test
```

**Why MySQL error 1062 can appear in a passing run.** The duplicate test deliberately saves a second account with the same normalised email. MySQL enforces `uq_account_email`, and the test checks for error 1062. Verify that all six repository tests pass before treating this warning as expected.

## Student registration

[StudentRegistrationService](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/StudentRegistrationService.java) accepts an email and a password. On success, `register` returns the generated student ID. The [registration API](#registration-api) returns this ID. [Signing in](#student-sessions) is a separate operation.

1. [RegistrationRules](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/RegistrationRules.java) uses the same email key as the account repository. For example, ` Student+Lab@Example.TEST ` becomes `student+lab@example.test`. This version accepts unquoted ASCII addresses with a dotted domain, up to 64 characters before the `@` and 254 overall. Syntax checks cannot verify mailbox ownership.
2. A nonblank password must contain 15 to 128 Unicode code points. Leading and trailing spaces count. The service preserves case and spaces and rejects malformed Unicode. The minimum follows [NIST guidance for a password used alone](https://pages.nist.gov/800-63-4/sp800-63b.html). The upper bound is a project choice.
3. [PasswordConfiguration](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/PasswordConfiguration.java) supplies an Argon2id encoder. The service computes the salted hash before opening its transaction. Keep passwords and encoded values out of logs and API responses.
4. Spring's [TransactionTemplate](https://docs.spring.io/spring-framework/reference/data-access/transaction/programmatic.html) groups both writes. The account insert supplies the ID. [ProfileService](../backend/src/main/java/io/github/hemantkarache/skillbridge/profile/ProfileService.java) creates the empty profile in that same transaction. If the profile insert fails, the account rolls back. Skills and goals are added later.

### Duplicate registration

Two requests can arrive together. MySQL enforces `uq_account_email` on the normalised email. The service translates MySQL error 1062 for that specific key into `DuplicateEmailException`. Other database errors propagate. A failed attempt leaves the original credentials and profile intact.

[DuplicateEmailLogFilter](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/DuplicateEmailLogFilter.java) handles two messages from Hibernate’s `org.hibernate.orm.jdbc.error` logger that can contain the submitted email. It filters the MySQL duplicate detail for `uq_account_email` and the matching debug exception before Logback sends them to appenders. The separate error code 1062 and SQL state 23000 remain visible. Other constraints still report their errors.

Use fictional addresses for testing. The filter covers the application’s Hibernate JDBC errors with the current driver. Database server logs, request bodies and SQL parameter tracing are outside its scope. Keep sensitive request and parameter logging disabled.

### Run the registration tests

From `backend/`, the first command runs 21 password, validation and logging tests without Docker. The second uses the [Docker setup](#run-the-tests) to run five MySQL tests.

```sh
./mvnw -ntp '-Dtest=PasswordConfigurationTest,RegistrationRulesTest,DuplicateEmailLogFilterTest' test
./mvnw -ntp -Dtest=StudentRegistrationServiceTest test
```

The service tests inspect committed data in `skillbridge_test` outside a test transaction. One test deliberately violates `ck_profiles_revs` after observing the inserted account. It then checks that the account has disappeared. Another starts two requests for one email and checks that one account and one profile remain with the hash of the winning password. The sequential and concurrent duplicate tests check for the error code and SQL state and fail if the captured logs contain the test address, password or Argon2id hash. The tests clean up their own rows.

## Browser security

The [security configuration](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/ApiSecurityConfiguration.java) defines the following routes. A public route can still require a cross-site request forgery (CSRF) token.

| Request | Expected behaviour |
| --- | --- |
| `GET /api/health` | Return HTTP 200 without starting a session. |
| `GET /api/csrf` | Start a session or reuse the current one and return the header name and masked token with `Cache-Control: no-store`. |
| `POST /api/accounts` | Check the token against the session before validating the registration JSON. |
| `POST /api/session` | Check the token and verify the email and password. |
| `GET /api/session` | Return the signed-in student's ID or HTTP 401. |
| `DELETE /api/session` | Check the token, invalidate the session and expire the cookie. |
| `GET /api/me/profile` | Return the signed-in student's education, skills and revisions. |
| `PUT /api/me/profile` | Require sign-in, a CSRF header and the current profile revision to save a [complete profile](#student-profile-api). |
| `GET /api/me/goal` | Read the signed-in student's [study goal](#study-goal-api) or an empty form at revision zero. |
| `PUT /api/me/goal` | Require sign-in, a CSRF header and the current goal revision to create or update the goal. |
| `GET /api/me/job` | Return the signed-in student's [confirmed job](#confirmed-job-api) or an empty result. |
| `PUT /api/me/job` | Confirm the posting and classified skills with a CSRF header and the latest job revision. |
| `GET /api/me/skill-gap` | [Compare confirmed requirements](#skill-gap-api) with the signed-in student's saved skills. |
| `POST /api/me/job/suggestions` | Require sign-in and a CSRF header to [find skills in a posting](#job-skill-suggestions). |
| `GET /api/me/plan` | Read the signed-in student's [approved plan](#study-plan-api) without moving tasks. |
| `POST /api/me/plan/preview` | Preview a new schedule or revise pending work. |
| `PUT /api/me/plan` | Approve a preview from this session. |
| `PUT /api/me/plan/tasks/{taskId}/completion` | Record one completion or return the original receipt. |

The API has no login page, HTTP Basic prompt or generated development user. Unlisted GET requests return HTTP 404. Spring Security can reject a state-changing request with HTTP 403 before it checks the route.

### Register from the browser

1. Request [the token](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/CsrfController.java) from the same origin as the API. The browser stores the session cookie. The JSON contains `headerName` and `token`. Keep this response in memory and out of URLs and logs.
2. Send the registration JSON with the returned header name and value. Use the same browser session for both requests. A [header check](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/HeaderCsrfTokenHandler.java) prevents a URL or form parameter from replacing the header. Spring Security handles masking and validation.
3. If the session expires, fetch a new token and let the student resubmit. [Refresh the token](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html) after each successful login or logout.

This example runs in a page served by the backend's origin. It accepts values from a registration form. The separate HTML prototype uses sample data.

```js
async function register(email, password) {
  const csrf = await fetch("/api/csrf", { cache: "no-store" });
  if (!csrf.ok) throw new Error("Could not prepare registration");
  const { headerName, token } = await csrf.json();

  return fetch("/api/accounts", {
    method: "POST",
    headers: { "Content-Type": "application/json", [headerName]: token },
    body: JSON.stringify({ email, password })
  });
}
```

The [default settings](../backend/src/main/resources/application.properties) require a secure, HttpOnly session cookie with `SameSite=Lax`. The server tracks sessions only by cookie. The `dev` section in the same file binds the server to `127.0.0.1` and permits local HTTP. Keep this profile local. Use HTTPS in deployment and use the same host for both requests. A cookie for `localhost` will not accompany a request to `127.0.0.1`.


## Registration API

Follow the [two-request flow](#register-from-the-browser). Send `POST /api/accounts` with the session cookie, `X-CSRF-TOKEN` and `Content-Type: application/json`. The [controller](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/AccountController.java) passes both strings to the registration service. The [request object](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/CredentialsRequest.java) rejects extra fields such as `studentId`. The server assigns the ID. Registration leaves the current sign-in state unchanged.

### Example request and response

This example uses fictional data. Sending it to a running development server creates persistent rows. Use the automated tests below to try registration in a temporary database.

```json
{
  "email": " Learner@Example.TEST ",
  "password": "Fictional sample phrase for a local test"
}
```

On success, the service stores `learner@example.test` and a salted password hash. The profile uses the same generated ID. An example HTTP 201 response follows.

```json
{"studentId":42}
```

### Handling failures

The client can choose a helpful message using the error code. For example, `{"code":"INVALID_PASSWORD"}` tells the form to highlight the password field. The controller keeps submitted values and exception details out of these responses.

| HTTP status | Code or cause | What to do |
| --- | --- | --- |
| 400 | `INVALID_REQUEST` | Send a JSON object with only `email` and `password`, both strings. |
| 400 | `INVALID_EMAIL` | Check the [email rules](#student-registration). |
| 400 | `INVALID_PASSWORD` | Supply a nonblank password of 15 to 128 Unicode code points. |
| 403 | `INVALID_CSRF_TOKEN` | Fetch a fresh token and send it in the header with the matching session cookie. |
| 409 | `REGISTRATION_CONFLICT` | The normalised address is already registered. The original account stays unchanged. |
| 415 | Unsupported request format | Set `Content-Type` to `application/json`. |
| 406 | Unsupported response format | Allow `application/json` in the `Accept` header. |

**Local development only.** A different response for duplicates can reveal which email addresses have accounts. See the [duplicate registration log checks](#duplicate-registration) and use fictional addresses locally. Before public deployment, review [OWASP guidance on registration responses](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html#authentication-responses), address logging and abuse controls, and review the [remaining deployment requirements](SkillBridge-AI-System-Architecture.md#7-privacy-and-recovery).

### Run the API tests

From `backend/`, the first command runs 19 web tests covering registration, security and health without Docker. The second runs six tests against the temporary MySQL database with the [Docker setup](#run-the-tests) active. Neither requires a running development server.

```sh
./mvnw -ntp '-Dtest=ApiSecurityTest,AccountControllerTest,HealthControllerTest' test
./mvnw -ntp -Dtest=AccountRegistrationApiTest test
```

## Student sessions

Use the same origin for every request. Let the browser manage the HttpOnly `JSESSIONID` cookie. Keep the CSRF token in memory and send it in `X-CSRF-TOKEN` on POST, PUT and DELETE. Keep passwords, cookies and tokens out of logs, `localStorage` and `sessionStorage`.

1. **Sign in.** Fetch `GET /api/csrf`, then send `POST /api/session` with the header, cookie and the same JSON fields as [registration](#registration-api). Send the password exactly as entered, including spaces. A successful response is HTTP 200 with only the student ID, for example `{"studentId":42}`. The server changes the session ID and clears the old CSRF token. Fetch `GET /api/csrf` again before the next write.
2. **Restore after a reload.** Call `GET /api/session` with the cookie. HTTP 200 gives the same student ID. HTTP 401 means the browser should show the sign-in form. The server keeps sessions in memory with a 30-minute idle timeout. Restarting the server ends the sessions. Accounts and profiles remain in MySQL.
3. **Sign out.** Send `DELETE /api/session` with the current cookie and CSRF header. Spring Security returns HTTP 204 with no body and expires the cookie. An anonymous session with a valid token can also sign out. Clear the displayed student data and fetch a fresh token before another registration or login.

The [login controller](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/SessionController.java) passes the normalised email key and exact password to the [authentication provider](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/StudentAuthenticationConfiguration.java). It checks the existing Argon2id hash. Spring Security erases the credentials before the controller saves the [security context](https://docs.spring.io/spring-security/reference/servlet/authentication/session-management.html). Private endpoints should use the [authenticated student ID](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/StudentPrincipal.java). A student ID supplied by a client cannot establish identity.

### Session errors

| HTTP | Code | Client action |
| --- | --- | --- |
| 400 | `INVALID_REQUEST` | Send a JSON object with exactly two string fields, `email` and `password`. |
| 401 | `INVALID_CREDENTIALS` | Ask the student to check both fields. Unknown addresses and wrong passwords receive the same response. |
| 401 | `AUTHENTICATION_REQUIRED` | Show the sign-in form. |
| 403 | `INVALID_CSRF_TOKEN` | Fetch a fresh token for this browser session. Let the student retry. |
| 409 | `ALREADY_SIGNED_IN` | Sign out before logging into another account. |
| 503 | `AUTHENTICATION_UNAVAILABLE` | Try again later. |

The 401 responses use the project-specific `WWW-Authenticate: Session realm="SkillBridge"` challenge. The browser sends the cookie automatically. Session responses use `Cache-Control: no-store`. Use `Content-Type: application/json` for sign-in and accept JSON responses.

**Local development only.** The API has no login rate limit yet. Before public access, add abuse controls and review the [registration disclosure risks](#registration-api).

### Run the session tests

From `backend/`, run the controller tests without Docker. The second command needs the [Docker setup](#run-the-tests). It starts a server on a random loopback port and a separate disposable MySQL container. The test closes this context after the class finishes. No development server or real student credentials are needed.

```sh
./mvnw -ntp -Dtest=SessionControllerTest test
./mvnw -ntp -Dtest=SessionApiTest test
```

## Student profile API

[Sign in](#student-sessions) and use the same session cookie for both calls to [`/api/me/profile`](../backend/src/main/java/io/github/hemantkarache/skillbridge/profile/ProfileController.java). The session determines the student. Both methods reject query strings. Leave student IDs and account details out of the JSON.

**Read.** Call `GET /api/me/profile`. A newly registered student receives HTTP 200 with the following body.

```json
{"education":null,"skills":[],"profileRev":0,"skillRev":0}
```

**Save.** Send `PUT /api/me/profile` with `Content-Type: application/json` and the current `X-CSRF-TOKEN` header. Fetch a new token after login. Send all three fields below, using the `profileRev` you last read.

```json
{"education":"BE Computer Engineering","skills":["React.js","Java","react"],"profileRev":0}
```

**Result.** HTTP 200 returns the saved profile. Both successful methods set `Cache-Control: no-store`. The response lists skills by matching key. The first spelling of each equivalent name wins within the request.

```json
{"education":"BE Computer Engineering","skills":["Java","React.js"],"profileRev":1,"skillRev":1}
```

The [input rules](../backend/src/main/java/io/github/hemantkarache/skillbridge/profile/ProfileUpdate.java) require a complete replacement. Send `null` or blank text to clear education. Send `[]` to clear skills. Omitting one skill removes it. Study goals are separate.

| HTTP | Code | What to do |
| --- | --- | --- |
| 400 | `INVALID_REQUEST` | Send valid JSON with exactly the three input fields and no query string. Omit `skillRev`. |
| 400 | `INVALID_REVISION` | Send `profileRev` as a non-negative integer from the latest response. |
| 400 | `INVALID_EDUCATION` | Use null or a single line of text up to 400 Unicode code points after trimming. |
| 400 | `INVALID_SKILLS` | Send up to 100 strings before merging duplicates. Each [skill name](#profile-skills) must be nonblank and fit its length limits. |
| 401 | `AUTHENTICATION_REQUIRED` | Sign in again. |
| 403 | `INVALID_CSRF_TOKEN` | Fetch a token for the current session and let the student retry. |
| 404 | `PROFILE_NOT_FOUND` | Check the account and initial profile. A save cannot create a missing profile. |
| 409 | `PROFILE_CONFLICT` | Keep the draft, reload the latest profile and let the student reconcile the edits before saving again. |

The [service](../backend/src/main/java/io/github/hemantkarache/skillbridge/profile/ProfileService.java) starts each save by [locking the account row](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/StudentAccountLock.java) in MySQL. It checks the revision while holding the lock, then saves education, skills and counters together. A stale request always fails, even when the submitted values match.

A changed save increments `profileRev` once. Only a change to the set of matching keys also increments `skillRev`. For example, changing `React.js` to `React` changes the spelling and leaves `skillRev` alone. Reordering the same names changes neither counter. Use the revisions from the successful response for the next edit.

Run these tests from `backend/`. The second command needs Docker.

```sh
./mvnw -ntp '-Dtest=ProfileUpdateTest,ProfileControllerTest,ApiSecurityTest,SessionControllerTest' test
./mvnw -ntp -Dtest=ProfileApiTest test
```

## Profile persistence

The [Profile entity](../backend/src/main/java/io/github/hemantkarache/skillbridge/profile/Profile.java) maps to the existing `profiles` table. Flyway V1 defines `profiles.student_id` as both the primary key and a foreign key to `accounts.student_id`. Each account can have at most one profile. The required `@OneToOne` association uses `@MapsId` so Hibernate takes the ID from the associated account.

To create an empty profile, save the account first, then call `profiles.save(new Profile(account))` in the same transaction. The new profile starts with `education` set to `null` and both revision counters at zero. Registration supplies this initial profile. The [database design](SkillBridge-AI-Database-Design.md#change-a-profile-or-job) explains when edits advance each counter.

[ProfileRepository](../backend/src/main/java/io/github/hemantkarache/skillbridge/profile/ProfileRepository.java) inherits `findById(studentId)` and `existsById(studentId)` from Spring Data. If the account exists but its profile is missing, these return `Optional.empty()` and `false`. The two-student test checks that each ID retrieves the correct row. The [profile API](#student-profile-api) takes the student ID from the authenticated session.

### Run the six profile tests

From `backend/`, use the [same Docker and JDK settings](#run-the-tests) as the full suite.

```sh
./mvnw -ntp '-Dtest=ProfileMappingTest,ProfileRepositoryTest' test
```

## Profile skills

Each [ProfileSkill](../backend/src/main/java/io/github/hemantkarache/skillbridge/profile/ProfileSkill.java) belongs to one saved profile. Its [composite ID](../backend/src/main/java/io/github/hemantkarache/skillbridge/profile/ProfileSkillId.java) combines the profile's student ID and a skill key. Two students can both list Java. Each can have only one row with the key `java`. Flyway V1 already defines this primary key and the foreign key to `profiles`.

[SkillName](../backend/src/main/java/io/github/hemantkarache/skillbridge/catalogue/SkillName.java) trims outer whitespace, keeps the entered spelling and lowercases the matching key with `Locale.ROOT`. It resolves the seven full-name aliases in the prototype. Unknown names retain their full lowercased spelling. The limits are 160 Unicode code points for the entered name and 200 for the final key.

| Input | Stored spelling | Matching key |
| --- | --- | --- |
| ` React.js ` | `React.js` | `react` |
| `JS` | `JS` | `javascript` |
| `Java` | `Java` | `java` |
| `C++` | `C++` | `c++` |

Use [ProfileSkillRepository](../backend/src/main/java/io/github/hemantkarache/skillbridge/profile/ProfileSkillRepository.java) with the student's ID. For example, given a repository named `skills` and a `Long studentId`, these calls look up an alias and list the student's skills in key order.

```java
var id = ProfileSkillId.forName(studentId, "React.js");
var match = skills.findById(id);
var allSkills = skills.findAllByStudentId(studentId);
```

A new entity already has its composite ID. `Persistable.isNew()` tells Spring Data to insert it. A second insert with the same key will fail instead of overwriting the existing spelling. The duplicate test deliberately triggers MySQL error 1062. The [profile service](#student-profile-api) combines equivalent inputs before saving, uses the signed-in student's ID and updates the [revision counters](SkillBridge-AI-Database-Design.md#change-a-profile-or-job) in one transaction.

### Run the skill tests

From `backend/` with Java 21, run the 14 unit cases without Docker.

```sh
./mvnw -ntp '-Dtest=SkillNameTest,ProfileSkillIdTest' test
```

With the [Docker setup](#run-the-tests) active, run the four MySQL cases.

```sh
./mvnw -ntp -Dtest=ProfileSkillRepositoryTest test
```

## Study goal API

[Sign in](#student-sessions) before calling [`/api/me/goal`](../backend/src/main/java/io/github/hemantkarache/skillbridge/planning/StudyGoalController.java). The session selects the student. Both methods reject query strings and return `Cache-Control: no-store`. Editing a goal leaves the student's education, skills and profile revisions alone.

### Read the current goal

Call `GET /api/me/goal`. Before the first save, HTTP 200 returns this empty form. Reading it creates no row in MySQL.

```json
{"targetRole":null,"deadline":null,"dailyMinutes":null,"timeZone":null,"goalRev":0}
```

A saved goal returns the same five fields with their saved values. If the deadline has passed, keep showing the saved settings and ask for a new deadline on the next edit.

### Create or replace the goal

Send `PUT /api/me/goal` with the same session cookie, a fresh `X-CSRF-TOKEN` after login and `Content-Type: application/json`. Include [all five fields](../backend/src/main/java/io/github/hemantkarache/skillbridge/planning/StudyGoalUpdate.java). Use the revision from the last read or successful save. Choose a date that is still current in the specified time zone.

```json
{"targetRole":" Java Developer ","deadline":"2027-06-30","dailyMinutes":120,"timeZone":"Asia/Kolkata","goalRev":0}
```

The first save returns HTTP 201. Later saves return HTTP 200. Both return the stored values, including the revision for the next edit.

```json
{"targetRole":"Java Developer","deadline":"2027-06-30","dailyMinutes":120,"timeZone":"Asia/Kolkata","goalRev":1}
```

| Field | Rule |
| --- | --- |
| `targetRole` | A nonblank single line of up to 160 Unicode code points after trimming. |
| `deadline` | A real date in `YYYY-MM-DD` format, today or later in the proposed time zone. The deadline counts as a study day. |
| `dailyMinutes` | An integer from 1 through 1,440. Send a JSON number without a decimal point. |
| `timeZone` | A Java zone ID of at most 64 characters, for example `Asia/Kolkata` or `UTC`. |
| `goalRev` | Zero for the first save. For an edit, send the latest saved revision as a whole JSON number. |

### Handle a rejected save

A past date and a zero budget produce HTTP 400 with the following response. Mark both fields and keep the draft. The previously saved goal stays intact.

```json
{"code":"INVALID_GOAL","fields":["deadline","dailyMinutes"]}
```

| HTTP | Code | What to do |
| --- | --- | --- |
| 400 | `INVALID_REQUEST` | Send a JSON object with all five keys, no extra fields and no query string. |
| 400 | `INVALID_REVISION` | Send the last known revision as a non-negative integer. |
| 400 | `INVALID_GOAL` | Highlight the listed fields. If the zone is invalid, correct it before checking the local date. |
| 401 | `AUTHENTICATION_REQUIRED` | Sign in again. |
| 403 | `INVALID_CSRF_TOKEN` | Fetch the token for the current session and let the student retry. |
| 404 | `ACCOUNT_NOT_FOUND` | The save could not find the account. Check the session before retrying. |
| 409 | `GOAL_CONFLICT` | Reload the saved goal, keep the draft and let the student resolve the differences. |
| 409 | `PLAN_PREVIEW_REQUIRED` | The student already has an approved plan. Change time settings through plan preview and approval. |

For example, two tabs may both read revision 0. The first tab saves a goal at revision 1. The second tab receives HTTP 409 even if it submits the same values. A repeat with the **current** revision and unchanged values keeps that revision.

## Study goals

[StudyGoal](../backend/src/main/java/io/github/hemantkarache/skillbridge/planning/StudyGoal.java) belongs to the `planning` package. Flyway V1 makes `study_goals.student_id` both the primary key and a foreign key to `accounts`. An account can have zero or one goal. [StudyGoalRepository](../backend/src/main/java/io/github/hemantkarache/skillbridge/planning/StudyGoalRepository.java) returns `Optional.empty()` from `findById(studentId)` until the student sets a goal.

Use `StudyGoal.create` for a first goal. For example, given a saved `account`, a `Clock clock` and a repository named `goals`, this creates a goal in a transaction with a week of study days, including today.

```java
String zone = "Asia/Kolkata";
LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(zone)));
StudyGoal goal = StudyGoal.create(account, "Java Developer", today.plusDays(6), 120, zone, clock);
goals.save(goal);
```

- The target role must contain text and fit within 160 Unicode code points after trimming. The daily budget is 1 to 1,440 whole minutes.
- The clock supplies the instant. The student's chosen time zone determines today's date. At 18:30 UTC on 31 May it is already 1 June in Kolkata, so a new deadline of 31 May is too early there. An expired goal stays readable.
- A goal starts at revision 1. Call `revise` once with all proposed values on the loaded goal. Changing several fields together advances the revision once. A valid unchanged proposal leaves it alone. An invalid edit leaves every saved value intact.

The [goal service](../backend/src/main/java/io/github/hemantkarache/skillbridge/planning/StudyGoalService.java) first [locks the account](../backend/src/main/java/io/github/hemantkarache/skillbridge/identity/StudentAccountLock.java) in the save transaction. This coordinates even the first save, when no goal exists to lock. The service checks the revision while holding the lock, validates the proposal and commits the settings and revision together. A student without an approved plan can still change any setting. Once a plan exists, only [plan approval](#saved-study-plans) can change the deadline, daily limit or zone. An unchanged save still succeeds.

### Run the study goal tests

From `backend/`, run the 37 domain, input and controller cases with Java 21. The second command runs the 16 MySQL cases with the [Docker setup](#run-the-tests) active.

```sh
./mvnw -ntp '-Dtest=StudyGoalTest,StudyGoalUpdateTest,StudyGoalControllerTest' test
./mvnw -ntp '-Dtest=StudyGoalRepositoryTest,StudyGoalApiTest' test
```

## Job skill suggestions

After [sign-in](#student-sessions), send `POST /api/me/job/suggestions` with the session cookie, the current `X-CSRF-TOKEN` header and `Content-Type: application/json`. The [controller](../backend/src/main/java/io/github/hemantkarache/skillbridge/jobs/JobSuggestionsController.java) accepts one string field and no query parameters.

```json
{"description":"React.js, React and SQL"}
```

HTTP 200 returns one entry per skill in order of first mention. Use `description.slice(start, end)` on the original string. Offsets count UTF-16 code units and exclude the end position.

```json
{"skills":[{"name":"React","start":0,"end":8},{"name":"SQL","start":20,"end":23}]}
```

The [finder](../backend/src/main/java/io/github/hemantkarache/skillbridge/jobs/JobSkillFinder.java) recognises [25 names and seven aliases](../backend/src/main/java/io/github/hemantkarache/skillbridge/catalogue/SkillCatalogue.java). It accepts varied case and whitespace between words. Bare REST must be uppercase to avoid matching phrases like “the rest of the team”. A posting with no matches returns `{"skills":[]}`. The student decides which suggestions belong in the list and which are required. The finder uses no external service and stores no job data. Responses use `Cache-Control: no-store`.

- HTTP 400 `INVALID_REQUEST` covers malformed input, unexpected fields and query strings.
- HTTP 400 `INVALID_DESCRIPTION` covers blank text, over 20,000 Unicode code points, unpaired surrogates and control characters other than tabs, carriage returns and line feeds.
- HTTP 403 `INVALID_CSRF_TOKEN` covers a missing or invalid token. A valid token without a signed-in session returns HTTP 401 `AUTHENTICATION_REQUIRED`.

From `backend/`, run the focused tests without a database.

```sh
./mvnw -ntp '-Dtest=SkillNameTest,JobSkillFinderTest,JobSuggestionsControllerTest,ApiSecurityTest' test
```

## Confirmed job API

Sign in and read `GET /api/me/job`. A student with no confirmed posting gets HTTP 200 and `{"description":null,"skills":[],"jobRev":0}`. Reading and finding suggestions create no job rows. Only an explicit confirmation saves the posting.

To confirm, send `PUT /api/me/job` with the session cookie, the current `X-CSRF-TOKEN` header and `Content-Type: application/json`. For example, a student can remove an irrelevant mention of SQL and add a manual GraphQL requirement.

```json
{
  "description": "Use React.js to display data. SQL is optional.",
  "skills": [
    { "name": "React", "importance": "REQUIRED" },
    { "name": "GraphQL", "importance": "PREFERRED" }
  ],
  "jobRev": 0
}
```

- The session identifies the student. Query strings and extra JSON fields, including ownership and highlight offsets, are invalid. Use the [suggestion text limits](#job-skill-suggestions) and 1 to 100 skill entries with a visible, single-line name up to 160 code points. Each category must be `REQUIRED` or `PREFERRED`. An all-preferred job is valid.
- The server uses the same [skill keys](../backend/src/main/java/io/github/hemantkarache/skillbridge/catalogue/SkillName.java) as the profile. Equal keys with the same importance retain the first spelling after trimming. Conflicting categories for equivalent names return HTTP 400 `CONFLICTING_IMPORTANCE`. Other validation errors use `INVALID_DESCRIPTION`, `INVALID_REVISION`, `INVALID_REQUIREMENTS` or `INVALID_REQUEST`.
- The first confirmation returns HTTP 201 with `jobRev` 1. Later writes return HTTP 200. Use the revision from the latest reviewed response. Changing the description, spelling, set of skills or importance increments it once. Reordering the same entries leaves the revision and confirmation time unchanged.
- Read and save responses include the full job with `start` and `end` added to each skill. Retained matches appear in posting order with UTF-16 offsets and an exclusive end. Other entries follow in key order with both offsets null. The example returns the React range from 0 to 8 and null offsets for GraphQL. Responses use `Cache-Control: no-store`.
- The [service](../backend/src/main/java/io/github/hemantkarache/skillbridge/jobs/JobService.java) locks the account before checking the revision. It writes the posting, UTC confirmation time and replacement requirements in one transaction. A stale save returns HTTP 409 `JOB_CONFLICT`. Fetch the latest job and let the student choose a version before another write. Never retry an uncertain save automatically.

Run the first command from `backend/` with Java 21. The second needs the [Docker setup](#run-the-tests).

```sh
./mvnw -ntp '-Dtest=JobUpdateTest,SkillNameTest,JobSkillFinderTest,JobSuggestionsControllerTest,ApiSecurityTest' test
./mvnw -ntp '-Dtest=JobApiTest,DatabaseIntegrationTest' test
```

## Skill gap API

After sign-in, send `GET /api/me/skill-gap` with the session cookie and no query string. The server derives the student ID from the session. It returns HTTP 401 for a missing session and HTTP 400 `INVALID_REQUEST` for a signed-in request with query parameters. Responses use `Cache-Control: no-store`.

For example, a profile lists JavaScript and React.js. The confirmed job requires Java and React and lists Git as preferred. The API responds with HTTP 200 and the following JSON.

```json
{
  "matchedRequired": ["React"],
  "missingRequired": ["Java"],
  "preferred": ["Git"],
  "matchedCount": 1,
  "requiredCount": 2,
  "coveragePercent": 50
}
```

[ComparisonService](../backend/src/main/java/io/github/hemantkarache/skillbridge/comparison/ComparisonService.java) reads both sets of skills in a single read-only transaction with repeatable read isolation. Each request uses the last committed profile and confirmed job visible to that snapshot. The response omits education, job text and identifiers. This read needs only the existing V2 permissions and leaves revisions unchanged.

[SkillMatcher](../backend/src/main/java/io/github/hemantkarache/skillbridge/comparison/SkillMatcher.java) compares distinct keys using the shared catalogue. Each group uses the confirmed spelling in key order. Unknown manual entries can match by key. Coverage is the matched count divided by the required count, expressed as a whole percentage with halves rounded up. Preferred skills and extra profile skills never affect it.

| Saved inputs | Result |
| --- | --- |
| No confirmed job | All three lists empty, both counts zero and `coveragePercent` null |
| Only preferred skills | Preferred names retained, both counts zero and `coveragePercent` null |
| At least one required skill and no profile skills | Every required skill missing and 0% coverage |
| Every required skill matched | Empty missing list and 100% coverage |

Run the matcher tests from `backend/` with Java 21. The API tests also need the [Docker setup](#run-the-tests).

```sh
./mvnw -ntp '-Dtest=SkillMatcherTest,SkillNameTest' test
./mvnw -ntp '-Dtest=SkillGapApiTest,JobApiTest,ProfileApiTest' test
```

## Exercise catalogue

The [first release](../backend/src/main/java/io/github/hemantkarache/skillbridge/catalogue/ExerciseReleases.java), `exercises-1`, ships with the backend. It covers all 25 recognised skills with 27 exercises. A student can still confirm a skill outside that list. This stage adds pure Java selection rules. It changes no endpoints, tables or permissions.

From `backend/`, run the focused tests with JDK 21. These two classes need neither Docker nor a running application.

```sh
./mvnw -ntp -Dtest=ExerciseCatalogueTest,ExerciseSelectorTest test
```

Expect 30 tests. The [reference scenario](SkillBridge-AI-SRS.md#6-reference-scenario-for-the-first-demo) demonstrates why an exercise can appear in more than one path.

| Exercise | Prerequisites | Minutes |
| --- | --- | ---: |
| A · Review HTTP and REST | None | 60 |
| B · Build a Spring Boot endpoint | A | 60 |
| C · Handle an unknown skill | B | 60 |
| D · Display skills in React | B | 60 |
| E · Handle an error in React | C and D | 60 |

[ExerciseSelector](../backend/src/main/java/io/github/hemantkarache/skillbridge/planning/ExerciseSelector.java) takes the saved comparison and the student's completed exercise keys. With REST APIs, Spring Boot and React missing, it selects A through E once each. B supplies the endpoint for both C and D. If A and B are complete, the result retains them as completed with 180 minutes still pending. With only REST API missing, the result is just A. Docker as a preferred skill adds no work.

- Select by missing required skill, using the same aliases as the comparison. A job with no required skills needs review. Full coverage produces an empty selection.
- Follow prerequisites by exercise key. An existing skill on a profile does not prove that the student has already built a particular exercise's output. A recorded completion satisfies that exercise and stops expansion along that path.
- Keep unrecognised gaps such as GraphQL in the student's wording. Keep a 90-minute exercise whole even if the daily limit is 60 minutes.
- [ExerciseCatalogue](../backend/src/main/java/io/github/hemantkarache/skillbridge/catalogue/ExerciseCatalogue.java) validates the whole release. It orders prerequisites first and breaks ties by published position. A cycle reports every blocked key, including downstream tasks. Selection never writes to the database.

Keep published releases immutable. When changing an estimate, title, prerequisite or order, add a new revision and retain the old one for [saved plans and completions](SkillBridge-AI-Database-Design.md). Reuse a key only for the same learning objective. Each [exercise](../backend/src/main/java/io/github/hemantkarache/skillbridge/catalogue/Exercise.java) needs a canonical skill, a title, a reason, a whole-minute estimate and a completion check.

Each [release](../backend/src/main/java/io/github/hemantkarache/skillbridge/catalogue/ExerciseRelease.java) validates its exercises independently. When publishing a new release, keep previous revisions in `ExerciseReleases.forRevision` and point `CURRENT` at the new release. Keep its revision label available even if validation fails. A saved plan compares that label with its own revision and loads its exercises from the archived release. It remains readable and can record completions while a new release is invalid.

## Study plan scheduling

The [scheduler](../backend/src/main/java/io/github/hemantkarache/skillbridge/planning/StudyPlanScheduler.java) calculates an immutable [schedule](../backend/src/main/java/io/github/hemantkarache/skillbridge/planning/StudySchedule.java) in memory. The [study plan API](#study-plan-api) calls it for previews and approvals. The Study plan screen still shows the example.

From `backend/`, run the scheduling, activity, goal and catalogue tests with Java 21. The seven classes run without Docker.

```sh
./mvnw -ntp '-Dtest=StudyPlanSchedulerTest,StudyWindowTest,StudyActivityTest,StudyGoalTest,StudyGoalUpdateTest,ExerciseSelectorTest,ExerciseCatalogueTest' test
```

Expect 95 cases, including 39 scheduling, calendar and study activity tests.

### Calculate a preview

1. Create a scheduler for one student with the catalogue, proposed study goal, completion history keyed by exercise ID and a clock. [StudyWindow](../backend/src/main/java/io/github/hemantkarache/skillbridge/planning/StudyWindow.java) shares validation with goal saves. It reads the clock once in the proposed zone. A past deadline requires a new date.
2. Call `preview` with the current skill comparison for an initial plan or after a skill or job change. For a time change or missed day, call `reschedule` with the previous schedule and its catalogue release. This keeps membership and selection reasons, including completed prerequisites. Supply the full set of desired deferrals on each call. Only pending tasks in that plan can be deferred.
3. The daily limit applies through the deadline, inclusive. Today's budget subtracts recorded minutes for all completions from local midnight up to, but excluding, the next local midnight. Even a task removed from the plan still counts against today's limit. The remaining budget cannot fall below zero.
4. Each day takes the first ready exercise in published order that fits in the remaining minutes. After each placement, earlier entries can become eligible again. A short independent exercise can fill time that a longer one cannot use. This greedy rule may leave unused time.
5. Read today's scheduled and available minutes, followed by future dates with work. Use `dayOn` to inspect any other date in the window without allocating every unused day. `movesFrom` identifies tasks assigned to different dates in both schedules. Review unscheduled work separately. Discarding a preview leaves the previous schedule intact.

| Reason | Meaning |
| --- | --- |
| `DEFERRED` | The student explicitly set the exercise aside. It remains incomplete. |
| `BLOCKED` | One or more direct prerequisites could not be scheduled. The result lists their keys. |
| `TOO_LONG` | The exercise exceeds even a full day's budget. |
| `NO_TIME` | The exercise fits a full day, but no eligible slot remains before or on the deadline. |

Reasons use the precedence shown above. Missing skills without exercises stay in the selection's separate gap list and add no tasks to the progress count.

### Reproduce a missed day

For the [five reference exercises](#exercise-catalogue), day 1 contains A and B, day 2 contains C and D, and day 3 contains E. Each day allows 120 minutes. After completing A and B and missing day 2, a preview on day 3 moves C and D to that day and holds E with `NO_TIME`. Increasing the budget to 180 minutes fits C, D and E in order. Both previews retain the two completions and leave skill coverage unchanged.

## Saved study plans

[StudyPlanService](../backend/src/main/java/io/github/hemantkarache/skillbridge/planning/StudyPlanService.java) handles [plan requests](#study-plan-api) in a transaction. The sample Study plan page makes no writes. Running the migration creates empty tables and leaves existing student records in place.

1. Read a saved plan without rescheduling it, even after its deadline. Each task uses the release recorded at approval. Check `needsReview` to see if the skill set, goal, job or catalogue has changed.
2. Preview against one consistent snapshot. Supply a proposed goal or reuse the saved goal, and supply the full set of deferrals. A student needs a goal and a confirmed job with at least one required skill. Closing the preview writes nothing.
3. Approve under the same account lock used by profile, goal and job writes. A changed input revision, new approval, completion or local calendar day invalidates the preview. Recalculate from saved inputs before writing. Commit settings, revisions, ordered task slots and unsupported gaps together.
4. Credit a current task once. A retry returns the original UTC time and estimate. Replacing the plan keeps completion history, even if no exercises remain. Progress counts only current tasks with matching completions. Profile skills stay unchanged.

For example, if two tabs approve the same preview, one saves it. The other receives `PLAN_CONFLICT` and needs a new preview. If two tabs complete the same task, they both receive the same completion and the progress revision advances once.

### Test plan storage

Run this from `backend/` with [Docker available](#run-the-tests). These 33 cases use disposable MySQL databases. Leave the development server stopped until its accounts have the grants below.

```sh
./mvnw -ntp '-Dtest=DatabaseIntegrationTest,StudyPlanPersistenceTest,StudyGoalApiTest' test
```

## Study plan API

[Sign in](#student-sessions) and keep the session cookie. For every POST and PUT, send JSON with `Content-Type: application/json` and the current `X-CSRF-TOKEN` header. The [controller](../backend/src/main/java/io/github/hemantkarache/skillbridge/planning/StudyPlanController.java) takes the owner from the session and rejects query strings. Plan responses use `Cache-Control: no-store`. These routes use the existing V3 tables. The [React study plan](../frontend/README.md#use-your-study-plan) uses these routes for signed-in students. Guests can explore a read-only sample.

### Preview, approve and complete

1. Read `GET /api/me/plan`. Before first approval the response is HTTP 200 with `{"plan":null}`. To generate a plan, first save a [goal](#study-goal-api) and [confirm a posting](#confirmed-job-api) with at least one required skill.
2. Send `POST /api/me/plan/preview` with `{}` for the saved goal and no deferrals. To propose different settings, copy the complete current goal from `GET /api/me/goal`, keep its `goalRev` and edit the desired fields. Use a deadline that has not passed. The optional `deferred` list replaces the whole selection, so include any previous deferrals you want to keep.
3. Show the returned `plan`, `moves` and `deferred`. Each move gives an `exerciseKey` and its `from` and `to` dates. Cancelling discards the preview and leaves MySQL unchanged. Request another preview whenever the settings or deferrals change.
4. On confirmation, send `PUT /api/me/plan` with just `{"previewId":"<ID from the chosen preview>"}`. Expect HTTP 201 on first approval and 200 on replacement. Both return the same `{"plan": …}` shape as GET. If the response is lost, read the saved plan before trying again.
5. For task `http-rest`, send `PUT /api/me/plan/tasks/http-rest/completion` with `{}`. Use the actual `taskId` from the approved plan. HTTP 200 returns `taskId`, `completedAt` in UTC and `minutesUsed`. A retry returns the original receipt. Fetch the current plan again to refresh progress.

For example, this preview keeps the exercise `react-retry` aside. Replace the sample date, revision and task ID with values applicable to the signed-in student.

```json
{
  "goal": {
    "targetRole": "Java Developer",
    "deadline": "2027-06-30",
    "dailyMinutes": 180,
    "timeZone": "Asia/Kolkata",
    "goalRev": 1
  },
  "deferred": ["react-retry"]
}
```

### Read the result

| Field on `plan` | Meaning |
| --- | --- |
| `goal`, `today`, `minutesUsedToday` | Study settings, the local date and all time credited today, including work from previous plans. |
| `activity` | A saved plan (GET or successful approval) includes seven local dates in `days`, plus `currentStreak` and `longestStreak`. Previews omit this field. |
| `days` | Today first while the goal is active, then dates with pending tasks. Each day gives `date`, `availableMinutes`, `scheduledMinutes` and ordered `tasks`. |
| `missed` | Pending exercises with their original `scheduledOn` dates. On opening a plan with missed work, request a preview and offer approval. GET preserves every original date. |
| `unscheduled` | Each held task, its [reason](#calculate-a-preview) and any outstanding `blockedBy` keys. |
| `completed`, `progress` | Current completed tasks and their original receipts. Progress includes `completedCount`, `totalCount` and rounded `percent`. Deferred tasks count towards the total. Zero tasks gives a null percentage. |
| `gapsWithoutExercises` | Unsupported requirements kept separate from exercise counts. An empty list with zero tasks means there is no required work to schedule. |
| `planRev`, `progressRev`, `sources`, `approvedAt` | Approval and completion revisions, skill, goal, job and catalogue revisions, and approval time. Previews use the input revisions and a null approval time. |
| `reviewReasons` | A saved plan may report `SKILLS_CHANGED`, `JOB_CHANGED`, `GOAL_CHANGED`, `CATALOGUE_CHANGED`, `MISSED_TASKS`, `DEADLINE_PASSED`, `OVER_BUDGET` or `PREREQUISITE_COMPLETED`. Renew an expired deadline in the next proposal. |

Every task includes its stable `taskId`, `skill`, `title`, `minutes`, `whySelected`, `completionCheck` and `prerequisites`. The [five-exercise example](#reproduce-a-missed-day) is covered by the HTTP tests. Recording two completions changes progress to 40% and leaves skill coverage alone.

### Study activity

`plan.activity.days` starts six days before `plan.today` and ends today. Each entry has a `date` and an `exercises` array, newest first. Empty days have an empty array. A credit contains only the original `title` and recorded `minutes`. If the historical release or exercise is unavailable, the title is null and the minutes still count. Today's credits add up to `minutesUsedToday`.

Activity uses the signed-in student's completion history across plans. Completing the same exercise again returns the existing receipt and adds no credit. The saved goal's time zone determines the date of each completion. Approving a new zone can regroup past credits without changing the stored timestamps.

One or more completions on a date count as one study day. The longest streak covers all consecutive study days in the student's history, even before this week. The current streak ends today or yesterday. It resets to zero after a full day without a completion.

### Errors and recovery

The [session](../backend/src/main/java/io/github/hemantkarache/skillbridge/planning/PlanPreviews.java) holds the validated inputs of the eight most recent successful previews. This lets two tabs compare proposals independently. Approval looks up those inputs and recalculates with the account locked. A changed revision or new local calendar day invalidates the proposal. A replacement login or expired session requires a fresh preview.

| HTTP | Code | Action |
| --- | --- | --- |
| 400 | `INVALID_REQUEST`, `INVALID_REVISION` | Check JSON fields and types. Use whole, nonnegative revision numbers. |
| 400 | `INVALID_GOAL` | Correct the fields named in `fields` and request a preview. |
| 400 | `INVALID_DEFERRAL` | Send an array of distinct pending task IDs from the current selection. |
| 401, 403 | `AUTHENTICATION_REQUIRED`, `INVALID_CSRF_TOKEN` | Restore the session or fetch a fresh CSRF token. |
| 404 | `TASK_NOT_FOUND`, `ACCOUNT_NOT_FOUND` | Reload the student's plan or check the signed-in account. |
| 409 | `GOAL_REQUIRED`, `JOB_REVIEW_REQUIRED` | Save the missing goal or confirm at least one required job skill. |
| 409 | `PLAN_CONFLICT` | Reload current data and review a fresh preview. An unknown, expired or displaced preview ID also returns this code. |
| 500 | `PREVIEW_FAILED` | Keep the draft. Offer a manual retry and show the error reference. |
| 503 | `CATALOGUE_UNAVAILABLE` | Allow the student to return to a valid saved plan or retry later. Never repeat an approval automatically. |

A rejected preview has no preview ID. If an unexpected exception occurs while calculating a preview, the controller returns HTTP 500 with only `code` and a new `reference`, such as `PRV-a1b2c3d4e5f6`. Search the Spring Boot log for that reference. The matching entry records the exception type, the underlying cause type and up to five application stack frames. It omits exception messages, request data and account identifiers. A reference cannot approve a plan.

A catalogue rejection returns only `code` and `blockedExercises`. A prerequisite cycle lists the titles of blocked exercises, including downstream tasks, in published order. Other catalogue failures return an empty list. If the approved revision itself is missing, reads and new writes that require it return 503. Restore that exact release before retrying. The goal, plan and completion history stay in the database.

The HTTP tests simulate an unexpected preview failure and an invalid catalogue in isolation. To verify recovery, run the focused tests below. There is no need to edit the published catalogue or the development database.

From `backend/` with [Docker available](#run-the-tests), run the 60 focused tests against disposable MySQL databases.

```sh
./mvnw -ntp '-Dtest=StudyPlanApiTest,StudyPlanPersistenceTest,StudyGoalApiTest' test
```

## Run the development API

The [dev profile](../backend/src/main/resources/application-dev.properties) connects to `jdbc:mysql://127.0.0.1:3307/skillbridge?sslMode=REQUIRED`. Use a local MySQL 8.4 server that accepts encrypted TCP connections. This [Connector/J mode](https://dev.mysql.com/doc/connector-j/en/connector-j-connp-props-security.html) requires encryption but leaves server identity verification off.

| MySQL account | Environment variable | Responsibility |
| --- | --- | --- |
| `skillbridge_app` | `SKILLBRIDGE_APP_PASSWORD` | Read and write application rows with per-table grants |
| `skillbridge_migrator` | `SKILLBRIDGE_MIGRATOR_PASSWORD` | Create V1 through V3 tables and maintain the Flyway history |

For an existing database, stop Spring Boot, leave MySQL running and use the local administrator session. Check the port and migration history before granting access. Keep the existing accounts and grants. For an empty database, skip to [one-time setup](#one-time-setup-for-an-empty-local-instance).

```sql
SELECT VERSION(), @@port;
SELECT version, script, success FROM skillbridge.flyway_schema_history ORDER BY installed_rank;
```

Continue on the intended local instance on port 3307 with successful migrations. If V2 is already installed, go straight to [the V2 upgrade](#upgrade-a-v2-installation). If V3 and its grants are present, [verify the setup](#verify-the-setup).

### Upgrade a V1 installation

If only V1 is installed, first add the V2 migration grants below. Then complete the V2 upgrade before starting the server.

```sql
GRANT CREATE, REFERENCES ON skillbridge.target_jobs TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE ON skillbridge.job_skills TO 'skillbridge_migrator'@'127.0.0.1';
```

### Upgrade a V2 installation

The planning tables reference the existing profile, goal and confirmed job. The previous setup already grants references on profiles and jobs. Add the following permissions before starting the updated backend.

```sql
GRANT REFERENCES ON skillbridge.study_goals TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE, REFERENCES ON skillbridge.study_plans TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE ON skillbridge.plan_tasks TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE ON skillbridge.plan_gaps TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE ON skillbridge.exercise_completions TO 'skillbridge_migrator'@'127.0.0.1';
```

[Start the server](#start-the-server) to run Flyway. Confirm the V3 row has `success = 1` before granting application access. If Flyway reports an error, stop and inspect the history before retrying.

```sql
SELECT version, script, success FROM skillbridge.flyway_schema_history ORDER BY installed_rank;
```

If upgrading from V1, also run these two grants after migration.

```sql
GRANT SELECT, INSERT, UPDATE ON skillbridge.target_jobs TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, DELETE ON skillbridge.job_skills TO 'skillbridge_app'@'127.0.0.1';
```

For both upgrade paths, grant the application access to the four new tables. The application can read and insert completion records. Only current tasks and gaps need deletion during replanning.

```sql
GRANT SELECT, INSERT, UPDATE ON skillbridge.study_plans TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON skillbridge.plan_tasks TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, DELETE ON skillbridge.plan_gaps TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT ON skillbridge.exercise_completions TO 'skillbridge_app'@'127.0.0.1';
```

Restart Spring Boot and [verify the setup](#verify-the-setup). Keep the original migrations and data. No schema-wide grants are needed for this upgrade.

### One-time setup for an empty local instance

Connect as a database administrator and check the server with `SELECT VERSION(), @@port;`. Continue only on the intended local server on port 3307. Skip these statements on an existing installation. Each `CREATE USER` returns a generated password. Save each value privately under its account name and keep the output out of logs, screenshots and Git.

```sql
CREATE DATABASE skillbridge CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin;
CREATE USER 'skillbridge_migrator'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD REQUIRE SSL;
CREATE USER 'skillbridge_app'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD REQUIRE SSL;

GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, INDEX ON skillbridge.flyway_schema_history
    TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE, REFERENCES ON skillbridge.accounts TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE, REFERENCES ON skillbridge.profiles TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE ON skillbridge.profile_skills TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE, REFERENCES ON skillbridge.study_goals TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE, REFERENCES ON skillbridge.target_jobs TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE ON skillbridge.job_skills TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE, REFERENCES ON skillbridge.study_plans TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE ON skillbridge.plan_tasks TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE ON skillbridge.plan_gaps TO 'skillbridge_migrator'@'127.0.0.1';
GRANT CREATE ON skillbridge.exercise_completions TO 'skillbridge_migrator'@'127.0.0.1';
```

MySQL [requires CREATE for grants on future tables](https://dev.mysql.com/doc/refman/8.4/en/grant.html). For the first start only, allow the application account to select the empty development database. This temporary read grant also covers Flyway history once it exists. Keep this instance empty until you [replace the temporary grant](#finish-the-first-start).

```sql
GRANT SELECT ON skillbridge.* TO 'skillbridge_app'@'127.0.0.1';
```

### Start the server

In a Bash or Zsh terminal at the repository root, run this block. Both password prompts hide your input. The subshell keeps the exported values local to the launch. Leave credentials out of property files.

```sh
(
  set -e
  set +x
  cd backend
  printf 'Application password > '
  IFS= read -rs SKILLBRIDGE_APP_PASSWORD
  printf '\nMigration password > '
  IFS= read -rs SKILLBRIDGE_MIGRATOR_PASSWORD
  printf '\n'
  test -n "$SKILLBRIDGE_APP_PASSWORD" && test -n "$SKILLBRIDGE_MIGRATOR_PASSWORD" || exit 1
  export SKILLBRIDGE_APP_PASSWORD SKILLBRIDGE_MIGRATOR_PASSWORD
  ./mvnw -ntp spring-boot:run -Dspring-boot.run.profiles=dev
)
```

Look for the active `dev` profile, a Flyway message for version 3 and Tomcat on port 8080. If you just created the accounts, stop the application with **Ctrl+C** and complete the next section. On later starts, go straight to [verification](#verify-the-setup).

### Finish the first start

After Flyway creates the tables, use the administrator session to grant access per table and remove the temporary schema grant. If the initial setup fails and you abandon it, revoke the temporary grant as well.

```sql
GRANT SELECT, INSERT, UPDATE, DELETE ON skillbridge.accounts TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON skillbridge.profiles TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON skillbridge.profile_skills TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON skillbridge.study_goals TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE ON skillbridge.target_jobs TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, DELETE ON skillbridge.job_skills TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE ON skillbridge.study_plans TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON skillbridge.plan_tasks TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, DELETE ON skillbridge.plan_gaps TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT ON skillbridge.exercise_completions TO 'skillbridge_app'@'127.0.0.1';
REVOKE SELECT ON skillbridge.* FROM 'skillbridge_app'@'127.0.0.1';
SHOW GRANTS FOR 'skillbridge_app'@'127.0.0.1';
```

Check that the ten table grants remain and there is no grant on `skillbridge.*` or `flyway_schema_history` for the application account. [Restart the server](#start-the-server). Flyway should validate V1 through V3 and report the schema is up to date.

### Verify the setup

In a second terminal, run `curl -i http://127.0.0.1:8080/api/health`. HTTP 200 and `{"application":"SkillBridge AI","status":"UP"}` confirm that the API responds. To check the database separately, run the following query as `skillbridge_migrator`.

```sql
SELECT version, script, installed_by, success
FROM skillbridge.flyway_schema_history
WHERE version IN ('1', '2', '3') ORDER BY installed_rank;
```

Expect successful rows for `V1__create_student_tables.sql`, `V2__create_confirmed_jobs.sql` and `V3__create_study_plans.sql`. A fresh session as `skillbridge_app` should see only the ten application tables with `SHOW TABLES FROM skillbridge;`. An attempt to read Flyway history as that user should fail with error 1142.

## Schema changes

[Flyway V1](../backend/src/main/resources/db/migration/V1__create_student_tables.sql) creates `accounts`, `profiles`, `profile_skills` and `study_goals`. [Flyway V2](../backend/src/main/resources/db/migration/V2__create_confirmed_jobs.sql) adds `target_jobs` and `job_skills`. [Flyway V3](../backend/src/main/resources/db/migration/V3__create_study_plans.sql) adds `study_plans`, `plan_tasks`, `plan_gaps` and `exercise_completions`. See the [database design](SkillBridge-AI-Database-Design.md) for the relationships. Use the migration files as the source of truth for the running schema.

[Spring Boot](https://docs.spring.io/spring-boot/how-to/data-initialization.html) runs Flyway with its own credentials in development. The [shared settings](../backend/src/main/resources/application.properties) require the database to exist before startup and disable Flyway's clean command. Hibernate uses `ddl-auto=validate` for mapped entities. Add future changes in a new versioned migration, review the grants it needs and run the full suite. Leave applied migrations unchanged.
