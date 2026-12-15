# 原生安卓纸质手账 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 交付可在安卓设备上离线打字、写画、贴图、翻页和备份恢复的纸质手账。

**Architecture:** 从一个 Android `app` 模块开始。首页、阅读和编辑共用一套纸面模型与渲染规则；编辑操作修改内存中的当前文档，由存储层持久化，备份层通过同一存储入口负责导出和恢复。

**Tech Stack:** Kotlin、Jetpack Compose、Room、Gradle Wrapper、Android 系统照片与文件选择器。

**Spec:** [2026-12-14-android-paper-journal-design.md](../specs/2026-12-14-android-paper-journal-design.md)

## Global Constraints

- 第一版无账号；写作、浏览、导入本机素材、备份和恢复均可离线完成。
- 各页大小固定，可单独换纸样、手动加页；坐标不依赖屏幕尺寸。
- 只访问用户选中的文件；首版不主动联网，不启用手账的系统自动云备份。
- 第一版范围外：账号、云同步、联网素材盒、成品图片分享、手写识别和自动分页。
- 下文包路径暂用 `com.heyiki.memoirs.app` 创建开发版；正式发行前更换为发行方控制的应用 ID。开发先以 API 26 为最低兼容目标，首个应用提交记录实际使用的 SDK、JDK 和依赖版本；发布目标 SDK 按发布渠道的届时要求核对。
- 当前目录只有文档，不是 Git 仓库；执行开始时初始化 Git 并提交文档基线。现已找到 Java 21 和 adb；默认路径未发现 SDK platforms。在执行任务 1 时核对 SDK 实际位置，并按所选工具链使用兼容 JDK；不要提交本机 SDK 路径。测试命令在 Windows 项目根目录执行。

- 开发与功能验收先用 Android Emulator：主虚拟设备验证完整流程，再用不同窗口尺寸和不提供照片选择器的镜像补测排版及文件选择回退。触控笔手感、实体屏幕多指体验和厂商系统差异保留为真机补测，不阻塞开发。

## 文件结构与接口

下列 `.kt` 路径相对于 `app/src/main/java/com/heyiki/memoirs/app/`；JVM 测试和设备测试分别放在 `app/src/test/java/com/heyiki/memoirs/app/` 与 `app/src/androidTest/java/com/heyiki/memoirs/app/`，沿用相同子目录。

| 路径 | 职责 |
| --- | --- |
| `MainActivity.kt`、`ui/JournalNavigation.kt` | 启动 App，连接首页、编辑、阅读和设置 |
| `journal/Journal.kt`、`journal/JournalRepository.kt` | 手账、页、素材和纸面元素的数据模型；读取和保存接口 |
| `data/JournalDatabase.kt`、`data/RoomJournalRepository.kt` | Room 实体、查询、事务及持久化实现 |
| `ui/JournalListScreen.kt`、`ui/JournalReaderScreen.kt` | 日期、草稿、删除与撤销、阅读翻页 |
| `editor/EditorState.kt`、`editor/JournalEditorScreen.kt`、`editor/PaperSurface.kt` | 编辑工具、撤销、保存状态、读写共用的画面 |
| `editor/PaperGeometry.kt`、`editor/Ink.kt` | 屏幕与纸面坐标互转、命中与笔迹计算 |
| `media/AssetCatalog.kt`、`media/MediaStore.kt`、`media/MediaPicker.kt` | 官方素材版本、本机副本和选图入口 |
| `backup/BackupArchive.kt`、`ui/SettingsScreen.kt` | 备份格式、校验、恢复及设置与隐私说明 |
| `app/src/main/AndroidManifest.xml`、`app/src/main/res/xml/` | 权限声明、备份与迁移规则 |
| `docs/release/android-v1-checklist.md` | 真机验收记录、最终包权限核对和发布复核 |

核心接口在任务 1 定义，后续逐项启用；备份独有接口在任务 5 定义。`EntryId`、`PageId`、`AssetId` 用 UUID 字符串；官方 `AssetId` 用固定素材名加版本。`Journal` 包含 `id`、`date: LocalDate`、`isDraft: Boolean`、`lastPageId: PageId`、`pages: List<PaperPage>`；`PaperPage` 包含 `id`、`paperAssetId: AssetId`、`elements: List<PaperElement>`。元素保持列表叠放顺序；笔迹在其上渲染，笔迹之间按落笔顺序显示。元素以唯一 ID 标识；`Text` 和 `Image` 有以元素中心为原点的 `Pose`（纸面位置、宽高、角度）；`Stroke` 保存颜色、粗细和纸面点列。所有页面采用同一虚拟尺寸 `1000 × 1414`。纸样、照片、贴纸统一用 `AssetId` 引用，不把文件路径写入纸面文档。

```kotlin
interface JournalRepository {
    fun observeEntries(): Flow<List<EntrySummary>>
    suspend fun load(id: EntryId): Journal?
    suspend fun save(journal: Journal)
    suspend fun delete(id: EntryId)
}
```

## 阶段一：能写、能保存、能重开的纸页

### 任务 1：在模拟器跑通手账、分页和持久化

**文件：** 创建上表中的 `MainActivity`、导航、`journal/`、`data/`、首页、阅读页以及编辑器和纸面的最小版本；创建 `data/JournalPersistenceTest.kt` 和 `ui/JournalFlowTest.kt` 设备测试；生成 Gradle Wrapper 与单模块工程。

- [ ] 确认 Android SDK、构建工具和至少一台可经 ADB 连接的模拟器可用。以 Android Studio 的 Compose 空项目模板创建单模块工程，保留现有 `docs`；用 `./gradlew.bat :app:assembleDebug` 验证空工程能构建。建立 Git 文档基线并忽略 `local.properties`、构建输出和签名文件。
- [ ] 写持久化用例：保存同一天两篇手账，关闭文件数据库再开启，断言仍有两条；第一篇保存两页，重开后页 ID、顺序、草稿状态和最后编辑页保持一致。用 `./gradlew.bat :app:connectedDebugAndroidTest` 先看到用例因持久化逻辑缺失失败。另用 `JournalFlowTest` 检查新建后进入第一页、添加后进入第二页、阅读时滑动能返回第一页。
- [ ] 建 Room 数据库：手账表存日期、状态和最后页；纸页表存手账 ID、页序、纸样及元素数据；单次保存以事务写入手账和页。保留数据库 schema；禁止通过清库处理升级。首页按日期再按创建顺序倒排，输入日期实现补记。
- [ ] 接通新建、加页、编辑翻页、阅读滑动、继续编辑与完成草稿。首页删除在撤销窗口结束时才清除持久数据；窗口内撤销后仍显示记录。
- [ ] 运行设备测试；手工在飞行模式新建、补记、完成、删除再撤销、退出重开并切页。通过后提交 `feat: save and browse offline paper journals`。

### 任务 2：文字、选中摆放、缩放纸面与自动保存

**文件：** `editor/PaperGeometry.kt`、`editor/EditorState.kt`、`editor/JournalEditorScreen.kt`、`editor/PaperSurface.kt`、`editor/PaperGeometryTest.kt`、`editor/EditorStateTest.kt`。

- [ ] 写测试固定三点：`toPaper(toScreen(p))` 回到原坐标；旋转后的元素按逆变换命中；删除、移动、缩放、旋转、换层均可撤销，撤销恢复完整页快照且不会改变另一页。运行 `./gradlew.bat :app:testDebugUnitTest`，确认用例先失败。
- [ ] 纸面等比缩放并居中，渲染和命中共用视口变换。例：`screen = paper * scale + offset`，`paper = (screen - offset) / scale`。双指变换只影响视口；控制柄改变元素自身的宽高或角度。按渲染逆序选中，平移时保留一段可选边缘。先实现文字，再让图片复用相同 `Pose`。
- [ ] 点纸面添加文字块，双击再编辑；文字超出区域时提示调整宽度、位置或另加一页，完整原文仍保存。选中后可拖动、缩放、旋转、调整叠放顺序和删除；阅读页调用相同纸面渲染。
- [ ] 手势结束或文字停顿后把不可变文档快照交给存储，正常退出前刷写。串行保存，避免旧快照覆盖新内容；失败时保留当前编辑状态和重试入口。验证连续两次编辑以最后一次为准，模拟一次写入失败后重试成功。
- [ ] 运行单元测试和设备测试；在两种窗口大小下检查同一个旋转文字块的位置与换行一致，退出重开可继续编辑。提交 `feat: compose editable text on fixed paper`。

## 阶段二：同一张纸上能写画、贴图

### 任务 3：笔迹和整笔橡皮

**文件：** `editor/Ink.kt`、`editor/PaperSurface.kt`、`editor/EditorState.kt`、`editor/JournalEditorScreen.kt`、`editor/InkTest.kt`。

- [ ] 写用例：笔划从 `(0, 0)` 到 `(20, 0)`，半径为 `3` 的橡皮在 `(10, 2)` 能擦到整笔，在 `(10, 8)` 保留；擦除不改文字和图片；撤销恢复原笔迹。先跑单测观察失败。
- [ ] 笔工具收集手指或触控笔的纸面点；落笔固定当前颜色和粗细，抬起提交为一笔。橡皮按擦除轨迹与笔迹线段距离命中，整次擦除作为一次撤销操作。笔和橡皮接管对应手势，不触发选择或翻页；阅读时笔迹绘于素材之上。
- [ ] 先用模拟器测试单点、曲线、笔宽、橡皮和撤销；有真机和触控笔后补测笔输入与手感，确认退出重开能继续擦除且角度位置不变。运行 JVM 和设备测试，通过后提交 `feat: draw and erase ink on paper`。

### 任务 4：内置纸样、贴纸和本机图片导入

**文件：** `media/AssetCatalog.kt`、`media/MediaStore.kt`、`media/MediaPicker.kt`、`editor/JournalEditorScreen.kt`、`editor/PaperSurface.kt`、`app/src/main/assets/catalog/`、`media/MediaImportTest.kt`。

- [ ] 写用例：取消选择不改变纸页；成功导入后移除源文件仍能打开副本，透明 PNG 保留透明；移出贴纸盒后原页不缺图；新版素材索引仍能解析旧引用。先运行设备测试确认未实现的场景失败。
- [ ] 准备至少三种纸样及原创小动物贴纸，示例素材键 `builtin:paper/grid@1`、`builtin:sticker/rabbit@1`。新增或改版时增加新键，保留旧资源。每张页可独立换纸样。
- [ ] 两个入口先说明保留本地副本，再启动系统照片选择器或系统文件选择器。只读选中的图片；复制到私有目录的临时文件并确认可解码后再登记，失败清理临时文件。插照片后加入当前页；导入贴纸后加入个人贴纸盒；素材共用相同摆放工具。副本仍被纸页、贴纸盒或当前撤销记录引用时保留，引用清除后回收。
- [ ] 先在模拟器测试照片、透明贴纸、取消、不可读取文件，清缓存后重开记录；用新版素材清单升级旧版测试包，确认旧手账外观不变。通过后提交 `feat: add versioned paper and selected photo imports`。

## 阶段三：备份、权限和发行验收

### 任务 5：无账号备份与恢复

**文件：** `backup/BackupArchive.kt`、`data/RoomJournalRepository.kt`、`ui/SettingsScreen.kt`、`backup/BackupArchiveTest.kt`、`backup/RestoreFlowTest.kt`。

- [ ] 写备份往返用例：两页、草稿、旋转文字、笔迹、照片和未使用的个人贴纸，恢复结果除重新生成的标识外与原文档一致。写损坏、缺素材和不支持版本用例，断言现有记录和素材引用数量不变。先观察测试失败。
- [ ] 实现 `BackupArchive.write(snapshot: BackupSnapshot, output: OutputStream)` 和 `BackupArchive.read(input: InputStream): BackupSnapshot`。采用 ZIP，`manifest.json` 记录 `formatVersion: 1`、手账、素材清单及校验值；素材以 `assets/<archiveKey>` 纳入，清单把 `AssetId` 映射到独立的归档键；归档键只允许字母、数字、下划线和短横线。拒绝路径越界、重复归档键、缺项和校验不通过；流式写入临时私有空间，空间不足给出可重试提示。归档包含旧版纸样、引用的官方贴纸、导入图片和整个个人贴纸盒。
- [ ] 恢复先验证，再写入独立副本；为新记录及关联对象重新分配 ID 并重映射引用，使用一个数据库事务提交，失败时清理此次新文件、不触碰既有文件。开始前提示重复导入会产生副本。导出前提示文件中含私人内容；通过系统文档选择器让用户指定位置，并说明选网盘时由提供方处理。
- [ ] 取消导出和取消恢复都不改变记录；把文件保存到 App 目录外并在干净安装恢复，逐项验证变换、笔迹和日期仍可编辑。运行单元与设备测试后提交 `feat: back up and restore editable journals`。

### 任务 6：冻结权限、验证隐私与交付安装包

**文件：** `app/src/main/AndroidManifest.xml`、`app/src/main/res/xml/backup_rules.xml`、`app/src/main/res/xml/data_extraction_rules.xml`、`ui/SettingsScreen.kt`、`docs/release/android-v1-checklist.md`。

- [ ] 配置云备份排除手账数据、素材及草稿，按 Android 版本明确配置设备迁移规则；在设置中提供隐私说明，写明选图、本地副本、删除、手动备份和系统文件提供方。发布前根据届时规则复核设计文档的权限清单。
- [ ] 运行 `./gradlew.bat :app:lintRelease :app:testDebugUnitTest :app:assembleRelease`；用 SDK Build Tools 的 `aapt dump permissions <APK 路径>` 检查最终包。禁止广泛媒体读取、全盘存储、相机、麦克风、定位、通讯录、通知权限和主动联网；依赖引入的额外权限也须核对。签名密钥由发行方保管，不入仓库。
- [ ] 在支持照片选择器和走文件选择器回退的两个系统环境各测一次：首次不弹权限框、取消可继续写、未选照片无法从 App 访问、源读取失效有重选入口且已成功复制的素材仍在。用 `./gradlew.bat :app:connectedDebugAndroidTest` 执行设备测试。
- [ ] 按设计文档五个验收场景记录设备、系统版本、结果及复现步骤。注明是模拟器还是真机；只有验证通过才标记完成，真机专项未实测时记为未验证。提交 `docs: record Android V1 release acceptance`。
