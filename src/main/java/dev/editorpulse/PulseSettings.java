package dev.editorpulse;

import java.util.Objects;

public final class PulseSettings {
    public enum ColorMode { FIXED, CYCLE, COLORFUL, GRADIENT }

    public boolean enabled;
    public ColorMode colorMode = ColorMode.FIXED;
    public int rgb = 0x42C8BD;
    public int transparency = 55;
    public int amplitude = 100;
    public int barWidth = 74;

    @Override
    public boolean equals(Object other) {
        return other instanceof PulseSettings s && enabled == s.enabled && rgb == s.rgb
                && colorMode == s.colorMode && transparency == s.transparency
                && amplitude == s.amplitude && barWidth == s.barWidth;
    }

    @Override
    public int hashCode() {
        return Objects.hash(enabled, colorMode, rgb, transparency, amplitude, barWidth);
    }
}
