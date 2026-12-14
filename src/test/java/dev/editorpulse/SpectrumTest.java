package dev.editorpulse;

import dev.editorpulse.PulseSettings.ColorMode;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Arrays;

public final class SpectrumTest {
    public static void main(String[] args) {
        byte[] frame = new byte[64];
        float[] levels = new float[Spectrum.BANDS];
        for (ColorMode mode : ColorMode.values()) assert !Spectrum.advance(levels, frame, mode);
        frame[1] = (byte) 255;
        for (int i = 0; i < 10; i++) Spectrum.advance(levels, frame, ColorMode.FIXED);
        assert levels[1] == 1 && levels[0] == 0;
        assert !Spectrum.advance(levels, frame, ColorMode.FIXED);
        assert !Spectrum.advance(levels, frame, ColorMode.GRADIENT);
        assert Spectrum.advance(levels, frame, ColorMode.CYCLE);
        assert Spectrum.advance(levels, frame, ColorMode.COLORFUL);

        var settings = new PulseSettings();
        settings.rgb = 0xFF0000;
        settings.transparency = 0;
        var image = draw(settings, levels);
        assert image.getRGB(15, 45) == 0 && image.getRGB(5, 90) == 0;
        assert (image.getRGB(15, 55) & 0xFFFFFF) == settings.rgb;
        settings.amplitude = 200;
        int alpha = draw(settings, levels).getRGB(15, 20) >>> 24;
        assert alpha > 200;
        settings.transparency = 50;
        int faded = draw(settings, levels).getRGB(15, 20) >>> 24;
        assert Math.abs(2 * faded - alpha) <= 2;
        settings.transparency = 100;
        assert draw(settings, levels).getRGB(15, 20) == 0;
        settings.transparency = 0;
        settings.amplitude = 0;
        assert draw(settings, levels).getRGB(15, 99) == 0;

        assert Spectrum.advance(levels, null, ColorMode.CYCLE) && levels[1] > 0 && levels[1] < 1;
        for (int i = 0; i < 40; i++) Spectrum.advance(levels, null, ColorMode.CYCLE);
        assert levels[1] == 0 && !Spectrum.advance(levels, null, ColorMode.CYCLE);

        Arrays.fill(levels, 1);
        settings.amplitude = 200;
        settings.colorMode = ColorMode.CYCLE;
        var cycle = draw(settings, levels, 0);
        int red = cycle.getRGB(15, 50);
        assert red == cycle.getRGB(315, 50);
        assert red != draw(settings, levels, 6).getRGB(15, 50);
        assert red == draw(settings, levels, 12).getRGB(15, 50);

        settings.colorMode = ColorMode.GRADIENT;
        var gradient = draw(settings, levels);
        assert new Color(gradient.getRGB(15, 10)).getRed() > new Color(gradient.getRGB(15, 90)).getRed();
        assert gradient.getRGB(15, 50) == gradient.getRGB(315, 50);

        settings.colorMode = ColorMode.COLORFUL;
        settings.transparency = 50;
        var start = draw(settings, levels, 0);
        var before = draw(settings, levels, 3.999);
        var after = draw(settings, levels, 4);
        assert (start.getRGB(5, 50) >>> 24) == 128;
        assert start.getRGB(5, 50) != start.getRGB(165, 50);
        boolean changed = false;
        for (int x = 5; x < 640; x += 10) {
            changed |= start.getRGB(x, 50) != after.getRGB(x, 50);
            for (int shift = 0; shift < 24; shift += 8) {
                assert Math.abs((before.getRGB(x, 50) >> shift & 255) - (after.getRGB(x, 50) >> shift & 255)) <= 3;
            }
        }
        assert changed;
        assert settings.barWidth == 74;
        for (ColorMode mode : ColorMode.values()) {
            settings.colorMode = mode;
            settings.barWidth = 10;
            var narrow = draw(settings, levels);
            assert narrow.getRGB(12, 50) == 0 && narrow.getRGB(15, 50) != 0;
            settings.barWidth = 100;
            var wide = draw(settings, levels);
            assert wide.getRGB(10, 50) != 0 && wide.getRGB(19, 50) != 0;
        }
        System.out.println("Spectrum: four color modes, width, continuity, transparency and decay passed");
    }

    private static BufferedImage draw(PulseSettings settings, float[] levels) {
        return draw(settings, levels, 0);
    }

    private static BufferedImage draw(PulseSettings settings, float[] levels, double seconds) {
        var image = new BufferedImage(640, 100, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        Spectrum.paint(g, 640, 100, levels, settings, seconds);
        g.dispose();
        return image;
    }
}
