package dev.editorpulse;

import java.awt.image.BufferedImage;

public final class SpectrumTest {
    public static void main(String[] args) {
        byte[] frame = new byte[64];
        float[] levels = new float[Spectrum.BANDS];
        assert !Spectrum.advance(levels, frame);
        frame[1] = (byte) 255;
        for (int i = 0; i < 10; i++) Spectrum.advance(levels, frame);
        assert levels[1] == 1 && levels[0] == 0;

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

        assert Spectrum.advance(levels, null) && levels[1] > 0 && levels[1] < 1;
        for (int i = 0; i < 40; i++) Spectrum.advance(levels, null);
        assert levels[1] == 0 && !Spectrum.advance(levels, null);
        System.out.println("Spectrum: rendering and decay checks passed");
    }

    private static BufferedImage draw(PulseSettings settings, float[] levels) {
        var image = new BufferedImage(640, 100, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        Spectrum.paint(g, 640, 100, levels, settings);
        g.dispose();
        return image;
    }
}
