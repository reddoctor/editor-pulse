package dev.editorpulse;

import com.intellij.openapi.editor.colors.EditorColorsManager;
import com.intellij.openapi.editor.colors.EditorFontType;
import com.intellij.openapi.options.SearchableConfigurable;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.ui.ColorPanel;
import com.intellij.ui.SimpleListCellRenderer;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.JBUI;
import dev.editorpulse.PulseSettings.ColorMode;
import dev.editorpulse.PulseSettings.CenterStyle;
import dev.editorpulse.PulseSettings.Direction;
import dev.editorpulse.PulseSettings.Position;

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
        controls.position.setSelectedItem(s.position);
        controls.centerStyle.setSelectedItem(s.centerStyle);
        controls.color.setSelectedColor(new Color(s.rgb));
        controls.endColor.setSelectedColor(new Color(s.endRgb));
        controls.modes.setSelectedItem(s.colorMode);
        controls.direction.setSelectedItem(s.direction);
        controls.speed.setValue(s.speed);
        controls.saturation.setValue(s.saturation);
        controls.glow.setValue(s.glow);
        controls.transparency.setValue(s.transparency);
        controls.amplitude.setValue(s.amplitude);
        controls.barWidth.setValue(s.barWidth);
        controls.updateControls();
        controls.modes.repaint();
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
        final JBCheckBox enabled = new JBCheckBox("在编辑器中显示音频频谱");
        final ComboBox<Position> position = new ComboBox<>(Position.values());
        final ComboBox<CenterStyle> centerStyle = new ComboBox<>(CenterStyle.values());
        final JBLabel styleLabel = new JBLabel("居中样式");
        final ComboBox<ColorMode> modes = new ComboBox<>(ColorMode.values());
        final ComboBox<Direction> direction = new ComboBox<>(Direction.values());
        final ColorPanel color = new ColorPanel();
        final ColorPanel endColor = new ColorPanel();
        final JBLabel second = new JBLabel("次色");
        final JSlider speed = new JSlider(10, 300);
        final JSlider saturation = new JSlider(0, 200);
        final JSlider glow = new JSlider(0, 100);
        final JSlider transparency = new JSlider(0, 100);
        final JSlider amplitude = new JSlider(0, 200);
        final JSlider barWidth = new JSlider(10, 100);
        final JPanel panel;
        final Timer animation;

        Controls() {
            var preview = new JPanel() {
                private final float[] levels = new float[Spectrum.BANDS];
                private final MusicMotion motion = new MusicMotion();

                void advance() {
                    long now = System.nanoTime();
                    double t = now / 1e9;
                    double beat = Math.exp(-10 * (t - Math.floor(t * 2) / 2));
                    double volume = 0.65 + 0.25 * Math.sin(t * 1.8);
                    for (int i = 0; i < levels.length; i++) {
                        double wave = 0.55 + 0.23 * Math.sin(i * 0.27 - t * 3)
                                + 0.13 * Math.sin(i * 0.63 + t * 5) + 0.09 * Math.sin(i * 2.4 - t * 8);
                        levels[i] = (float) Math.min(1, wave * volume + beat * (i < 12 ? 0.65 : 0.15));
                    }
                    motion.update(levels, now);
                    repaint();
                }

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

                    Spectrum.paint((Graphics2D) g, getWidth(), getHeight(), levels, values(), motion, ThemeColors.from(scheme));
                }
            };
            preview.setPreferredSize(JBUI.size(320, 122));
            preview.advance();
            animation = new Timer(40, e -> preview.advance());
            preview.addHierarchyListener(e -> {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) return;
                if (preview.isShowing()) animation.start();
                else animation.stop();
            });

            position.getAccessibleContext().setAccessibleName("显示位置");
            position.setRenderer(labels(value -> value.label));
            centerStyle.getAccessibleContext().setAccessibleName("居中样式");
            centerStyle.setRenderer(labels(value -> value.label));
            position.addActionListener(e -> updateControls());
            Box placement = Box.createHorizontalBox();
            placement.add(position);
            placement.add(Box.createHorizontalStrut(JBUI.scale(16)));
            styleLabel.setLabelFor(centerStyle);
            placement.add(styleLabel);
            placement.add(Box.createHorizontalStrut(JBUI.scale(8)));
            placement.add(centerStyle);
            modes.getAccessibleContext().setAccessibleName("颜色模式");
            modes.setRenderer(new SimpleListCellRenderer<>() {
                @Override
                public void customize(JList<? extends ColorMode> list, ColorMode mode, int index, boolean selected, boolean focused) {
                    if (mode == null) return;
                    setText(mode.label);
                    setIcon(new Icon() {
                        @Override public int getIconWidth() { return JBUI.scale(56); }
                        @Override public int getIconHeight() { return JBUI.scale(12); }
                        @Override public void paintIcon(Component c, Graphics g, int x, int y) {
                            var copy = (Graphics2D) g.create(x, y, getIconWidth(), getIconHeight());
                            try {
                                var settings = values();
                                settings.colorMode = mode;
                                var scheme = EditorColorsManager.getInstance().getGlobalScheme();
                                Spectrum.swatch(copy, getIconWidth(), getIconHeight(), settings, ThemeColors.from(scheme));
                            } finally {
                                copy.dispose();
                            }
                        }
                    });
                }
            });
            direction.getAccessibleContext().setAccessibleName("渐变方向");
            direction.setRenderer(labels(value -> value.label));
            color.setSupportTransparency(false);
            endColor.setSupportTransparency(false);
            color.addActionListener(e -> modes.repaint());
            endColor.addActionListener(e -> modes.repaint());
            saturation.addChangeListener(e -> modes.repaint());
            Box swatch = Box.createHorizontalBox();
            swatch.add(color);
            swatch.add(Box.createHorizontalStrut(JBUI.scale(16)));
            second.setLabelFor(endColor);
            swatch.add(second);
            swatch.add(Box.createHorizontalStrut(JBUI.scale(8)));
            swatch.add(endColor);
            swatch.add(Box.createHorizontalGlue());
            modes.addActionListener(e -> updateControls());
            var primary = new JBLabel("主色");
            var positionLabel = new JBLabel("显示位置");
            panel = FormBuilder.createFormBuilder()
                    .addComponent(enabled)
                    .addTooltip(SystemInfo.isWindows ? "音源为 Windows 默认输出设备正在播放的声音。"
                            : SystemInfo.isMac ? "音源为 macOS 正在播放的声音。首次启用时，请允许录制系统音频。"
                            : AudioCapture.SYSTEMS)
                    .addLabeledComponent(positionLabel, placement, 12)
                    .addLabeledComponent("颜色模式", modes)
                    .addLabeledComponent(primary, swatch)
                    .addLabeledComponent("渐变方向", direction)
                    .addLabeledComponent("颜色变化速度", sliderRow(speed, "颜色变化速度"))
                    .addLabeledComponent("颜色饱和度", sliderRow(saturation, "颜色饱和度"))
                    .addLabeledComponent("发光强度", sliderRow(glow, "发光强度"))
                    .addLabeledComponent("透明度", sliderRow(transparency, "透明度"))
                    .addLabeledComponent("跳动幅度", sliderRow(amplitude, "跳动幅度"))
                    .addLabeledComponent("条形宽度", sliderRow(barWidth, "条形宽度"))
                    .addComponent(new JBLabel("模拟预览"), 12)
                    .addComponent(preview)
                    .addComponentFillVertically(new JPanel(), 0)
                    .getPanel();
            primary.setLabelFor(color);
            positionLabel.setLabelFor(position);
        }

        private void updateControls() {
            boolean centered = position.getSelectedItem() == Position.CENTER;
            centerStyle.setEnabled(centered);
            styleLabel.setEnabled(centered);
            ColorMode mode = (ColorMode) modes.getSelectedItem();
            boolean twoColors = mode == ColorMode.CUSTOM || mode == ColorMode.MIRROR || mode == ColorMode.PEAK;
            color.setEnabled(twoColors || switch (mode) {
                case FIXED, CYCLE, GRADIENT, BREATH, NEON, BEAT -> true;
                default -> false;
            });
            endColor.setEnabled(twoColors);
            second.setEnabled(twoColors);
            speed.setEnabled(switch (mode) {
                case CYCLE, COLORFUL, RAINBOW, AURORA, BREATH -> true;
                default -> false;
            });
            direction.setEnabled(switch (mode) {
                case GRADIENT, COLORFUL, RAINBOW, AURORA, CUSTOM, THEME -> true;
                default -> false;
            });
            glow.setEnabled(mode == ColorMode.NEON);
        }

        private static <T> SimpleListCellRenderer<T> labels(java.util.function.Function<T, String> label) {
            return new SimpleListCellRenderer<>() {
                @Override
                public void customize(JList<? extends T> list, T value, int index, boolean selected, boolean focused) {
                    setText(value == null ? "" : label.apply(value));
                }
            };
        }

        private static JPanel sliderRow(JSlider slider, String name) {
            slider.getAccessibleContext().setAccessibleName(name);
            JBLabel value = new JBLabel("300%", SwingConstants.RIGHT);
            value.setPreferredSize(value.getPreferredSize());
            value.setText(slider.getValue() + "%");
            slider.addChangeListener(e -> value.setText(slider.getValue() + "%"));
            value.setEnabled(slider.isEnabled());
            slider.addPropertyChangeListener("enabled", e -> value.setEnabled(slider.isEnabled()));
            JPanel row = new JPanel(new BorderLayout(JBUI.scale(8), 0));
            row.add(slider, BorderLayout.CENTER);
            row.add(value, BorderLayout.LINE_END);
            return row;
        }

        PulseSettings values() {
            PulseSettings s = new PulseSettings();
            s.enabled = enabled.isSelected();
            s.position = (Position) position.getSelectedItem();
            s.centerStyle = (CenterStyle) centerStyle.getSelectedItem();
            s.colorMode = (ColorMode) modes.getSelectedItem();
            s.direction = (Direction) direction.getSelectedItem();
            s.rgb = color.getSelectedColor().getRGB() & 0xFFFFFF;
            s.endRgb = endColor.getSelectedColor().getRGB() & 0xFFFFFF;
            s.speed = speed.getValue();
            s.saturation = saturation.getValue();
            s.glow = glow.getValue();
            s.transparency = transparency.getValue();
            s.amplitude = amplitude.getValue();
            s.barWidth = barWidth.getValue();
            return s;
        }
    }
}
