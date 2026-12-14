package dev.editorpulse;

import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.EditorKind;

import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

@Service(Service.Level.APP)
@State(name = "EditorPulse", storages = @Storage("editorPulse.xml"))
public final class PulseService implements PersistentStateComponent<PulseSettings>, Disposable {
    private final Map<Editor, PulseOverlay> overlays = new IdentityHashMap<>();
    private final float[] levels = new float[Spectrum.BANDS];
    private MusicMotion motion = new MusicMotion();
    private final Timer timer = new Timer(33, e -> tick());
    private volatile PulseSettings state = new PulseSettings();
    private AudioCapture capture;
    private boolean disposed;

    static PulseService getInstance() {
        return ApplicationManager.getApplication().getService(PulseService.class);
    }

    @Override
    public PulseSettings getState() {
        return state;
    }

    @Override
    public void loadState(PulseSettings saved) {
        if (saved.position == null) saved.position = PulseSettings.Position.BOTTOM;
        if (saved.centerStyle == null) saved.centerStyle = PulseSettings.CenterStyle.SYMMETRIC;
        if (saved.colorMode == null) saved.colorMode = PulseSettings.ColorMode.FIXED;
        if (saved.direction == null) saved.direction = PulseSettings.Direction.AUTO;
        saved.rgb &= 0xFFFFFF;
        saved.endRgb &= 0xFFFFFF;
        saved.speed = Math.clamp(saved.speed, 10, 300);
        saved.saturation = Math.clamp(saved.saturation, 0, 200);
        saved.glow = Math.clamp(saved.glow, 0, 100);
        saved.transparency = Math.clamp(saved.transparency, 0, 100);
        saved.amplitude = Math.clamp(saved.amplitude, 0, 200);
        saved.barWidth = Math.clamp(saved.barWidth, 10, 100);
        state = saved;
        SwingUtilities.invokeLater(() -> {
            if (!disposed && state == saved) apply(saved);
        });
    }

    void apply(PulseSettings next) {
        state = next;
        if (!active()) {
            clear();
            return;
        }
        for (Editor editor : EditorFactory.getInstance().getAllEditors()) attach(editor);
        overlays.values().forEach(PulseOverlay::refresh);
    }

    private boolean active() {
        return !disposed && state.enabled && state.amplitude > 0 && state.transparency < 100;
    }

    void attach(Editor editor) {
        if (!active() || editor.isDisposed() || editor.getEditorKind() != EditorKind.MAIN_EDITOR) return;
        overlays.computeIfAbsent(editor, key -> new PulseOverlay(key, this, levels, motion));
        if (!timer.isRunning()) timer.start();
    }

    void detach(Editor editor) {
        PulseOverlay overlay = overlays.remove(editor);
        if (overlay != null) overlay.removeFrom(editor);
        if (overlays.isEmpty()) stop();
    }

    private void tick() {
        if (overlays.isEmpty()) return;
        if (capture == null) {
            if (overlays.values().stream().noneMatch(PulseOverlay::isShowing)) return;
            capture = new AudioCapture();
            capture.start(this::failed);
        }
        if (Spectrum.advance(levels, capture.frame(), state.colorMode)) {
            motion.update(levels, System.nanoTime());
            for (PulseOverlay overlay : overlays.values()) if (overlay.isShowing()) overlay.repaint();
        }
    }

    private void failed(AudioCapture source, Exception error) {
        if (source != capture) return;
        Logger.getInstance(PulseService.class).warn("Cannot capture system audio", error);
        state.enabled = false;
        clear();
        NotificationGroupManager.getInstance().getNotificationGroup("Editor Pulse")
                .createNotification("音频可视化已停止", AudioCapture.errorHint() + "详细错误见 IDEA 日志。", NotificationType.WARNING)
                .notify(null);
    }

    private void stop() {
        timer.stop();
        if (capture != null) capture.close();
        capture = null;
        Arrays.fill(levels, 0);
        motion = new MusicMotion();
    }

    private void clear() {
        stop();
        overlays.forEach((editor, overlay) -> overlay.removeFrom(editor));
        overlays.clear();
    }

    @Override
    public void dispose() {
        disposed = true;
        clear();
    }
}
