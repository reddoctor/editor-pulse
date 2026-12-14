# Editor Pulse

把 Mac 上正在播放的声音显示为代码编辑器底部的 64 段频谱。多个编辑器共用一份音频数据，频谱不占用代码行，也不接收鼠标点击。

## 安装与使用

需要 macOS 14.2 或更高版本（Intel 或 Apple 芯片）和 IntelliJ IDEA 2026.3（构建号 263）或更高版本。

1. 打开 IDEA 的「设置 → 插件 → 齿轮 → 管理插件仓库」，点击 `+`，添加以下地址并确认：

   ```text
   https://raw.githubusercontent.com/reddoctor/editor-pulse/main/updatePlugins.xml
   ```

2. 返回插件页，搜索 `Editor Pulse` 并安装。也可从 [GitHub Releases](https://github.com/reddoctor/editor-pulse/releases/latest/download/EditorPulse.zip) 下载 `EditorPulse.zip`，通过「从磁盘安装插件」选择该 ZIP，无需解压。若 IDE 提示重启，按提示操作。
3. 打开「设置 → 编辑器 → 常规 → 音频可视化」，勾选「在编辑器底部显示音频频谱」。选择颜色模式，调整透明度、跳动幅度和条形宽度，查看模拟预览后点击「应用」。
4. 打开一个代码文件并播放音乐。首次使用时，按 macOS 提示允许录制系统音频。插件只在本机处理音频，不使用麦克风，不保存或上传音频。

| 颜色模式 | 效果 |
| --- | --- |
| 固定单色（默认） | 沿用所选颜色，柱底更透明。 |
| 单色循环 | 整排频谱同色，以所选色相为基准，每 12 秒循环一圈。 |
| 炫彩变幻 | 从左到右呈现多色渐变，每 4 秒平滑过渡到下一组随机配色。切换回来仍保留原来的选色。 |
| 单色渐变 | 同一颜色从柱底到柱顶由暗变亮。 |

条形宽度可调为每个频段所占空间的 10%～100%，默认 74%。数值越小，条形越窄、间距越大，频段数量保持 64 个。

透明度 0% 最清晰，100% 完全隐藏；跳动幅度 100% 为默认高度，200% 为两倍。关闭开关、设为完全透明、设为零幅度或关闭最后一个主编辑器都会停止采集。静音时频谱自然消退。

若预览正常但播放音乐时没有频谱，请在 macOS「系统设置 → 隐私与安全性 → 屏幕与系统音频录制」检查授权，按系统提示重新打开 IDEA，再关闭并重新启用插件开关。

## 本地构建

需要 Xcode 命令行工具及带有 `javac` 的 IDEA 2026.3。默认使用 `~/Applications/IntelliJ IDEA.app`，可设置 `IDEA_HOME` 指向其他安装位置。

```sh
bash build.sh
# 安装在系统应用程序目录时：
IDEA_HOME="/Applications/IntelliJ IDEA.app" bash build.sh
```

脚本使用本机 IDEA 的 JBR 和 SDK 编译 Java 插件，通过系统 Core Audio 和 Accelerate 构建通用音频程序。打包前自动运行静音、频段、音量、绘制和衰减测试，无需授予音频权限。
