package io.github.hemantkarache.skillbridge.catalogue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SkillNameTest {

	@ParameterizedTest
	@CsvSource({
			"React.js, react",
			"ReactJS, react",
			"JS, javascript",
			"SpringBoot, spring boot",
			"REST API, rest apis",
			"REST, rest apis",
			"NodeJS, node.js"
	})
	void aliasesShareAKeyWithTheFullName(String alias, String key) {
		SkillName name = new SkillName("\u00a0" + alias + "  ");
		assertThat(name.getEnteredName()).isEqualTo(alias);
		assertThat(name.getKey()).isEqualTo(key);
		assertThat(new SkillName(key).getKey()).isEqualTo(key);
	}

	@Test
	void matchesWholeNamesAndKeepsManualSkills() {
		assertThat(new SkillName("JAVA").getKey()).isEqualTo("java");
		assertThat(new SkillName("JavaScript").getKey()).isEqualTo("javascript");
		assertThat(new SkillName("  React.js Native  ").getKey()).isEqualTo("react.js native");
		assertThat(new SkillName("C++").getKey()).isEqualTo("c++");
	}

	@Test
	void rejectsMissingAndBlankNames() {
		assertThrows(IllegalArgumentException.class, () -> new SkillName(null));
		assertThrows(IllegalArgumentException.class, () -> new SkillName(""));
		assertThrows(IllegalArgumentException.class, () -> new SkillName(" \t\n\u00a0"));
	}

	@Test
	void limitsTheEnteredNameTo160UnicodeCodePoints() {
		String name = "a".repeat(159) + "\uD83D\uDCBB";
		assertThat(new SkillName(name).getEnteredName()).isEqualTo(name);
		assertThrows(IllegalArgumentException.class, () -> new SkillName(name + "a"));
	}

	@Test
	void rejectsKeysLongerThan200CodePointsAfterLowercasing() {
		// Each capital dotted I becomes a lowercase i plus a combining dot.
		String exact = "\u0130".repeat(100);
		assertThat(new SkillName(exact).getKey()).isEqualTo("i\u0307".repeat(100));
		assertThrows(IllegalArgumentException.class, () -> new SkillName(exact + "a"));
	}
}
