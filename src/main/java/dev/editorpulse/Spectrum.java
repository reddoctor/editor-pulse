package dev.editorpulse;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;

final class Spectrum {
    static final int BANDS = 64;

    static boolean advance(float[] levels, byte[] frame) {
        boolean changed = false;
        for (int i = 0; i < levels.length; i++) {
            float target = frame == null ? 0 : Byte.toUnsignedInt(frame[i]) / 255f;
            float old = levels[i];
            // Follow sharp attacks, then let each peak fall away gradually.
            float next = old + (target - old) * (target > old ? 0.74f : 0.22f);
            if (Math.abs(next - target) < 0.002f) next = target;
            levels[i] = next;
            changed |= next != old;
        }
        return changed;
    }

    static void paint(Graphics2D g, int width, int height, float[] levels, PulseSettings settings) {
        if (width <= 0 || height <= 0 || settings.amplitude == 0 || settings.transparency == 100) return;
        int alpha = Math.round(255 * (100 - settings.transparency) / 100f);
        Color tip = new Color((alpha << 24) | settings.rgb, true);
        Color base = new Color(((alpha / 3) << 24) | settings.rgb, true);
        float step = (float) width / levels.length;
        float bar = step * 0.74f;
        float scale = height * settings.amplitude / 200f;
        var shape = new RoundRectangle2D.Float();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (int i = 0; i < levels.length; i++) {
            float h = levels[i] * scale;
            if (h < 1) continue;
            float y = height - h;
            float radius = Math.min(Math.min(8, bar), h);
            shape.setRoundRect(i * step + (step - bar) / 2, y, bar, h + radius, radius, radius);
            g.setPaint(new GradientPaint(0, y, tip, 0, height, base));
            g.fill(shape);
        }
    }
}
