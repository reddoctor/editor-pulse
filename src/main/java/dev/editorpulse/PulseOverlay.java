package dev.editorpulse;

import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.event.VisibleAreaEvent;
import com.intellij.openapi.editor.event.VisibleAreaListener;

import javax.swing.JComponent;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;

final class PulseOverlay extends JComponent implements VisibleAreaListener {
    private final PulseService service;
    private final float[] levels;
    private final Editor editor;
    private final MusicMotion motion;
    private int stickyHeight;

    PulseOverlay(Editor editor, PulseService service, float[] levels, MusicMotion motion) {
        this.editor = editor;
        this.motion = motion;
        this.service = service;
        this.levels = levels;
        setFocusable(false);
        editor.getContentComponent().add(this);
        editor.getScrollingModel().addVisibleAreaListener(this);
        position(editor.getScrollingModel().getVisibleArea());
    }

    void removeFrom(Editor editor) {
        editor.getScrollingModel().removeVisibleAreaListener(this);
        JComponent content = editor.getContentComponent();
        content.remove(this);
        content.repaint(getBounds());
    }

    @Override
    public void visibleAreaChanged(VisibleAreaEvent event) {
        position(event.getNewRectangle());
    }

    private void position(Rectangle area) {
        stickyHeight = topInset();
        setBounds(boundsFor(area, service.getState(), stickyHeight));
    }

    private int topInset() {
        return service.getState().position == PulseSettings.Position.TOP ? editor.getStickyLinesPanelHeight() : 0;
    }

    void updateFrame(boolean changed) {
        if (!isShowing()) return;
        // IDEA can update sticky lines after the last visible-area event.
        if (stickyHeight != topInset()) refresh();
        else if (changed) repaint();
    }

    void refresh() {
        position(editor.getScrollingModel().getVisibleArea());
        repaint();
    }

    static Rectangle boundsFor(Rectangle area, PulseSettings settings, int stickyHeight) {
        int w = area.width, h = area.height;
        int depth = Math.min(200, h / 3);
        int side = Math.min(200, w / 3);
        return switch (settings.position) {
            case BOTTOM -> new Rectangle(area.x, area.y + h - depth, w, depth);
            case TOP -> {
                int inset = Math.clamp(stickyHeight, 0, h);
                yield new Rectangle(area.x, area.y + inset, w, Math.min(depth, h - inset));
            }
            case LEFT -> new Rectangle(area.x, area.y, side, h);
            case RIGHT -> new Rectangle(area.x + w - side, area.y, side, h);
            case CENTER -> {
                if (settings.centerStyle == PulseSettings.CenterStyle.RING) {
                    int size = Math.min(480, Math.min(w, h));
                    yield new Rectangle(area.x + (w - size) / 2, area.y + (h - size) / 2, size, size);
                }
                yield new Rectangle(area.x, area.y + h / 2 - depth, w, 2 * depth);
            }
        };
    }

    @Override
    public boolean contains(int x, int y) {
        return false;
    }

    @Override
    protected void paintComponent(Graphics g) {
        var settings = service.getState();
        int[] theme = settings.colorMode == PulseSettings.ColorMode.THEME
                ? ThemeColors.from(editor.getColorsScheme()) : null;
        Spectrum.paint((Graphics2D) g, getWidth(), getHeight(), levels, settings, motion, theme);
    }
}
