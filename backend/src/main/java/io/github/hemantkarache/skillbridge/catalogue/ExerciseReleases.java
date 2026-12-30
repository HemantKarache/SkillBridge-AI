package io.github.hemantkarache.skillbridge.catalogue;

import java.util.List;

/** Keep published releases available by revision when adding a new one. */
public final class ExerciseReleases {

	private static final ExerciseRelease FIRST = new ExerciseRelease("exercises-1", ExerciseReleases::firstRelease);
	public static final ExerciseRelease CURRENT = FIRST;

	private ExerciseReleases() {
	}

	public static ExerciseCatalogue current() {
		return CURRENT.catalogue();
	}

	// An old plan must never silently pick up another release's content or estimates.
	public static ExerciseCatalogue forRevision(String revision) {
		if (FIRST.revision().equals(revision)) {
			return FIRST.catalogue();
		}
		throw new ExerciseRelease.Unavailable(revision, null);
	}

	private static List<Exercise> firstRelease() {
		return List.of(
				// The five exercises from the internship example in section 6 of the SRS.
				new Exercise("http-rest", "REST APIs", "Review HTTP and REST", 60,
						"Describe the request a client will send before building the endpoint.",
						"Write a GET /skills example and explain its method, status code and JSON response body.",
						List.of()),
				new Exercise("spring-skills", "Spring Boot", "Build a Spring Boot endpoint", 60,
						"Turn the example request into an endpoint the skill list can use.",
						"Send GET /skills and verify HTTP 200 with a JSON array containing Java and SQL.",
						List.of("http-rest")),
				new Exercise("spring-unknown", "Spring Boot", "Handle an unknown skill", 60,
						"Give the client a way to distinguish a missing skill from a successful lookup.",
						"Add GET /skills/{name}. Verify Java returns 200 and a missing name returns 404.",
						List.of("spring-skills")),
				new Exercise("react-skills", "React", "Display skills in React", 60,
						"Use the list returned by the Spring Boot endpoint to populate the page.",
						"Check that each returned name appears once and an empty array shows an empty state.",
						List.of("spring-skills")),
				new Exercise("react-retry", "React", "Handle an error in React", 60,
						"Let a student correct a failed skill lookup without losing the list.",
						"Trigger a 404, show a useful message, then retry with Java and clear the error on success.",
						List.of("spring-unknown", "react-skills")),

				new Exercise("java-distinct", "Java", "Collect distinct skill names", 45,
						"Repeated entries can inflate the matching score.",
						"Write a method that turns [Java, SQL, Java] into [Java, SQL]. Test empty input too.",
						List.of()),
				new Exercise("sql-counts", "SQL", "Count skills for every student", 45,
						"An inner join can hide students who have no skills yet.",
						"Join students to skills and return counts of 2 and 0 for two students with those totals.",
						List.of()),
				new Exercise("git-review", "Git", "Prepare a change for review", 30,
						"A reviewer needs to see which change each commit introduces.",
						"In a practice repository, make two commits on a branch and show the combined diff against main.",
						List.of()),
				new Exercise("js-filter", "JavaScript", "Filter skills by prefix", 30,
						"Search should leave the original list available when a filter is cleared.",
						"Filter Java, JavaScript and SQL by ja. Test that clearing the query restores all three.",
						List.of()),
				new Exercise("docker-site", "Docker", "Package a static page in a container", 45,
						"A repeatable build makes a local demo portable.",
						"Build an image and serve a page on localhost. Verify the same page after recreating the container.",
						List.of()),
				new Exercise("mysql-index", "MySQL", "Inspect a query with EXPLAIN", 45,
						"Inspect how MySQL finds the skill rows for one student.",
						"Compare EXPLAIN for one student’s count before and after indexing the join key on test data.",
						List.of("sql-counts")),
				new Exercise("html-form", "HTML", "Build a labelled study goal form", 30,
						"A student should be able to enter a goal using just the keyboard.",
						"Associate labels with role and date inputs. Tab through both and submit a valid goal.",
						List.of()),
				new Exercise("css-form", "CSS", "Adapt the study goal form to a phone", 45,
						"Keep the goal fields and submit button usable on small screens.",
						"Check the form at 375 and 1280 pixels. All fields must fit without horizontal scrolling.",
						List.of("html-form")),
				new Exercise("python-summary", "Python", "Summarise practice minutes from CSV", 45,
						"Daily totals help a student spot unusually heavy days.",
						"Read rows of dates and minutes. Two rows of 20 and 40 on one date must produce a single total of 60.",
						List.of()),
				new Exercise("ts-filter", "TypeScript", "Type the skill filter", 30,
						"Catch incorrect filter arguments before the search runs.",
						"Port the prefix filter to strict TypeScript. Verify a string works and a numeric query fails type checking.",
						List.of("js-filter")),
				new Exercise("node-summary", "Node.js", "Create a practice log command", 45,
						"A command line summary makes a saved practice log easy to inspect.",
						"Read a local JSON file of minutes. Print 75 for [30,45] and report invalid JSON with a nonzero exit code.",
						List.of()),
				new Exercise("kotlin-streak", "Kotlin", "Calculate a study streak", 45,
						"Separate consecutive practice days from the total number of active days.",
						"Find the longest run of active days. Verify [20,10,0,15] gives 2 and an empty list gives 0.",
						List.of()),
				new Exercise("aws-storage", "AWS", "Design a private file store", 45,
						"A student should have access only to their own practice notes.",
						"Diagram an S3 storage design for two students. Trace one allowed read and one denied read on paper.",
						List.of()),
				new Exercise("mongo-log", "MongoDB", "Summarise exercise documents", 45,
						"Practise grouping records after filtering them by student.",
						"Group one student’s logs by skill. Add a second student’s entries and verify the same totals.",
						List.of()),
				new Exercise("hibernate-skills", "Hibernate", "Persist a collection of skills", 90,
						"The skill names should survive a new persistence context.",
						"Map a student and skills in a test database. Persist two names, flush, clear and verify both after reloading.",
						List.of()),
				new Exercise("redis-summary", "Redis", "Expire a cached practice total", 30,
						"An old practice total should eventually disappear from the cache.",
						"Cache a local total for five seconds. Read it immediately and verify a miss after expiry.",
						List.of()),
				new Exercise("spring-access", "Spring Security", "Limit the skills endpoint to signed-in users", 60,
						"Check that the application enforces access to the skill list on the server.",
						"Write MockMvc tests for GET /skills. Expect 401 without a session and 200 for a signed-in student.",
						List.of("spring-skills")),
				new Exercise("figma-states", "Figma", "Design two skill list states", 45,
						"An empty list should tell a student how to get started.",
						"Link an empty screen to a populated screen in a prototype. Demonstrate the first add action.",
						List.of()),
				new Exercise("linux-report", "Linux", "Summarise a practice log in the shell", 30,
						"A small pipeline can make repeated skill names visible.",
						"Count one skill per line in a local file. Verify Java, SQL and Java produce counts of two and one.",
						List.of()),
				new Exercise("ruby-gaps", "Ruby", "Compare two lists of skills", 30,
						"Duplicate requirements should produce a single gap.",
						"Given Java as known and Java, SQL, SQL as required, return SQL once. Test complete coverage too.",
						List.of()),
				new Exercise("php-minutes", "PHP", "Validate a daily minute limit", 30,
						"Invalid minutes would give the planner a misleading time budget.",
						"Accept 1 and 1440 whole minutes. Write tests rejecting 0, 1441, fractions and blank input.",
						List.of()),
				new Exercise("excel-budget", "Excel", "Calculate remaining study time", 30,
						"Compare the remaining workload with the time available before a deadline.",
						"For 180 minutes of work, verify a formula shows a shortfall of 60 at a budget of 120 and zero at 180.",
						List.of()));
	}
}
