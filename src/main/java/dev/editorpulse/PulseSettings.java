package dev.editorpulse;

import java.util.Objects;

public final class PulseSettings {
    public enum Position {
        BOTTOM("底部"), TOP("顶部"), LEFT("左侧"), RIGHT("右侧"), CENTER("居中");

        public final String label;
        Position(String label) { this.label = label; }
    }

    public enum CenterStyle {
        SYMMETRIC("上下对称"), RING("圆形环绕");

        public final String label;
        CenterStyle(String label) { this.label = label; }
    }

    public enum ColorMode {
        FIXED("固定单色"), CYCLE("单色循环"), COLORFUL("炫彩变幻"), GRADIENT("单色渐变"),
        RAINBOW("彩虹流光"), BEAT("节奏变色"), ENERGY("能量变色"), BANDS("频段分色"),
        BREATH("呼吸灯"), NEON("霓虹模式"), AURORA("极光模式"), MIRROR("镜像渐变"),
        PEAK("峰值高亮"), CUSTOM("自定义渐变"), THEME("主题跟随");

        public final String label;
        ColorMode(String label) { this.label = label; }
    }

    public enum Direction {
        AUTO("自动"), VERTICAL("上下"), HORIZONTAL("左右"), CENTER("中心扩散");

        public final String label;
        Direction(String label) { this.label = label; }
    }

    public boolean enabled;
    public Position position = Position.BOTTOM;
    public CenterStyle centerStyle = CenterStyle.SYMMETRIC;
    public ColorMode colorMode = ColorMode.FIXED;
    public int rgb = 0x42C8BD;
    public int endRgb = 0xFFAE55;
    public Direction direction = Direction.AUTO;
    public int speed = 100;
    public int saturation = 100;
    public int glow = 50;
    public int transparency = 55;
    public int amplitude = 100;
    public int barWidth = 74;

    @Override
    public boolean equals(Object other) {
        return other instanceof PulseSettings s && enabled == s.enabled && rgb == s.rgb
                && position == s.position && centerStyle == s.centerStyle
                && colorMode == s.colorMode && transparency == s.transparency
                && amplitude == s.amplitude && barWidth == s.barWidth && endRgb == s.endRgb
                && direction == s.direction && speed == s.speed && saturation == s.saturation && glow == s.glow;
    }

    @Override
    public int hashCode() {
        return Objects.hash(enabled, position, centerStyle, colorMode, rgb, transparency, amplitude, barWidth,
                endRgb, direction, speed, saturation, glow);
    }
}
