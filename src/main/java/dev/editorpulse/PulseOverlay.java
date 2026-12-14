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

    PulseOverlay(Editor editor, PulseService service, float[] levels) {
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
        int height = Math.min(200, area.height / 3);
        setBounds(area.x, area.y + area.height - height, area.width, height);
    }

    @Override
    public boolean contains(int x, int y) {
        return false;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            Spectrum.paint(copy, getWidth(), getHeight(), levels, service.getState());
        } finally {
            copy.dispose();
        }
    }
}
