package dev.editorpulse;

final class MusicMotion {
    private float bassAverage;
    private float previousBass;
    private long lastBeat;
    float beatHue;
    float energy;

    void update(float[] levels, long now) {
        float bass = 0, sum = 0, peak = 0;
        for (int i = 0; i < levels.length; i++) {
            float level = levels[i];
            if (i < 12) bass += level * level;
            sum += level * level;
            peak = Math.max(peak, level);
        }
        energy = 0.65f * (float) Math.sqrt(sum / levels.length) + 0.35f * peak;
        // Count a bass attack only once, even if the note stays loud for several frames.
        bass = (float) Math.sqrt(bass / 12);
        if (bass > 0.12f && bass > bassAverage * 1.18f && bass - previousBass > 0.055f
                && (lastBeat == 0 || now - lastBeat >= 210_000_000L)) {
            beatHue = (beatHue + 0.381966f) % 1;
            lastBeat = now;
        }
        bassAverage += 0.09f * (bass - bassAverage);
        previousBass = bass;
    }
}
