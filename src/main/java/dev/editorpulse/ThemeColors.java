package dev.editorpulse;

import com.intellij.openapi.editor.colors.EditorColorsScheme;
import com.intellij.openapi.editor.colors.TextAttributesKey;

import static com.intellij.openapi.editor.DefaultLanguageHighlighterColors.*;

final class ThemeColors {
    static int[] from(EditorColorsScheme scheme) {
        return new int[]{color(scheme, KEYWORD), color(scheme, STRING), color(scheme, NUMBER),
                color(scheme, FUNCTION_DECLARATION)};
    }

    private static int color(EditorColorsScheme scheme, TextAttributesKey key) {
        var attrs = scheme.getAttributes(key);
        var foreground = attrs == null ? null : attrs.getForegroundColor();
        return (foreground == null ? scheme.getDefaultForeground() : foreground).getRGB() & 0xFFFFFF;
    }
}
