# 拾页 · 原生安卓手账

Kotlin / Jetpack Compose / Room 离线手账开发版。固定纸页支持自由摆放文字、图片和贴纸，以及手写、涂鸦、整笔擦除和撤销。

## 本机开发

不依赖 Android Studio。当前电脑已在 `.tools/` 配置 Android 命令行 SDK、Gradle 8.11.1；使用 Java 21 编译 Java 17 字节码。项目最低 Android 8.0，开发版目标 API 35。

```powershell
.\build.ps1
```

安装到当前 MuMu 实例：

```powershell
adb connect 127.0.0.1:16384
adb -s 127.0.0.1:16384 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s 127.0.0.1:16384 shell am start -n com.example.memoirs/.MainActivity
```

端口来自这台电脑的 MuMu 配置，其他实例可能不同。设备测试：

```powershell
.\build.ps1 -Tasks ":app:connectedDebugAndroidTest"
```

在其他电脑上需安装 Android SDK Platform 35、Build Tools 35.0.0、Platform Tools，并在不提交的 `local.properties` 中设置 `sdk.dir`。Gradle Wrapper 会下载固定版本 Gradle。

## 数据和权限

- 记录保存在 App 私有 Room 数据库中，导入图片保存在私有文件目录。
- 仅通过系统照片或文件选择器访问用户选中的图片，不申请广泛相册或存储权限。
- 关闭系统自动备份与设备迁移；手动 ZIP 备份包括记录、可编辑笔迹、个人图片和贴纸目录。
- 清理缓存不删除记录；卸载或清除应用数据会删除本地记录，应先导出备份。
- 单图上限 32 MiB，备份解压后上限 256 MiB。备份未加密，应妥善保管。

应用 ID 暂为 `com.example.memoirs`，开发 APK 使用调试签名。正式发行前还需确定发行主体、应用 ID、签名、隐私政策及渠道要求。

设计与范围见 [设计文档](docs/superpowers/specs/2026-12-14-android-paper-journal-design.md)，验证进度见 [开发记录](docs/development-progress.md)。
