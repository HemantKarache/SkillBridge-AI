package io.github.hemantkarache.skillbridge.jobs;

import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.github.hemantkarache.skillbridge.catalogue.SkillCatalogue;

final class JobSkillFinder {

	// Java and JavaScript both index strings in UTF-16. End is exclusive.
	record Match(String name, int start, int end) {
	}

	private static final Pattern SPACE = Pattern.compile("[\\p{Z}\\s]+");
	private static final String WORD = "[\\p{L}\\p{M}\\p{N}_]";
	private static final Pattern SKILLS = compile();

	private JobSkillFinder() {
	}

	private static Pattern compile() {
		// Only catalogue entries become patterns. Match "REST APIs" before "REST".
		String choices = SkillCatalogue.spellings().keySet().stream()
				.sorted(Comparator.comparingInt(String::length).reversed().thenComparing(String::compareTo))
				.map(name -> Arrays.stream(name.split(" ")).map(Pattern::quote)
						.collect(Collectors.joining(SPACE.pattern())))
				.collect(Collectors.joining("|"));
		// Do not treat ".js" in Vue.js as JavaScript, or SQL in MySQL as a separate skill.
		return Pattern.compile("(?<!" + WORD + "|\\.)(?:" + choices + ")(?!" + WORD + "|\\." + WORD + ")",
				Pattern.CASE_INSENSITIVE);
	}

	static List<Match> find(String description) {
		Map<String, Match> distinct = new LinkedHashMap<>();
		Matcher matcher = SKILLS.matcher(description);
		while (matcher.find()) {
			String spelling = SPACE.matcher(matcher.group()).replaceAll(" ").toLowerCase(Locale.ROOT);
			// In prose "the rest of the team" is common. Only accept bare REST in capitals.
			if (spelling.equals("rest") && !matcher.group().equals("REST")) {
				continue;
			}
			String name = SkillCatalogue.spellings().get(spelling);
			distinct.putIfAbsent(name, new Match(name, matcher.start(), matcher.end()));
		}
		return List.copyOf(distinct.values());
	}
}
