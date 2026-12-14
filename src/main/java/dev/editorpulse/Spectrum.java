package dev.editorpulse;

import dev.editorpulse.PulseSettings.ColorMode;
import dev.editorpulse.PulseSettings.CenterStyle;
import dev.editorpulse.PulseSettings.Direction;
import dev.editorpulse.PulseSettings.Position;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint;
import java.awt.Paint;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.util.SplittableRandom;

final class Spectrum {
    static final int BANDS = 64;
    private static final long START = System.nanoTime();
    private static final long SEED = new SplittableRandom().nextLong();

    static boolean advance(float[] levels, byte[] frame, ColorMode mode) {
        boolean animated = switch (mode) {
            case CYCLE, COLORFUL, RAINBOW, BREATH, AURORA -> true;
            default -> false;
        };
        boolean changed = false;
        for (int i = 0; i < levels.length; i++) {
            float target = frame == null ? 0 : Byte.toUnsignedInt(frame[i]) / 255f;
            float old = levels[i];
            // Follow sharp attacks, then let each peak fall away gradually.
            float next = old + (target - old) * (target > old ? 0.74f : 0.22f);
            if (Math.abs(next - target) < 0.002f) next = target;
            levels[i] = next;
            changed |= next != old || (animated && next > 0);
        }
        return changed;
    }

    static void paint(Graphics2D g, int width, int height, float[] levels, PulseSettings settings,
                      MusicMotion motion, int[] theme) {
        paint(g, width, height, levels, settings, motion, theme, (System.nanoTime() - START) / 1e9);
    }

    static void paint(Graphics2D target, int width, int height, float[] levels, PulseSettings settings,
                      MusicMotion motion, int[] theme, double seconds) {
        if (width <= 0 || height <= 0 || settings.amplitude == 0 || settings.transparency == 100) return;
        Graphics2D g = (Graphics2D) target.create();
        try {
            // Draw in bar coordinates: x follows frequency, negative y follows amplitude.
            boolean sideways = settings.position == Position.LEFT || settings.position == Position.RIGHT;
            boolean centered = settings.position == Position.CENTER;
            switch (settings.position) {
                case BOTTOM -> g.translate(0, height);
                case TOP -> g.scale(1, -1);
                case LEFT -> g.rotate(Math.PI / 2);
                case RIGHT -> {
                    g.translate(width, 0);
                    g.scale(-1, 1);
                    g.rotate(Math.PI / 2);
                }
                case CENTER -> g.translate(settings.centerStyle == CenterStyle.RING ? width / 2d : 0, height / 2d);
            }
            float span = sideways ? height : width;
            float depth = sideways ? width : centered ? height / 2f : height;
            float inner = 0;
            if (centered && settings.centerStyle == CenterStyle.RING) {
                float outer = Math.min(width, height) / 2f;
                inner = outer * 0.52f;
                span = (float) (2 * Math.PI * inner);
                depth = outer - inner;
            }
            paintBars(g, span, depth, inner, levels, settings, motion, theme, seconds);
        } finally {
            g.dispose();
        }
    }

    private static void paintBars(Graphics2D g, float span, float depth, float inner, float[] levels,
                                  PulseSettings settings, MusicMotion motion, int[] theme, double seconds) {
        boolean symmetric = settings.position == Position.CENTER && settings.centerStyle == CenterStyle.SYMMETRIC;
        int alpha = Math.round(255 * (100 - settings.transparency) / 100f);
        Color[] colors = palette(settings, motion, theme, seconds * settings.speed / 100, alpha);
        Direction direction = direction(settings);
        float[] stops = stops(colors.length, settings.colorMode);
        Paint horizontal = direction == Direction.VERTICAL ? null : across(span, colors, stops, direction);
        float glow = settings.colorMode == ColorMode.NEON ? settings.glow / 100f : 0;
        float step = span / levels.length;
        float bar = step * (settings.barWidth / 100f);
        float scale = depth * settings.amplitude / 200f;
        var center = inner > 0 ? g.getTransform() : null;
        var shape = new RoundRectangle2D.Float();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (int i = 0; i < levels.length; i++) {
            float h = levels[i] * scale;
            if (h < 1) continue;
            float radius = Math.min(Math.min(8, bar), h);
            float x = i * step + (step - bar) / 2;
            if (inner > 0) {
                // Keep x in the unrolled spectrum so the gradient wraps around the circle.
                g.setTransform(center);
                g.rotate(i * 2 * Math.PI / levels.length);
                g.translate(-x - bar / 2, -inner);
            }
            float length = symmetric ? 2 * h : inner > 0 ? h : h + radius;
            if (glow > 0) {
                for (int layer = 3; layer > 0; layer--) {
                    float pad = layer * glow * 3;
                    int intensity = Math.round(alpha * glow * 0.32f / layer);
                    g.setColor(withAlpha(colors[0].getRGB(), intensity));
                    shape.setRoundRect(x - pad, -h - pad, bar + 2 * pad, length + 2 * pad,
                            radius + 2 * pad, radius + 2 * pad);
                    g.fill(shape);
                }
            }
            shape.setRoundRect(x, -h, bar, length, radius, radius);
            g.setPaint(horizontal != null ? horizontal : new LinearGradientPaint(0, 0, 0, -h, stops, colors,
                    symmetric ? MultipleGradientPaint.CycleMethod.REFLECT : MultipleGradientPaint.CycleMethod.NO_CYCLE));
            g.fill(shape);
        }
    }

    static void swatch(Graphics2D g, int width, int height, PulseSettings settings, int[] theme) {
        if (width <= 0 || height <= 0) return;
        Color[] colors = switch (settings.colorMode) {
            case ENERGY -> tint(new Color[]{new Color(0x398AFF), new Color(0x36D685), new Color(0xFF5629)}, settings.saturation, 255);
            case CYCLE, BEAT -> tint(rainbow(0), settings.saturation, 255);
            default -> palette(settings, new MusicMotion(), theme, 0, 255);
        };
        g.setPaint(across(width, colors, stops(colors.length, settings.colorMode), direction(settings)));
        g.fillRoundRect(0, 0, width, height, 4, 4);
    }

    private static Direction direction(PulseSettings settings) {
        return switch (settings.colorMode) {
            case BANDS -> Direction.HORIZONTAL;
            case MIRROR -> Direction.CENTER;
            case COLORFUL, RAINBOW, AURORA, THEME, CUSTOM, GRADIENT -> settings.direction == Direction.AUTO
                    ? (settings.colorMode == ColorMode.GRADIENT ? Direction.VERTICAL : Direction.HORIZONTAL)
                    : settings.direction;
            default -> Direction.VERTICAL;
        };
    }

    private static Paint across(float width, Color[] colors, float[] stops, Direction direction) {
        if (direction == Direction.CENTER) {
            return new LinearGradientPaint(width / 2f, 0, width, 0, stops, colors, MultipleGradientPaint.CycleMethod.REFLECT);
        }
        return new LinearGradientPaint(0, 0, width, 0, stops, colors);
    }

    private static float[] stops(int count, ColorMode mode) {
        if (mode == ColorMode.PEAK) return new float[]{0, 0.86f, 0.91f, 1};
        float[] result = new float[count];
        for (int i = 0; i < count; i++) result[i] = i / (float) (count - 1);
        return result;
    }

    private static Color[] palette(PulseSettings s, MusicMotion motion, int[] theme, double t, int alpha) {
        Color primary = new Color(s.rgb), secondary = new Color(s.endRgb);
        Color[] colors = switch (s.colorMode) {
            case FIXED -> fade(primary);
            case CYCLE, BEAT -> {
                float[] hsb = hsb(primary);
                float shift = s.colorMode == ColorMode.CYCLE ? (float) (t % 12 / 12) : motion.beatHue;
                yield fade(Color.getHSBColor(hsb[0] + shift, Math.max(0.45f, hsb[1]), Math.max(0.5f, hsb[2])));
            }
            case GRADIENT -> new Color[]{primary.darker().darker(), mix(primary, Color.WHITE, 0.5f)};
            case COLORFUL -> colorful(t);
            case RAINBOW -> rainbow(t);
            case ENERGY -> fade(Color.getHSBColor(0.61f - 0.58f * Math.min(1, motion.energy * 1.5f), 0.84f, 1));
            case BANDS -> new Color[]{new Color(0xFF535D), new Color(0x27DE90), new Color(0x448AFF)};
            case BREATH -> {
                float brightness = 0.32f + 0.68f * Math.min(1, motion.energy * 1.5f)
                        * (0.78f + 0.22f * (float) Math.cos(t * Math.PI / 2));
                yield fade(mix(Color.BLACK, primary, brightness));
            }
            case NEON -> new Color[]{primary, mix(primary, Color.WHITE, 0.42f)};
            case AURORA -> {
                var cyan = new Color(0x4DEADB);
                var blue = new Color(0x568AFE);
                var violet = new Color(0xAF84F3);
                float wave = 0.5f + 0.5f * (float) Math.sin(t * Math.PI / 8);
                yield new Color[]{mix(cyan, blue, wave), mix(blue, violet, wave), mix(violet, cyan, wave), mix(cyan, blue, wave)};
            }
            case MIRROR, CUSTOM -> new Color[]{primary, secondary};
            case PEAK -> new Color[]{primary, primary, secondary, secondary};
            case THEME -> theme == null ? new Color[]{primary, secondary}
                    : new Color[]{new Color(theme[0]), new Color(theme[1]), new Color(theme[2]), new Color(theme[3])};
        };
        return tint(colors, s.saturation, alpha);
    }

    private static Color[] tint(Color[] colors, int saturation, int alpha) {
        for (int i = 0; i < colors.length; i++) {
            Color c = colors[i];
            int rgb = c.getRGB();
            if (saturation != 100) {
                float[] hsb = hsb(c);
                rgb = Color.HSBtoRGB(hsb[0], Math.min(1, hsb[1] * saturation / 100), hsb[2]);
            }
            colors[i] = withAlpha(rgb, Math.round(alpha * c.getAlpha() / 255f));
        }
        return colors;
    }

    private static Color withAlpha(int rgb, int alpha) {
        return new Color((alpha << 24) | (rgb & 0xFFFFFF), true);
    }

    private static Color[] fade(Color color) {
        return new Color[]{withAlpha(color.getRGB(), 85), color};
    }

    private static float[] hsb(Color color) {
        return Color.RGBtoHSB(color.getRed(), color.getGreen(), color.getBlue(), null);
    }

    private static Color mix(Color a, Color b, float t) {
        return new Color(Math.round(a.getRed() * (1 - t) + b.getRed() * t),
                Math.round(a.getGreen() * (1 - t) + b.getGreen() * t),
                Math.round(a.getBlue() * (1 - t) + b.getBlue() * t));
    }

    private static Color[] rainbow(double t) {
        Color[] colors = new Color[7];
        for (int i = 0; i < colors.length; i++) colors[i] = Color.getHSBColor(i / 6f - (float) (t % 8 / 8), 0.85f, 1);
        return colors;
    }

    private static Color[] colorful(double seconds) {
        // Derive palettes from time so previews and split editors agree even after missed frames.
        long period = (long) (seconds / 4);
        float t = (float) (seconds / 4 - period);
        t = t * t * (3 - 2 * t);
        var from = new SplittableRandom(SEED + period);
        var to = new SplittableRandom(SEED + period + 1);
        Color[] colors = new Color[5];
        float a = from.nextFloat(), b = to.nextFloat();
        for (int i = 0; i < colors.length; i++) {
            float hue = a + (float) Math.IEEEremainder(b - a, 1) * t;
            colors[i] = Color.getHSBColor(hue, 0.75f, 1);
            a += from.nextFloat(0.14f, 0.31f);
            b += to.nextFloat(0.14f, 0.31f);
        }
        return colors;
    }
}
