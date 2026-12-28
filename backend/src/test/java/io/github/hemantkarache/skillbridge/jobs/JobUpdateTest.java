package io.github.hemantkarache.skillbridge.jobs;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JobUpdateTest {

	private static final Map<String, String> JAVA = required("Java");

	@Test
	void acceptsManualSkillsAndPreservesTheOriginalDescription() {
		String text = "  🚀 Java. React.js is useful.\n";
		var update = job(text, List.of(required(" GraphQL "), JAVA), 0);
		JobView view = JobView.from(text, update.skills(), 1);
		assertEquals(text, view.description());
		assertEquals(2, view.skills().size());
		assertEquals("Java", view.skills().getFirst().name());
		assertEquals("Java", text.substring(view.skills().getFirst().start(), view.skills().getFirst().end()));
		assertEquals("GraphQL", view.skills().getLast().name());
		assertNull(view.skills().getLast().start());
		assertNull(view.skills().getLast().end());
	}

	@Test
	void collapsesEquivalentNamesAndPreservesTheFirstSpelling() {
		var update = job("React", List.of(required("React.js"), required("REACT"), required("ReactJS")), 1L);
		assertEquals(Map.of("react", new JobUpdate.Skill("React.js", "REQUIRED")), update.skills());
		assertEquals(1L, update.jobRev());
	}

	@Test
	void rejectsContradictoryAliasesInEitherOrder() {
		var react = required("React");
		var alias = Map.of("name", "React.js", "importance", "PREFERRED");
		reject(JobException.Code.CONFLICTING_IMPORTANCE, "React", List.of(react, alias), 0);
		reject(JobException.Code.CONFLICTING_IMPORTANCE, "React", List.of(alias, react), 0);
	}

	@Test
	void acceptsOnlyPreferredRequirements() {
		var update = job("Kotlin", List.of(Map.of("name", "Kotlin", "importance", "PREFERRED")), 0);
		assertEquals("PREFERRED", update.skills().get("kotlin").importance());
	}

	@Test
	void requiresAllFieldsAndRejectsClientProvidedOwnership() {
		for (Map<String, Object> fields : List.<Map<String, Object>>of(
				Map.of("description", "Java", "jobRev", 0),
				Map.of("description", "Java", "skills", List.of(JAVA), "jobRev", 0, "studentId", 45))) {
			var failure = assertThrows(JobException.class, () -> new JobUpdate(fields));
			assertEquals(JobException.Code.INVALID_REQUEST, failure.code());
		}
	}

	@Test
	void rejectsCoercedAndNegativeRevisions() {
		for (Object revision : List.of(true, -1, "0", 0.0, 2.1, -1L)) {
			reject(JobException.Code.INVALID_REVISION, "Java", List.of(JAVA), revision);
		}
	}

	@Test
	void sharesSuggestionLimitsIncludingAstralCharacters() {
		String full = "🚀".repeat(20_000);
		assertEquals(full, job(full, List.of(JAVA), 0).description());
		for (String value : List.of("", "\u200b \t", "\u0000", "\ud800", full + "a")) {
			reject(JobException.Code.INVALID_DESCRIPTION, value, List.of(JAVA), 0);
		}
	}

	@Test
	void requiresAnExplicitCategoryAndRejectsUnknownSkillProperties() {
		for (Object value : List.of("Java", Map.of("name", "Java"), Map.of("name", "Java", "importance", "MAYBE"),
				Map.of("name", "Java", "importance", "REQUIRED", "skillKey", "other"))) {
			reject(JobException.Code.INVALID_REQUIREMENTS, "Java", List.of(value), 0);
		}
	}

	@Test
	void requiresOneToOneHundredEntries() {
		reject(JobException.Code.INVALID_REQUIREMENTS, "Java", List.of(), 0);
		reject(JobException.Code.INVALID_REQUIREMENTS, "Java", Collections.nCopies(101, JAVA), 0);
		assertEquals(1, job("Java", Collections.nCopies(100, JAVA), 0).skills().size());
	}

	@Test
	void rejectsInvisibleLongAndMultilineSkillNames() {
		for (String value : List.of("\u00a0", "\u200b", "a\nb", "\ud800", "a".repeat(161))) {
			reject(JobException.Code.INVALID_REQUIREMENTS, "Java", List.of(required(value)), 0);
		}
	}

	private static Map<String, String> required(String name) {
		return Map.of("name", name, "importance", "REQUIRED");
	}

	private static JobUpdate job(String description, List<?> skills, Object revision) {
		return new JobUpdate(Map.of("description", description, "skills", skills, "jobRev", revision));
	}

	private static void reject(JobException.Code code, String description, List<?> skills, Object revision) {
		assertEquals(code, assertThrows(JobException.class, () -> job(description, skills, revision)).code());
	}
}
