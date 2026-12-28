package io.github.hemantkarache.skillbridge.jobs;

final class JobDescription {

	private static final int MAX_LENGTH = 20_000;

	private JobDescription() {
	}

	static boolean valid(String text) {
		if (text.codePointCount(0, text.length()) > MAX_LENGTH) {
			return false;
		}
		boolean content = false;
		for (int i = 0; i < text.length();) {
			int c = text.codePointAt(i);
			i += Character.charCount(c);
			if (c == '\t' || c == '\n' || c == '\r') {
				continue;
			}
			if (Character.isISOControl(c) || Character.getType(c) == Character.SURROGATE) {
				return false;
			}
			if (!Character.isWhitespace(c) && !Character.isSpaceChar(c)
					&& Character.getType(c) != Character.FORMAT) {
				content = true;
			}
		}
		return content;
	}
}
