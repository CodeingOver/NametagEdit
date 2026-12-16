package com.nametagedit.plugin.utils;

public final class ColorCodeNormalizerTest {

    public static void main(String[] args) {
        assertNormalized("&#FF009B", "&#FF009B");
        assertNormalized("&amp;#FF009B", "&#FF009B");
        assertNormalized("&amp;amp;#FF009B", "&#FF009B");

        assertNormalized("&7", "&7");
        assertNormalized("&amp;7", "&7");
        assertNormalized("&amp;amp;7", "&7");
    }

    private static void assertNormalized(String input, String expected) {
        String actual = ColorCodeNormalizer.normalizeAmpersands(input);
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected '" + expected + "' but got '" + actual + "'");
        }
    }
}
