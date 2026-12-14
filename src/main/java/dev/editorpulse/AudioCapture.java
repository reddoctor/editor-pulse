package dev.editorpulse;

import com.intellij.ide.plugins.PluginManagerCore;
import com.intellij.openapi.extensions.PluginId;
import com.intellij.openapi.util.SystemInfo;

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

    static final String SYSTEMS = "支持 Windows 10/11（x64）和 macOS 14.2 及以上版本。";

    static String errorHint() {
        if (SystemInfo.isWindows) return "请确认 Windows 默认输出设备可用，并重新启用频谱。";
        if (SystemInfo.isMac) return "请确认 macOS 14.2 及以上版本已允许录制系统音频，并重新启用频谱。";
        return SYSTEMS;
    }

    void start(BiConsumer<AudioCapture, Exception> failure) {
        Thread.ofVirtual().name("Editor Pulse audio").start(() -> {
            try {
                var plugin = PluginManagerCore.getPlugin(PluginId.getId("dev.editorpulse"));
                if (plugin == null || closed) return;
                if (!SystemInfo.isMac && !SystemInfo.isWindows) throw new IOException(SYSTEMS);
                Path helper = plugin.getPluginPath().resolve(SystemInfo.isWindows ? "bin/PulseAudio.exe" : "bin/PulseAudio");
                if (SystemInfo.isMac && !Files.isExecutable(helper) && !helper.toFile().setExecutable(true, true)) {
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
