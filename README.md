# PixelChair · 0.6.0

本项目面向运行 Android 17 的 Pixel 10 标准版，供个人测试。基于 [Lawnchair 16-dev](https://github.com/LawnchairLauncher/lawnchair/tree/a64f523f710d30f27eeb41d3fbc9bde0aed58879) 创建。本地分支为 `pixel10/0.6.0`，与上游包名分开。原有许可与作者说明见 [LICENSE.txt](LICENSE.txt) 和 [上游说明](README.upstream.md)。

## 范围

- 保留桌面、抽屉、文件夹、通知角标、小组件、备份恢复，以及网格、Dock、手势、图标大小、图标包和主题设置。
- Dock、抽屉和搜索手势只匹配本机应用。保留中文匹配、模糊搜索、结果数量和隐藏应用设置，过滤锁定或停用的资料。应用内设置页仍可查找配置项。
- 去掉网页和内容搜索、搜索历史、资讯负一屏、远程公告、更新下载、赞助推广和错误报告在线上传。保留手动复制、分享和开源信息。第三方小组件、系统服务或用户主动打开的应用可自行联网。
- 只支持 Android 17。最低与目标 API 均为 37，编译平台 37.2。原生库仅打包 arm64-v8a。没有在未来系统上强制退出，也没有机型安装锁。Android 10 至 15 的六套框架 JAR 和分版本适配模块已撤下。仍使用上游四个名称含 16 的 AOSP 内部接口库及部分公共条件分支。
- 作为普通 HOME 应用运行，不需要替换系统最近任务组件。未验证 root 方式、QuickSwitch 或第三方 ROM。
- 壁纸备份、预览和模糊仍保留上游的可选存储与照片视频权限，包括“所有文件访问”。本地应用搜索不依赖这些权限。通知角标依赖用户授权通知使用权。

## 0.6.0 变更

- 显示名改为 PixelChair。保留 0.3.0 的正式包名、数据库和偏好键。仅使用简体中文界面，保留公历和农历，旧版的波斯历设置回退为公历。第三方小组件与应用名称由各自的提供方决定。
- 本机多资料备份与当前安装绑定。恢复时必须能确认来源和资料编号，并且对应资料可见且已解锁。无法确认的旧版多资料备份在覆盖前停止。单资料备份沿用原恢复路径。
- 修复隐藏应用重置、默认图标识别、手选图标与图标包回退，以及 Shizuku 动态壁纸服务释放。保留 11 张 V3 内置图标。
- 清理旧 Root 服务和核心库脱糖，保留 Root 熄屏。使用系统边缘拉伸与手势触觉反馈。按分钟刷新一目了然的时钟，减少壁纸颜色查询和滚动重复计算。
- 分支工作流只验证 Debug 和未签名 Release。签名材料不得提交到仓库。

## 0.3.0 变更

版本号为 300。内置第三版 11 款图标，统一套用一次 One UI 轮廓，删除旧的前景缩放、底色采样和单色图层。

- 备份仅选壁纸时，排除桌面截图、布局、设置和数据库。恢复布局前验证主库与 DataStore，避免缺少主库时替换现有布局。
- 工作资料暂时不可见时保留原隐藏项和文件夹成员，并将隐藏规则用于私密空间的应用列表。
- 取消动态壁纸抓取时释放等待中的 Shizuku 绑定，丢弃旧连接回调。
- 清理任务栏应用预测教程和无用依赖声明。保留图标加载器和组件选择器确实使用的库。

## 沿用 0.2.0-dev 的取舍

编号沿用 0.1.1-dev 随附的 39 项功能清单。以下三项明确保留。

| 编号 | 保留功能 | 使用条件 |
|---|---|---|
| 25 | 文件夹封面 | 点击启动封面应用，上划展开文件夹。桌面与底栏都保留命中判断 |
| 28 | Google 与 Smartspacer 一目了然组件 | 安装并启用对应应用后可选。第三方服务的联网和授权由提供方管理 |
| 30 | 动态壁纸抓取与帧率 | 默认关闭。使用动态壁纸、已启用对应背景模糊且系统合成模糊不可用时，显示 Shizuku 抓取选项。需要服务运行并授权 |

| 编号 | 移除 | 仍可用 |
|---|---|---|
| 03 | 倾斜手机翻页与灵敏度 | 手动翻页、横屏和循环翻页 |
| 09 | Google 在线字体目录、字体服务依赖和证书 | 系统、自带及本地字体、字重。旧在线字体回退到默认值 |
| 11 | 单色主题、来源优先级、强制单色和专用缓存 | 品牌色、普通图标包、单个替换、时钟和日历 |
| 13 | 普通应用图标四向手势 | 改名、隐藏、全局手势和文件夹封面上划 |
| 15 | Dock 多页与双排 | 单页单排、列数、开关、搜索、背景和边距 |
| 20 | Caddy 自动分类、分类规则和生成工具 | 手动分组，按可见应用和当前资料过滤 |
| 22 | 应用预测、使用情况加权与使用情况访问权限 | 固定图标和本地应用搜索 |
| 29 | 液态玻璃、折射、高光、颗粒纹理、独立设置面板特效和旧版本模糊后端 | 第 30 项需要的标准背景模糊和系统面板动画 |
| 34 | Nova 备份导入 | Lawnchair 自有备份和恢复 |
| 35 | Lawn Deck 无抽屉布局 | 常规桌面和抽屉 |
| 36 | 20 格实验开关 | 新布局每个方向允许 3 至 10 格 |
| 37 | 隐藏调试口令、开发菜单、主动崩溃和调试开关页 | 常规设置、开源许可、手动重启和本地崩溃记录 |
| 39 | 创建和执行 Lawnchair 动作快捷方式的入口 | 系统及第三方应用快捷方式、全局手势 |

**旧数据处理**

- 旧 Dock 放不下的项目按原顺序移到新增桌面页。保留项目 ID 和文件夹子项关系。已有超大网格在主动应用新布局前保持原样。
- 原来使用 Lawn Deck 时保留桌面内容及自定义手势。如果原上划被设置为无操作，则恢复上划打开抽屉。旧备份没有记录无操作是手动选择还是布局强制设置。
- 更新图标缓存结构后，首次加载会重新生成图标。已停用的私有偏好可能仍在旧备份中，恢复不会重新启用已移除的菜单。公开的 Android 快捷方式接口及少数系统兼容常量保留。

## Pixel 10 和 Android 17

- `PixelScroll.java` 只在 API 37、设备代号 `frankel` 和默认屏幕同时匹配时工作。桌面翻页、抽屉开合和列表惯性滚动分别请求高帧率类别。视图未显示或开始交互时已开启省电模式会跳过请求。交互结束或窗口隐藏时，撤销本模块发起的请求。系统决定最终刷新率。
- 按系统导航栏和摄像头挖孔安全区布局。壁纸按当前窗口尺寸缩放，在旋转后重建。静态壁纸和动态抓取使用 Android 的 `RenderNode` 和 `RenderEffect`，共享缩小后的图层。移除 blur-engine 依赖，普通设置面板使用 Compose 自带的模糊效果。
- 抓取按显示帧回调调度。自动档跟随当前回调节奏，手动档控制目标帧率。上一帧尚未被接收时跳过新抓取。进入后台、壁纸被最近任务遮挡或开启省电模式时暂停。恢复后丢弃旧会话返回的画面。首帧超时后回退到低频抓取。
- JVM 模拟测试覆盖时序与回退逻辑。帧耗时、耗电、系统壁纸合成、Shizuku 和外部组件需要在 Pixel 10 真机验证，未对帧率或功耗作定量承诺。

## 唯一图标轮廓

0.1.1-dev（版本号 101）将桌面、Dock、抽屉、搜索结果和文件夹图标固定为第三版预览中的 One UI 轮廓。系统遮罩、其他预设、文件夹轮廓选择、自定义编辑器及导入导出、旧式图标重塑开关和外部形状修改接口已移除。图标和文件夹大小、配色、阴影、图标包及手动替换仍可使用。此修改只作用于启动器内的图标，系统最近任务、状态栏、第三方小组件内部图案由各自的程序绘制。

- `platform_frameworks_libs_systemui/iconloaderlib/src/com/android/launcher3/icons/OneUiMask.java` 统一生成四段三次贝塞尔曲线。`ShapeDelegate.kt` 在打开应用和文件夹时从同一轮廓过渡到窗口圆角。
- 旧式位图和图标包里的非自适应图标现在都套用统一底板。位图中已经画入的圆圈、文字与白边仍属于图案内容。下表的 11 款应用有独立的内置素材。
- 重建旧版图标位图缓存，旧配置中的形状键不再被读取。恢复旧备份不会切换形状。Dock 容量变化按上面的规则处理。
- 移除图标形状编辑和任意路径形变的直接依赖。Material 组件仍经传递依赖使用 AndroidX Graphics Shapes。
- `tests/pixel10/verify.py` 使用实际路径实现检查预览坐标、偏移、非正方形边界、空边界、路径追加与展开动画，并在传入 `--apk` 后扫描旧实现和偏好键。

## 第三版内置图标

`lawnchair/res/drawable-nodpi` 内的 11 份 384 × 384 PNG 来自第三版预览的优化后图层，保留品牌底色。山姆只留菱形，Spotify 去掉黑圈，两家银行换用简化标识，12306 去掉汉字并重排，米家放大中心结构。商标归各权利人所有。

| 应用 | 精确包名 |
|---|---|
| 支付宝 | `com.eg.android.AlipayGphone` |
| 看理想 | `com.kanlixiang.android` |
| 山姆 | `cn.samsclub.app` |
| 铁路 12306 | `com.MobileTicket` |
| 中国银行 | `com.chinamworld.bocmbci` |
| 中国工商银行 | `com.icbc` |
| Spotify | `com.spotify.music` |
| Telegram | `org.telegram.messenger`、`org.telegram.messenger.web` |
| Steam | `com.valvesoftware.android.steam.community` |
| 微信读书 | `com.tencent.weread` |
| 米家 | `com.xiaomi.smarthome` |

有效的手动替换和图标包优先。名单外应用使用各自的原图和统一轮廓。归档、系统占位、动态时钟和日历沿用原路径。工作资料角标由启动器在渲染后合成。图标包与手动替换失效时，名单内应用回退到内置稿。

在 `lawnchair/src/app/lawnchair/icons/` 下，`PixelIconRules.kt` 按包名匹配并记录各图的 SHA-256 前 16 位，`PixelIconRenderer.kt` 对前景内缩六分之一以抵消系统自适应图层的放大，`LawnchairIconProvider.kt` 加载资源并更新对应缓存标识。替换素材时一并更新摘要和补边底色。按应用包名匹配会影响同一包下的启动别名。

## 构建

项目已包含固定版本的 [SystemUI 模块](https://github.com/LawnchairLauncher/platform_frameworks_libs_systemui/tree/3a7369cfb450dae8f7a8e9b5c594a43cc29db4d0) 所需源码，去掉了 searchuilib。不需要初始化子模块。使用 JDK 21、Android SDK Platform 37.2、Build Tools 37.0.0 和项目的 Gradle Wrapper。首次运行需要访问依赖仓库。工作目录为解压后的工程根目录。

```sh
./gradlew --no-configuration-cache --max-workers=2 -Pksp.incremental=false -Pkotlin.compiler.execution.strategy=in-process :licenseeAndroidLawnWithQuickstepPixelDebug :assembleLawnWithQuickstepPixelDebug
```

Debug 包名为 `app.lawnchair.pixel10.debug`，正式包名为 `app.lawnchair.pixel10`。源码包不包含私钥、Gradle 缓存或安装包。未配置公开发布。Debug 采用 SDK 调试密钥，未提供 keystore.properties 时 Release 保持未签名。导出包排除上游 AOSP 独立测试的 aardwolf 示例 APK，这不影响 Gradle 构建与下列测试。

独立分支的 GitHub Actions 运行 Debug 检查并构建未签名 Release，不上传 APK 或创建公开发布。Release 可用以下命令本地复核。

```sh
./gradlew --no-configuration-cache --no-parallel --max-workers=1 -Pksp.incremental=false -Pkotlin.compiler.execution.strategy=in-process :licenseeAndroidLawnWithQuickstepPixelRelease :assembleLawnWithQuickstepPixelRelease
python3 tests/pixel10/release.py
```

## 离线复核

在 Gradle 已下载依赖后，用 Python 3 和 JDK 21 运行。轮廓、图标渲染、滚动和任务服务测试编译本项目的实现，用简化的 JVM 对象模拟设备接口，无法判断视觉效果或实际帧率。脚本会从 Gradle 缓存或本地 Kotlin 工具中定位编译器。搜索和手动图标覆盖测试需要在缓存中提供 kotlinx-coroutines-test-jvm 1.11.0 或设置环境变量 COROUTINES_TEST_JAR 指向这个 JAR。

```sh
python3 tests/pixel10/compat.py
python3 tests/pixel10/verify.py --apk
python3 tests/pixel10/wallpaper/run.py
python3 tests/pixel10/privacy/run.py
python3 tests/pixel10/search/run.py --delivery
python3 tests/pixel10/overrides/run.py
```

## 实机验收

1. 设置默认桌面后，测试锁屏解锁、回桌面、最近任务、横竖屏、导航条与挖孔边距。遇到问题时通过系统默认应用切回原桌面。
2. 在 90% 和 100% 两种图标大小下，对照桌面、文件夹、Dock、抽屉及本地搜索。连续启动应用并返回，检查图标是否恢复尺寸、通知角标是否错位。另选两款名单外应用复核。
3. 切换手动图标、其他图标包与系统图标，确认原单色偏好不再生效。检查 11 款图标的留白与轮廓，尤其是透明底、银行标识和 Telegram 纸飞机。未覆盖的渠道包需先核对真实包名。
4. 输入中文、英文和空结果，快速改词和清空。关闭抽屉搜索栏后再点 Dock。确认未显示网页、联系人、文件、历史、设置或其他内容，锁定的私密空间不暴露应用。
5. 拒绝存储权限并验证基本桌面，再单独验证小组件、通知角标及备份恢复。涉及壁纸时分别测试授权和拒绝。
6. 使用含其他形状的旧备份，确认桌面和文件夹仍显示固定轮廓。观察动态图标、正在安装的应用、旧快捷方式与图标包，检查长按编辑、拖放、文件夹展开与收起。
7. 在相同亮度、电源模式和温度下对比桌面翻页、抽屉滑动与静止，记录帧时间和掉帧。高帧率请求无法代替实机测量。
8. 从旧的双排、多页 Dock 和 Lawn Deck 备份各恢复一次。复查项目总数、文件夹子项、超出容量的项目位置和抽屉入口。打开横屏后再切回竖屏，确认无重叠。
9. 分别在 Dock 与桌面轻点和上划封面文件夹。更换 Google 与 Smartspacer 组件，核对权限被拒、提供方停用及恢复后的显示。
10. 检查静态壁纸、动态壁纸与省电模式。系统合成模糊不可用时测试 Shizuku 的拒绝、授权、服务中断、恢复、帧率切换、快速进入最近任务及锁屏。未授权时不应启动抓取。
