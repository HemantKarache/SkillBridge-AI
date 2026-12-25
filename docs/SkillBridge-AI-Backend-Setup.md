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

Check that Maven reports Java 21. The first run downloads dependencies and container images. [MySqlTestConfiguration](../backend/src/test/java/io/github/hemantkarache/skillbridge/MySqlTestConfiguration.java) starts `mysql:8.4.13.1` with a generated password. Spring Boot obtains the connection from the container. Flyway applies the migration to the empty test database.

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

The database integration build passed all 23 tests locally with zero failures, errors or skips.

| Test class | Cases | Behaviour verified |
| --- | ---: | --- |
| `SkillbridgeApplicationTests` | 1 | The Spring application context loads. |
| `HealthControllerTest` | 1 | MockMvc receives HTTP 200 and the expected JSON from `GET /api/health`. |
| `DatabaseIntegrationTest` | 1 | Flyway records a successful V1 migration and all four student tables exist. |
| `DatabaseConstraintTest` | 20 | MySQL enforces keys, relationships, field checks and revision rules. The suite checks study limits and transaction rollback. |

For example, the database accepts 1 and 1,440 minutes per day and rejects 0 and 1,441. The [rollback test](../backend/src/test/java/io/github/hemantkarache/skillbridge/DatabaseConstraintTest.java) inserts an account and then attempts an invalid profile in the same transaction. Once the transaction ends, the test checks that no account remains for that email.

The constraint tests exercise SQL directly through Spring JDBC. Registration and profile endpoints are still planned. Development account permissions need a separate check because the container uses its own credentials.

## Run the development API

The [dev profile](../backend/src/main/resources/application-dev.properties) connects to `jdbc:mysql://127.0.0.1:3307/skillbridge?sslMode=REQUIRED`. Use a local MySQL 8.4 server that accepts encrypted TCP connections. This [Connector/J mode](https://dev.mysql.com/doc/connector-j/en/connector-j-connp-props-security.html) requires encryption but leaves server identity verification off.

| MySQL account | Environment variable | Responsibility |
| --- | --- | --- |
| `skillbridge_app` | `SKILLBRIDGE_APP_PASSWORD` | Read and write rows in the four student tables |
| `skillbridge_migrator` | `SKILLBRIDGE_MIGRATOR_PASSWORD` | Create V1 tables and maintain the Flyway history |

If the database and accounts are already configured, [start the server](#start-the-server). For a new local installation, follow the one-time setup first.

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
GRANT CREATE ON skillbridge.study_goals TO 'skillbridge_migrator'@'127.0.0.1';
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

Look for the active `dev` profile, a Flyway message for version 1 and Tomcat on port 8080. If you just created the accounts, stop the application with **Ctrl+C** and complete the next section. On later starts, go straight to [verification](#verify-the-setup).

### Finish the first start

After Flyway creates the tables, use the administrator session to grant access per table and remove the temporary schema grant. If the initial setup fails and you abandon it, revoke the temporary grant as well.

```sql
GRANT SELECT, INSERT, UPDATE, DELETE ON skillbridge.accounts TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON skillbridge.profiles TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON skillbridge.profile_skills TO 'skillbridge_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON skillbridge.study_goals TO 'skillbridge_app'@'127.0.0.1';
REVOKE SELECT ON skillbridge.* FROM 'skillbridge_app'@'127.0.0.1';
SHOW GRANTS FOR 'skillbridge_app'@'127.0.0.1';
```

Check that the four table grants remain and there is no grant on `skillbridge.*` or `flyway_schema_history` for the application account. [Restart the server](#start-the-server). Flyway should validate V1 and report the schema is up to date.

### Verify the setup

In a second terminal, run `curl -i http://localhost:8080/api/health`. HTTP 200 and `{"application":"SkillBridge AI","status":"UP"}` confirm that the API responds. To check the database separately, run the following query as `skillbridge_migrator`.

```sql
SELECT version, script, installed_by, success
FROM skillbridge.flyway_schema_history
WHERE version = '1';
```

Expect one successful row for `V1__create_student_tables.sql`. A fresh session as `skillbridge_app` should see only the four student tables with `SHOW TABLES FROM skillbridge;`. An attempt to read Flyway history as that user should fail with error 1142.

## Schema changes

[Flyway V1](../backend/src/main/resources/db/migration/V1__create_student_tables.sql) creates `accounts`, `profiles`, `profile_skills` and `study_goals`. The [database design](SkillBridge-AI-Database-Design.md) also describes planned tables. Use the migration files as the source of truth for the running schema.

[Spring Boot](https://docs.spring.io/spring-boot/how-to/data-initialization.html) runs Flyway with its own credentials in development. The [shared settings](../backend/src/main/resources/application.properties) require the database to exist before startup and disable Flyway's clean command. Hibernate uses `ddl-auto=validate` for mapped entities. Add future changes in a new versioned migration, review the grants it needs and run the full suite. Leave applied migrations unchanged.
