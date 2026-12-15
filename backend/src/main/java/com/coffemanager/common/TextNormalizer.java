package com.coffemanager.common;

public final class TextNormalizer {

	private TextNormalizer() {
	}

	public static String trimToNull(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}
}
