# Citywave（原生版）

Kotlin + Android View + media3/ExoPlayer 的 TCL 电视原生实现，替换掉此前的 WebView 壳。
目标机型 TCL 75N9L-BA73：Android 11 / API 30 / armeabi-v7a / 1920×1080 / density 240。

设计与数据细节见 `../文档/设计规范.md`、`../文档/数据与接口.md`、`../文档/实现计划.md`。

## 交付物

| 文件 | 说明 |
| --- | --- |
| `app/build/outputs/apk/release/app-release.apk` | 构建产物，当前用 Android Debug 签名，`3.1.0 (versionCode 4)` |
| `app/src/main` | 完整源码 |

APK 不含任何 `.so`，与 CPU 架构无关，32 位电视可直接装。

## 安装

**这台 TCL 电视必须用 `tools/tcl-install.sh`**：TCL 把 `com.android.packageinstaller`
注册成 Required verifier，直接 `adb install` / `pm install` 会报
`INSTALL_FAILED_VERIFICATION_FAILURE`。正确做法是临时停用安装器 → 覆盖安装 → 立刻恢复安装器。

```sh
adb connect 192.168.110.110:5555
./tools/tcl-install.sh app/build/outputs/apk/release/app-release.apk 192.168.110.110:5555
```

脚本内部就是：`pm disable-user --user 0 com.android.packageinstaller` →
`pm install -r /data/local/tmp/x.apk`（`-r` 保留设置和数据）→ `pm enable com.android.packageinstaller`，
并用 `trap` 保证中途失败也会把安装器恢复回来，装完再 `pm list packages -e | grep packageinstaller` 确认。
脚本依赖 PATH 里的 `adb`（`export PATH="$ANDROID_HOME/platform-tools:$PATH"`）。

U 盘方式：把 APK 拷到 U 盘根目录，在电视文件管理器里打开安装。

## 遥控器规则

- 方向键移动焦点：国家网格按 5 列、筛选页按 4 列，有各自的左右 / 上下规则。
- 电台列表、收藏列表的整行上，「右」被吞掉（避免焦点跑到顶部或底部），「左」交回系统焦点搜索。
- 城市页左右分栏：在城市列表上按「右」跳到右侧电台预览，「左」再回到城市列表。
- 任何页面：底部 Dock 的上一台 / 下一台，以及遥控器物理「上一首 / 下一首」都能切台。
- 确认键：在列表项上播这个台；在 Dock 或空白处是播放 / 暂停。
- 长按确认键（约 0.6 秒）或菜单 / 设置键：弹出工具菜单（收藏、重新连接、查看电台信息、关闭）。
- 返回键：先关工具菜单 / 弹窗，再退回上一页；已在首页时提示「再按一次返回键退出」，
  2 秒内再按才真正退出；其它根页面按返回回首页。
- 音量键：直接调电视音量，Dock 上的音量条只读显示。
- 无操作进屏保：设置里可选 关闭 / 2 分钟 / 10 分钟 / 30 分钟，默认 10 分钟。
  屏保是应用内自绘的（不走系统 Dream，这台电视 `screensaver_enabled = 0`，调
  `com.android.systemui.Somnambulator` 会立刻返回）：橙点四角轮换发射扩散圆环 +
  缓慢漂移的星云色斑 + 横向巡游的时钟，全屏元素每帧都在动压烧屏；按任意键退出，音频继续播。

## 行为说明

- 后台播放：播放器在 `MediaSessionService` 里，按 Home 后继续播，通知栏可暂停。
- 数据全部内置：`assets/data/` 为 15,844 台 / 205 国 / 11 类型 / 99 语言的定长目录 + 字符串池，
  启动只解析 19KB 的 `index.json`，目录用 mmap，冷启动不碰 4MB 原始 JSON。
- 收藏 / 最近 / 上次电台 / 上次国家 / 排序 / 筛选存在 SharedPreferences（`citywave`），卸载才会清。
- 随机听优先级：已探 CORS 且码率 ≥128k（或未知）→ 热度 ≥3 → 全量兜底。
- 播放失败自动跳下一台；连接 5 秒没出声也当作不通自动换下一个；连续 6 台失败停下并提示。
- 码率 0 显示「码率未知」；`prec > 2` 的台不显示城市。
- 声音走电视当前音频输出（扬声器 / HDMI ARC / 光纤 / 蓝牙），应用不做二次音量控制。
- 搜索索引在启动线程预热；结果按前缀命中优先，再按热度排。

## 代码结构

```
Citywave/app/src/main/java/com/fm/citywave/
  MainActivity.kt          壳：密度校正(1u=1%屏宽)、顶栏 + 页面栈 + 底部 NowBar、全局按键
  ui/                      设计 token、手绘图标、焦点态、顶栏 / NowBar、弹层、页面、首页信号地图
  data/DataRepository.kt   index.json + catalog.bin + strings.bin + cities.json
  data/Store.kt            收藏 / 最近 / 上次电台 / 筛选
  model/Models.kt          Station / Country / Genre / Lang / Region / City / Filters
  player/                  media3 MediaSessionService + MediaController 封装 + 媒体键钩子
```

## 数据重新生成

电台目录直接从公开的 Radio Browser API 独立拉取并构建，不依赖外部快照目录：

```sh
python3 tools/build_data.py     # 直接拉取 Radio Browser 并生成 assets/data/*（index.json / catalog.bin / strings.bin / cities.json）
python3 tools/build_flags.py --src <flag-icons-svg-dir>  # 从官方 lipis/flag-icons SVG 渲染 assets/flags/*.png
python3 tools/build_fonts.py    # res/font/noto_sans_sc_*.ttf（含界面用字，勿漏跑）
```

## 构建

```sh
export ANDROID_HOME=<Android SDK 路径>
export JAVA_HOME=<JDK 17+ 路径>
cd Citywave
./gradlew --no-daemon assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

## 已知限制

- 只有 HLS / 直连音频，网页版里少数依赖页面脚本的特殊源可能播不出来。
- 部分电台服务器不稳定，失败时按提示换台即可。
- 国家页每屏 5×5=25 格，中国固定第一格。
