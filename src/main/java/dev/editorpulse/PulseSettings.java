package dev.editorpulse;

import java.util.Objects;

public final class PulseSettings {
    public boolean enabled;
    public int rgb = 0x42C8BD;
    public int transparency = 55;
    public int amplitude = 100;

    @Override
    public boolean equals(Object other) {
        return other instanceof PulseSettings s && enabled == s.enabled && rgb == s.rgb
                && transparency == s.transparency && amplitude == s.amplitude;
    }

    @Override
    public int hashCode() {
        return Objects.hash(enabled, rgb, transparency, amplitude);
    }
}
