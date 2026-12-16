package com.nametagedit.plugin.utils;

final class ColorCodeNormalizer {

    private ColorCodeNormalizer() {
    }

    static String normalizeAmpersands(String text) {
        while (text.contains("&amp;")) {
            text = text.replace("&amp;", "&");
        }
        return text;
    }
}
