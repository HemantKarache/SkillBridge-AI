package io.github.hemantkarache.skillbridge.catalogue;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Recognised spellings and the display name shared by profiles and job suggestions. */
public final class SkillCatalogue {

	private static final Map<String, String> NAMES = build();

	private SkillCatalogue() {
	}

	public static Map<String, String> spellings() {
		return NAMES;
	}

	private static Map<String, String> build() {
		Map<String, String> names = new HashMap<>();
		for (String name : new String[] { "Java", "SQL", "Git", "Docker", "MySQL", "CSS", "HTML", "Python",
				"TypeScript", "Kotlin", "AWS", "MongoDB", "Hibernate", "Redis", "Spring Security",
				"Figma", "Linux", "Ruby", "PHP", "Excel" }) {
			register(names, name);
		}
		register(names, "React", "react.js", "reactjs");
		register(names, "JavaScript", "js");
		register(names, "Spring Boot", "springboot");
		register(names, "REST APIs", "rest api", "rest");
		register(names, "Node.js", "nodejs");
		return Map.copyOf(names);
	}

	private static void register(Map<String, String> names, String display, String... aliases) {
		names.put(display.toLowerCase(Locale.ROOT), display);
		for (String alias : aliases) {
			names.put(alias, display);
		}
	}
}
