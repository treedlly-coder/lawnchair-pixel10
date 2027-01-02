# PixelChair · 0.9.1

本项目面向运行 Android 17 的 Pixel 10 标准版，供个人测试。基于 [Lawnchair 16-dev](https://github.com/LawnchairLauncher/lawnchair/tree/a64f523f710d30f27eeb41d3fbc9bde0aed58879) 创建。本地分支为 `pixel10/0.9.1`，与上游包名分开。原有许可与作者说明见 [LICENSE.txt](LICENSE.txt) 和 [上游说明](README.upstream.md)。

## 0.9.1 个人版

- 启动器、设置和关于页面共用 A4 蓝底白色侧椅图标，黄色像素位于椅背上方。系统主题图标使用同一矢量轮廓。
- 轻悬浮 2.0 统一左上方光源，减弱浅底灰边，改善深色图标的轮廓和文件夹缩略图的外影。校准深蓝汽车、看理想、米家、山姆和 Telegram 的视觉尺寸，Notion 的 N 单独放大 8%。
- 桌面和抽屉按压时图标收至 97%，松开轻微回弹，取消或回收时复位。抽屉滑动时连续调整桌面透明度，边界拉伸使用增量。
- 展开文件夹的默认背景在浅色模式下跟随壁纸色调，使用雾蓝瓷面，在深色模式下使用夜蓝缎面。保留手选颜色、不透明度和隐藏名称后的等距布局。
- 更新 Fragment、AppCompat、CoordinatorLayout、Tracing、Okio 与 Guava Android。设置宽屏布局使用原生 Compose 行布局，移除折叠屏铰链监听及 Accompanist Adaptive。

## 安装与使用

- 仅简体中文，Android 17，arm64-v8a。沿用 `app.lawnchair.pixel10`，版本码 901。适用于相同证书的 0.9.0 覆盖安装。
- 保留桌面、抽屉、手动分组、文件夹封面、小组件、通知角标、应用隐藏、网格、Dock 和本地应用搜索。系统导航、翻页、上划打开抽屉、拖动和文件夹封面上划照常使用。
- 新安装的应用只出现在抽屉。用户可以自行添加到桌面。关闭首尾循环翻页，移除自定义手势、锁屏设备管理和辅助服务。
- 移除 Google 和 Smartspacer 一目了然数据源以及依赖 Google 的天气读取，保留本地时间、日期等内容。移除背景模糊、动态壁纸抓取和相关存储权限。系统壁纸、滚动、缩放仍可用。
- 移除桌面备份、还原、相关文件读写和系统备份代理。覆盖更新仍沿用原桌面数据库。旧备份无法在本版导入。若旧版正在还原或提示还原未完成，请先在旧版处理完并确认原桌面正常显示再升级。请勿为更新而卸载或清除应用数据。
- 桌面自有界面跟随系统默认字体和字号缩放。第三方小组件由各自的应用控制。
- Dock 承载 Google 官方搜索小组件，宽度对齐桌面首末列图标的外缘。由 Google 应用提供搜索功能，桌面不申请联网权限。首次使用可能需要系统授权。在该组件中按位置、描述和资源名隐藏可识别的语音和镜头按钮，保留原搜索点击行为。不同 Google 版本的内部留白和控件标记可能有差异。
- 个人抽屉默认隐藏名称，隐藏时将行距收紧 4 dp，保留图标大小及至少 48 dp 的行高。显示名称时使用原排版。保留已有的显式设置。
- 五列抽屉首行为高德地图、Brave、大众点评、淘宝、京东。第二行前三位为 Steam、Nintendo Switch App、Xbox。第五行末位放深蓝汽车，列表最后两位放支付宝、信息。过滤隐藏应用与文件夹后再排序，缺少应用时不留空位。工作资料和搜索结果保留原排序。
- `PixelScroll` 在 Pixel 10 标准版、API 37 和默认屏幕匹配时为滚动申请帧率，省电模式下释放申请。真实帧率、系统导航和触觉反馈需要真机验证。

## One UI 图标

桌面、Dock、抽屉、搜索结果和文件夹共用 One UI 轮廓。应用名、前缀和大小写模糊匹配均不参与替换。19 份内置图标覆盖 21 个精确包名，均为 384 × 384 不透明图层，加载时由启动器统一裁切。手动替换优先。归档、动态时钟、日历和系统占位图保留系统逻辑。

图标风格默认轻悬浮，保留平面和立体悬浮。此前手动选择的风格保持不变。轻悬浮会按底色明暗调整阴影与边缘反光。图稿和渲染版本参与缓存校验。

微信读书保留完整白色底部，仅让上方气泡投影。Google Earth 拉开色带，高德地图缩小箭头并增加右上留白。铁路 12306 使用柔和红色，Spotify 使用柔和绿色。深蓝汽车略加宽主体，Notion 使用暖白底黑色 N，去掉卷页。

| 应用 | 精确包名 |
|---|---|
| 支付宝 | `com.eg.android.AlipayGphone` |
| 看理想 | `com.kanlixiang.android` |
| 山姆 | `cn.samsclub.app` |
| 铁路 12306 | `com.MobileTicket`、`com.chinarailway.globalticketing` |
| 中国银行 | `com.chinamworld.bocmbci` |
| 中国工商银行 | `com.icbc` |
| Spotify | `com.spotify.music` |
| Telegram | `org.telegram.messenger`、`org.telegram.messenger.web` |
| Steam | `com.valvesoftware.android.steam.community` |
| 微信读书 | `com.tencent.weread` |
| 米家 | `com.xiaomi.smarthome` |
| 淘宝 | `com.taobao.taobao` |
| ChatGPT | `com.openai.chatgpt` |
| QQ | `com.tencent.mobileqq` |
| 深蓝汽车 | `deepal.com.cn.app` |
| Google Earth | `com.google.earth` |
| 高德地图 | `com.autonavi.minimap` |
| YouTube | `com.google.android.youtube` |
| Notion | `notion.id` |

新增图标的矢量源文件在 `tools/icons/`。开发者可通过 Inkscape 运行 `bash tools/icons/compile.sh` 后同步资源摘要与边缘色。淘宝、ChatGPT 的品牌路径取自 [Simple Icons 13](https://github.com/simple-icons/simple-icons/tree/13.0.0)，分别提取“淘”字与 OpenAI 图形。QQ、深蓝汽车及 Google Earth 依据各应用标志重绘。标志及商标归各权利人所有，仅供个人识别使用。

## 构建

项目已包含固定版本的 [SystemUI 模块](https://github.com/LawnchairLauncher/platform_frameworks_libs_systemui/tree/3a7369cfb450dae8f7a8e9b5c594a43cc29db4d0) 所需源码，去掉了 searchuilib。不需要初始化子模块。使用 JDK 21、Android SDK Platform 37.2、Build Tools 37.0.0 和项目的 Gradle Wrapper。首次运行需要访问依赖仓库。工作目录为工程根目录。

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
python3 tests/pixel10/edition.py
bash tests/pixel10/relief.sh
python3 tests/pixel10/layout.py
python3 tests/pixel10/compat.py
python3 tests/pixel10/verify.py --apk
python3 tests/pixel10/wallpaper/run.py
python3 tests/pixel10/privacy/run.py
python3 tests/pixel10/search/run.py --delivery
python3 tests/pixel10/overrides/run.py
```

## 实机验收

1. 在原 0.8.0 上覆盖安装，核对网格、原桌面文件夹、工作资料、隐藏应用、已绑定小组件与角标。测试锁屏、回桌面、最近任务和旋转。
2. 对照桌面、文件夹、Dock、抽屉及本地搜索的图标，分别检查默认、全局图标包和手动覆盖。确认 12306 的无文字图及三个去白边图标，切换壁纸和深浅色后复测。
3. 新装应用后检查抽屉和桌面，手动放置图标。测试首尾页、上划抽屉、封面打开、拖动和中文搜索。检查字体、正文折行及时间日期。
4. 检查普通和省电模式下的滚动与静止帧率、触觉反馈、壁纸滚动与缩放。确认已去除的选项和权限申请没有出现。
5. 在五列网格中核对固定位置，切换名称显示和隐藏，检查行高、图标可点击区域和滚动索引。
6. 核对搜索栏两端与首末列外缘，授权、变更主题和尺寸并重启后分别点击中央和原按钮区域。检查 Google 更新后两个快捷键是否仍被隐藏。
