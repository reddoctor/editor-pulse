package dev.editorpulse;

import com.intellij.openapi.editor.colors.EditorColorsManager;
import com.intellij.openapi.editor.colors.EditorFontType;
import com.intellij.openapi.options.SearchableConfigurable;
import com.intellij.ui.ColorPanel;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.JBUI;

import javax.swing.*;
import java.awt.*;
import java.awt.event.HierarchyEvent;

public final class PulseConfigurable implements SearchableConfigurable {
    private Controls controls;

    @Override public String getId() { return "dev.editorpulse.settings"; }
    @Override public String getDisplayName() { return "音频可视化"; }

    @Override
    public JComponent createComponent() {
        controls = new Controls();
        reset();
        return controls.panel;
    }

    @Override
    public void reset() {
        if (controls == null) return;
        PulseSettings s = PulseService.getInstance().getState();
        controls.enabled.setSelected(s.enabled);
        controls.color.setSelectedColor(new Color(s.rgb));
        controls.transparency.setValue(s.transparency);
        controls.amplitude.setValue(s.amplitude);
    }

    @Override
    public boolean isModified() {
        return controls != null && !controls.values().equals(PulseService.getInstance().getState());
    }

    @Override
    public void apply() {
        if (controls != null) PulseService.getInstance().apply(controls.values());
    }

    @Override
    public void disposeUIResources() {
        if (controls != null) controls.animation.stop();
        controls = null;
    }

    private static final class Controls {
        final JBCheckBox enabled = new JBCheckBox("在编辑器底部显示音频频谱");
        final ColorPanel color = new ColorPanel();
        final JSlider transparency = new JSlider(0, 100);
        final JSlider amplitude = new JSlider(0, 200);
        final JPanel panel;
        final Timer animation;

        Controls() {
            JPanel preview = new JPanel() {
                private final float[] levels = new float[Spectrum.BANDS];

                @Override
                protected void paintComponent(Graphics g) {
                    var scheme = EditorColorsManager.getInstance().getGlobalScheme();
                    g.setColor(scheme.getDefaultBackground());
                    g.fillRect(0, 0, getWidth(), getHeight());
                    g.setFont(scheme.getFont(EditorFontType.PLAIN));
                    g.setColor(scheme.getDefaultForeground());
                    int line = g.getFontMetrics().getHeight();
                    int x = JBUI.scale(14);
                    g.drawString("void play() {", x, line + x);
                    g.drawString("    player.start();", x, 2 * line + x);
                    g.drawString("}", x, 3 * line + x);

                    double t = System.nanoTime() / 1e9;
                    for (int i = 0; i < levels.length; i++) {
                        levels[i] = (float) (0.50 + 0.24 * Math.sin(i * 0.27 - t * 3)
                                + 0.15 * Math.sin(i * 0.63 + t * 5) + 0.10 * Math.sin(i * 2.4 - t * 8));
                    }
                    Spectrum.paint((Graphics2D) g, getWidth(), getHeight(), levels, values());
                }
            };
            preview.setPreferredSize(JBUI.size(350, 128));
            animation = new Timer(40, e -> preview.repaint());
            preview.addHierarchyListener(e -> {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) return;
                if (preview.isShowing()) animation.start();
                else animation.stop();
            });

            color.setSupportTransparency(false);
            JPanel swatch = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
            swatch.add(color);
            panel = FormBuilder.createFormBuilder()
                    .addComponent(enabled)
                    .addTooltip("音源为 macOS 正在播放的声音。首次启用时，请允许录制系统音频。")
                    .addLabeledComponent("频谱颜色", swatch, 16)
                    .addLabeledComponent("透明度", sliderRow(transparency, "透明度"))
                    .addLabeledComponent("跳动幅度", sliderRow(amplitude, "跳动幅度"))
                    .addComponent(new JBLabel("模拟预览"), 16)
                    .addComponent(preview)
                    .addComponentFillVertically(new JPanel(), 0)
                    .getPanel();
        }

        private static JPanel sliderRow(JSlider slider, String name) {
            slider.getAccessibleContext().setAccessibleName(name);
            JBLabel value = new JBLabel("200%", SwingConstants.RIGHT);
            value.setPreferredSize(value.getPreferredSize());
            value.setText(slider.getValue() + "%");
            slider.addChangeListener(e -> value.setText(slider.getValue() + "%"));
            JPanel row = new JPanel(new BorderLayout(JBUI.scale(8), 0));
            row.add(slider, BorderLayout.CENTER);
            row.add(value, BorderLayout.LINE_END);
            return row;
        }

        PulseSettings values() {
            PulseSettings s = new PulseSettings();
            s.enabled = enabled.isSelected();
            s.rgb = color.getSelectedColor().getRGB() & 0xFFFFFF;
            s.transparency = transparency.getValue();
            s.amplitude = amplitude.getValue();
            return s;
        }
    }
}
