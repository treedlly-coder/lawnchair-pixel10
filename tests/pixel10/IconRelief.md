# PixelChair 图标风格

入口在「通用 → 图标 → 图标风格」。三档共用原始图稿和 One UI 蒙版，初始值为轻悬浮，保留已显式选择的风格。高级设置的图标外阴影只影响轮廓以外的投影。

## 实现与参考

- [Kvaesitso 的分层处理](https://github.com/MM2-0/Kvaesitso/blob/b808b023307d8e1be10d443be830821e5346fcd3/services/icons/src/main/java/de/mm20/launcher2/icons/transformations/ForceThemedIconTransformation.kt)会区分静态图层和时钟，并在可复用画布上分析图像。[旧图标处理](https://github.com/MM2-0/Kvaesitso/blob/b808b023307d8e1be10d443be830821e5346fcd3/services/icons/src/main/java/de/mm20/launcher2/icons/transformations/LegacyToAdaptiveTransformation.kt)保留可单独缩放的前景。PixelChair 保留 Launcher3 的归一化和时钟路径，在缓存位图生成时优先读真实前景透明度。
- [Android Asset Studio 的效果合成](https://github.com/romannurik/AndroidAssetStudio/blob/ac5649658291b556db017817914f843a41d344b9/app/studio/imagelib/effects.js)将内部光影与外投影分离。PixelChair 在底板范围内分别计算贴近标志的窄阴影、偏移的柔影及上下边缘高光，最后裁成原来的轮廓。没有引入上述项目的运行库或在线服务。
- 内置 PNG 和无透明区域的前景通过四边颜色采样估计主体。亮色主体触边时追加高亮检测。纹理复杂且没有清晰主体的图标只调整底板明暗。轻悬浮根据底色明度调节投影与反光，微信读书限制投影范围以保留白底，Google Earth 仅调整底板明暗。彩色动态时钟保留独立绘制，日历继续由日期变化触发重载。
- 缓存签名包含渲染版本、风格和原图修订号。切换风格触发图标池和缓存重载。位图缓存命中时不执行采样或模糊。修改算法后需更新 IconRelief.suffix 中的版本。

## 验证

JDK 21 下在项目根目录运行 `bash tests/pixel10/relief.sh`。宿主测试覆盖 19 张内置图稿、前景透明度、带底板的输入、纯背景、亮暗差异、不同图标尺寸和缓冲区复用。

在 Pixel 10 上分别查看主屏、文件夹和个人抽屉。同一图标切换三档再重启，检查持久化。核对手动替换、图标包、动态时钟、跨日和通知角标。检查修改风格时切回桌面、强制停止后冷启动和新装应用。
