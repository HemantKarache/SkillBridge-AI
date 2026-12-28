package io.github.hemantkarache.skillbridge.jobs;

import java.util.List;

import io.github.hemantkarache.skillbridge.catalogue.SkillCatalogue;
import io.github.hemantkarache.skillbridge.catalogue.SkillName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JobSkillFinderTest {

	private static List<String> names(String text) {
		return JobSkillFinder.find(text).stream().map(JobSkillFinder.Match::name).toList();
	}

	@Test
	void recognisesEverySpellingWithTheSameKeyAsTheProfile() {
		SkillCatalogue.spellings().forEach((spelling, name) -> {
			String source = spelling.equals("rest") ? "REST" : spelling;
			assertEquals(List.of(name), names(source));
			assertEquals(new SkillName(spelling).getKey(), new SkillName(name).getKey());
		});
	}

	@Test
	void returnsTheFirstOccurrenceInReadingOrder() {
		assertEquals(List.of("Java", "REST APIs", "Spring Boot", "React", "SQL", "Git", "Docker"),
				names("Java full-stack internship. Build REST APIs with Spring Boot and React. "
						+ "We require Java, SQL and Git. Docker is preferred."));
	}

	@Test
	void combinesAliasesWithoutLosingTheFirstSpelling() {
		var matches = JobSkillFinder.find("JS, React.js, ReactJS, JavaScript, react, NodeJS / Node.js");
		assertEquals(List.of(new JobSkillFinder.Match("JavaScript", 0, 2),
				new JobSkillFinder.Match("React", 4, 12), new JobSkillFinder.Match("Node.js", 42, 48)), matches);
	}

	@Test
	void avoidsPartialWordsAndUnrelatedFileExtensions() {
		assertEquals(List.of("JavaScript", "MySQL"),
				names("JavaScript, MySQL, NoSQL, GitHub, Vue.js, next.js, redis_client, Java17, ReactJSX, Django"));
	}

	@Test
	void handlesPunctuationAndNonBreakingSpaces() {
		assertEquals(List.of("Git", "SQL", "Java", "Spring Security", "Spring Boot"),
				names("(git/SQL) • JAVA. Spring\u00A0Security + Spring\t Boot"));
	}

	@Test
	void preservesTheOriginalUtf16OffsetsAndPrefersTheLongerName() {
		String text = "🚀  REST\n APIs, React.js and REST.";
		var matches = JobSkillFinder.find(text);
		assertEquals(2, matches.size());
		assertEquals("REST\n APIs", text.substring(matches.getFirst().start(), matches.getFirst().end()));
		assertEquals("React.js", text.substring(matches.getLast().start(), matches.getLast().end()));
	}

	@Test
	void recognisesAnApiWithoutTreatingOrdinaryProseAsARequirement() {
		assertEquals(List.of(), names("Work with the rest of the team. Rest and recharge."));
		assertEquals(List.of("REST APIs"), names("rest api development"));
		assertEquals(List.of("REST APIs"), names("Use REST."));
	}

	@Test
	void acceptsUnknownTextAndRejectsMatchesInsideUnicodeWords() {
		assertEquals(List.of(), names("Elixir, हिन्दीJava, βSQL, Gité, Java\u0301, 机器React学习"));
	}

	@Test
	void keepsTheResultBoundedOnRepetitiveInput() {
		assertEquals(List.of("Git"), names("Git ".repeat(5_000)));
	}
}
