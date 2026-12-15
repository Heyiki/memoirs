# 拾光手记（Time Journal）

拾光手记是一款使用 Kotlin、Jetpack Compose 和 Room 开发的原生安卓离线手账。支持按笔记本整理记录，在纸页上自由摆放文字、图片和贴纸，以及手写、涂鸦、整笔擦除和撤销。

## 应用截图

以下截图来自安卓模拟器，使用演示手记。点击可查看大图。

| 首页书架 | 日历筛选 |
| --- | --- |
| <a href="docs/screenshots/home.png"><img src="docs/screenshots/home.png" width="270" alt="首页书架和最近手记"></a> | <a href="docs/screenshots/calendar.png"><img src="docs/screenshots/calendar.png" width="270" alt="按日期筛选手记的月历"></a> |

| 手账编辑 | 应用设置 |
| --- | --- |
| <a href="docs/screenshots/editor.png"><img src="docs/screenshots/editor.png" width="270" alt="带文字、贴纸和笔迹的手账编辑页"></a> | <a href="docs/screenshots/settings.png"><img src="docs/screenshots/settings.png" width="270" alt="设置页的版本、备份与恢复和检查更新入口"></a> |

## 项目目录

```text
memoirs/
├── .github/workflows/release.yml       # 正式 APK 构建、签名和 GitHub Release 草稿
├── app/                               # Android 应用模块
│   ├── build.gradle.kts               # 应用配置、依赖和调试 APK 命名
│   ├── schemas/                       # Room 导出的数据库结构，用于跟踪版本和迁移
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml    # 应用入口、图标和系统备份配置
│       │   ├── java/com/heyiki/memoirs/app/
│       │   │   ├── MainActivity.kt    # Android 应用入口
│       │   │   ├── ui/                # 书架、手记列表、日历、编辑页、主题和界面状态
│       │   │   ├── editor/            # 纸页画布、手势、笔迹和文字布局
│       │   │   ├── journal/           # 手记、笔记本和纸页的数据模型与仓库接口
│       │   │   ├── data/              # Room 数据库、迁移和仓库实现
│       │   │   ├── media/             # 图片及字体导入、素材管理和手记图片导出
│       │   │   └── backup/            # 分卷备份、校验、恢复和备份目录访问
│       │   ├── assets/
│       │   │   ├── fonts/             # 内置字体及其许可证
│       │   │   └── stickers/          # 内置贴纸素材
│       │   └── res/                   # 图标（mipmap-*）、插画与贴纸、文案、主题和 XML 配置
│       ├── test/                      # 本地 JVM 单元测试
│       └── androidTest/               # 在模拟器或真机运行的 Android 测试
├── docs/
│   ├── development-progress.md        # 开发与验证记录
│   ├── release/                       # 发布检查清单
│   ├── licenses/                      # 第三方素材许可证
│   └── superpowers/                   # 设计文档和实施计划
├── tools/                             # 提取插画、生成贴纸等开发脚本
├── gradle/wrapper/                    # 固定 Gradle 版本及 Wrapper 文件
├── build.gradle.kts                   # 根项目插件配置
├── settings.gradle.kts                # 项目模块和依赖仓库配置
├── gradle.properties                  # Gradle 构建参数
├── gradlew / gradlew.bat              # Gradle Wrapper 启动脚本
└── build.ps1                          # Windows 本地构建、测试和 Lint 入口
```

`.tools/` 和 `local.properties` 是本机工具与 SDK 配置，不提交到 Git。调试 APK 生成在 `app/build/outputs/apk/debug/`，文件名为 `拾光手记v<versionName>.apk`，同目录的 `output-metadata.json` 会记录实际文件名。

## 本机开发

不依赖 Android Studio。当前电脑已在 `.tools/` 配置 Android 命令行 SDK、Gradle 8.11.1；使用 Java 21 编译 Java 17 字节码。项目最低 Android 8.0，开发版目标 API 35。

```powershell
.\build.ps1
```

安装到当前 MuMu 实例：

```powershell
adb connect 127.0.0.1:16384
adb -s 127.0.0.1:16384 install -r "app/build/outputs/apk/debug/拾光手记v0.1.0.apk"
adb -s 127.0.0.1:16384 shell am start -n com.heyiki.memoirs.app/.MainActivity
```

端口来自这台电脑的 MuMu 配置，其他实例可能不同。设备测试：

```powershell
.\build.ps1 -Tasks ":app:connectedDebugAndroidTest"
```

在其他电脑上需安装 Android SDK Platform 35、Build Tools 35.0.0、Platform Tools，并在不提交的 `local.properties` 中设置 `sdk.dir`。Gradle Wrapper 会下载固定版本 Gradle。

## GitHub 发布

[发布流水线](.github/workflows/release.yml)在推送 `v*` 标签时运行单元测试和 Lint，生成并验证正式签名的 APK，再将 APK 和 `update.json` 附到 GitHub Release 草稿。检查两个附件后，在 GitHub 上发布为正式版。

GitHub 下载地址和实际下载的文件使用 `TimeJournal-v<versionName>.apk`，发布页显示为 `拾光手记v<versionName>.apk`。

首次使用时，在仓库 **Settings → Environments** 创建 `release` 环境，添加以下 Secrets：

| Secret | 内容 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | 正式签名密钥库文件的 Base64 内容；在 PowerShell 可用 `[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path .\release.jks).Path))` 生成 |
| `ANDROID_KEYSTORE_PASSWORD` | 密钥库密码 |
| `ANDROID_KEY_ALIAS` | 签名密钥别名 |
| `ANDROID_KEY_PASSWORD` | 签名密钥密码 |

不要提交密钥库、Base64 内容或密码，并离线备份正式密钥库。发版前在 `app/build.gradle.kts` 更新 `versionName`，并将 `versionCode` 增到比上一版更大。提交并推送后，再推送与版本匹配的标签，例如 `git tag v0.1.0` 和 `git push origin v0.1.0`。用户覆盖安装更新时，包名和正式签名需与上一版保持一致。

用户可在「设置 → 关于拾光手记 → 检查更新」手动查询 `Heyiki/memoirs` 的最新公开正式版。发现更高的 `versionCode` 时，可打开发布页下载新版，再由 Android 确认安装。旧发布没有 `update.json` 时不会被 App 识别；发版时请保留该附件。

## 数据和权限

- 记录保存在 App 私有 Room 数据库中，导入图片保存在私有文件目录。
- 仅通过系统照片或文件选择器访问用户选中的图片，不申请广泛相册或存储权限。
- 应用关闭系统自动备份，可手动导出分卷备份。备份包含笔记本、手记、可编辑笔迹、导入图片、贴纸和自定义字体；恢复时需保留同一目录下的索引和所有分卷。
- 清理缓存不删除记录；卸载或清除应用数据会删除本地记录，应先导出备份。
- 单图上限 32 MiB。分卷备份未加密，应妥善保管。

当前应用 ID 为 `com.heyiki.memoirs.app`，开发 APK 使用调试签名。正式发行前还需确认发行主体、签名、隐私政策及渠道要求。

设计与范围见 [设计文档](docs/superpowers/specs/2026-12-14-android-paper-journal-design.md)，验证进度见 [开发记录](docs/development-progress.md)。

## 开源许可证

项目自有源代码采用 [Apache License 2.0](LICENSE)（`Apache-2.0`）。第三方依赖和字体遵循各自的许可证。应用名称、图标、插画和贴纸不在本代码许可的范围内；如需复用，请查阅对应素材的授权说明。
