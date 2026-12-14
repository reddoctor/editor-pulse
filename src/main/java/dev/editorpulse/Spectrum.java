package dev.editorpulse;

import dev.editorpulse.PulseSettings.ColorMode;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.util.SplittableRandom;

final class Spectrum {
    static final int BANDS = 64;
    private static final long START = System.nanoTime();
    private static final long SEED = new SplittableRandom().nextLong();

    static boolean advance(float[] levels, byte[] frame, ColorMode mode) {
        boolean animated = mode == ColorMode.CYCLE || mode == ColorMode.COLORFUL;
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

    static void paint(Graphics2D g, int width, int height, float[] levels, PulseSettings settings) {
        paint(g, width, height, levels, settings, (System.nanoTime() - START) / 1e9);
    }

    static void paint(Graphics2D g, int width, int height, float[] levels, PulseSettings settings, double seconds) {
        if (width <= 0 || height <= 0 || settings.amplitude == 0 || settings.transparency == 100) return;
        int alpha = Math.round(255 * (100 - settings.transparency) / 100f);
        int rgb = settings.rgb;
        if (settings.colorMode == ColorMode.CYCLE) {
            float[] hsb = Color.RGBtoHSB(rgb >> 16, rgb >> 8 & 255, rgb & 255, null);
            float hue = hsb[0] + (float) (seconds % 12 / 12);
            rgb = Color.HSBtoRGB(hue, Math.max(0.45f, hsb[1]), Math.max(0.5f, hsb[2])) & 0xFFFFFF;
        }
        Color tip = new Color((alpha << 24) | rgb, true);
        Color base = new Color(((alpha / 3) << 24) | rgb, true);
        if (settings.colorMode == ColorMode.GRADIENT) {
            base = tip.darker().darker();
            tip = new Color((tip.getRed() + 255) / 2, (tip.getGreen() + 255) / 2,
                    (tip.getBlue() + 255) / 2, alpha);
        }
        if (settings.colorMode == ColorMode.COLORFUL) {
            g.setPaint(colorful(width, alpha, seconds));
        }
        float step = (float) width / levels.length;
        float bar = step * (settings.barWidth / 100f);
        float scale = height * settings.amplitude / 200f;
        var shape = new RoundRectangle2D.Float();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (int i = 0; i < levels.length; i++) {
            float h = levels[i] * scale;
            if (h < 1) continue;
            float y = height - h;
            float radius = Math.min(Math.min(8, bar), h);
            shape.setRoundRect(i * step + (step - bar) / 2, y, bar, h + radius, radius, radius);
            if (settings.colorMode != ColorMode.COLORFUL) g.setPaint(new GradientPaint(0, y, tip, 0, height, base));
            g.fill(shape);
        }
    }

    private static LinearGradientPaint colorful(int width, int alpha, double seconds) {
        // Derive palettes from time so previews and split editors agree even after missed frames.
        long period = (long) (seconds / 4);
        float t = (float) (seconds / 4 - period);
        t = t * t * (3 - 2 * t);
        var from = new SplittableRandom(SEED + period);
        var to = new SplittableRandom(SEED + period + 1);
        float[] stops = {0, 0.25f, 0.5f, 0.75f, 1};
        Color[] colors = new Color[stops.length];
        float a = from.nextFloat(), b = to.nextFloat();
        for (int i = 0; i < colors.length; i++) {
            float hue = a + (float) Math.IEEEremainder(b - a, 1) * t;
            int rgb = Color.HSBtoRGB(hue, 0.75f, 1) & 0xFFFFFF;
            colors[i] = new Color((alpha << 24) | rgb, true);
            a += from.nextFloat(0.14f, 0.31f);
            b += to.nextFloat(0.14f, 0.31f);
        }
        return new LinearGradientPaint(0, 0, width, 0, stops, colors);
    }
}
