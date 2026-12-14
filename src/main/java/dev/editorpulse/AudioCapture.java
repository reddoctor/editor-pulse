package dev.editorpulse;

import com.intellij.ide.plugins.PluginManagerCore;
import com.intellij.openapi.extensions.PluginId;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BiConsumer;

final class AudioCapture {
    private volatile Process process;
    private volatile boolean closed;
    private volatile byte[] latest;
    private volatile long lastFrame;

    void start(BiConsumer<AudioCapture, Exception> failure) {
        Thread.ofVirtual().name("Editor Pulse audio").start(() -> {
            try {
                var plugin = PluginManagerCore.getPlugin(PluginId.getId("dev.editorpulse"));
                if (plugin == null || closed) return;
                Path helper = plugin.getPluginPath().resolve("bin/PulseAudio");
                if (!Files.isExecutable(helper) && !helper.toFile().setExecutable(true, true)) {
                    throw new IOException("Cannot execute " + helper);
                }
                read(new ProcessBuilder(helper.toString()).start());
            } catch (IOException | RuntimeException e) {
                if (!closed) SwingUtilities.invokeLater(() -> failure.accept(this, e));
            } finally {
                if (process != null) process.destroy();
            }
        });
    }

    private void read(Process child) throws IOException {
        process = child;
        try (var input = child.getInputStream(); var error = child.getErrorStream()) {
            while (!closed) {
                byte[] frame = input.readNBytes(Spectrum.BANDS);
                if (frame.length != Spectrum.BANDS) {
                    throw new IOException("PulseAudio stopped: " + new String(error.readNBytes(2048), StandardCharsets.UTF_8));
                }
                latest = frame;
                lastFrame = System.nanoTime();
            }
        }
    }

    byte[] frame() {
        return System.nanoTime() - lastFrame < 150_000_000L ? latest : null;
    }

    void close() {
        closed = true;
        Process child = process;
        if (child != null) child.toHandle().destroy();
    }
}
