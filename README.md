# Aura TV

面向电视设备的轻量桌面环境。

纯 Java 与原生 View 实现，不使用 Gradle，不引入第三方库，也不内嵌 WebView。源码四千余行，APK 体积 510 KB。

![Aura TV 主界面](docs/preview.jpg)

## 目录

- [概述](#概述)
  - [项目定位](#项目定位)
  - [适用范围](#适用范围)
- [功能特性](#功能特性)
  - [动态极光背景](#动态极光背景)
  - [焦点大卡预览](#焦点大卡预览)
  - [动态 Dock](#动态-dock)
  - [全部应用](#全部应用)
  - [天气信息](#天气信息)
  - [开机动画](#开机动画)
  - [按键音效](#按键音效)
- [使用说明](#使用说明)
  - [遥控器按键映射](#遥控器按键映射)
  - [设置项说明](#设置项说明)
  - [Dock 配置流程](#dock-配置流程)
  - [ADB 调试接口](#adb-调试接口)
- [构建](#构建)
  - [环境要求](#环境要求)
  - [构建命令与参数](#构建命令与参数)
  - [构建流程](#构建流程)
  - [签名管理](#签名管理)
- [部署](#部署)
  - [安装步骤](#安装步骤)
  - [常见问题](#常见问题)
  - [恢复原厂桌面](#恢复原厂桌面)
- [通用性设计](#通用性设计)
  - [应用发现机制](#应用发现机制)
  - [应用名称解析](#应用名称解析)
  - [主题色提取](#主题色提取)
  - [大图三级回退](#大图三级回退)
- [实现说明](#实现说明)
  - [渲染性能](#渲染性能)
  - [多 applicationId 构建](#多-applicationid-构建)
  - [按键音实现](#按键音实现)
  - [无障碍服务职责](#无障碍服务职责)
- [源码结构](#源码结构)
- [许可](#许可)

---

## 概述

### 项目定位

一套面向电视的极简桌面。原厂桌面使用一段时间后会逐渐变重：首页布满运营推荐位，常用应用需翻越多个页面才能找到；滑动存在顿挫感，开机需十余秒方可显示画面；配色缺乏统一，风格各异的运营图叠加在一起。

Aura TV 仅保留必要元素：一排常用应用、一张当前应用的大图、一个与应用同色的背景。无推荐位、无广告、无需登录账号，除天气外不联网。

### 适用范围

| 项目 | 支持情况 |
| --- | --- |
| 系统版本 | Android 8.0（API 26）及以上 |
| 设备类型 | 智能电视、电视盒子、投影仪，也支持普通安卓设备 |
| 输入方式 | 遥控器方向键 / OK 键，也兼容键盘、手柄 |
| 分辨率 | 界面尺寸全部用 dp，随屏幕密度缩放，不写死像素 |
| 厂商 | 不依赖厂商定制，海信、小米、索尼、TCL 等通用 |

`leanback` 与触摸屏两项在清单中都声明为非必需，因此非 TV 设备也能安装并运行。

---

## 功能特性

### 动态极光背景

全屏流动的极光，颜色取自当前选中的应用，切换焦点时颜色平滑过渡而非直接跳变。

背景逐帧计算，并非静态图。内部按 480×270 绘制后放大铺满屏幕，以此降低 GPU 开销。

静止 15 秒后极光开始缓慢漂移，效果类似屏保，可在设置中关闭。

### 焦点大卡预览

焦点所在的应用会在左侧展开一张大图，包含应用图标、应用名称、分类与一句简介；右侧以大号字体呈现应用名称。

大图有三个来源，按顺序回退：

| 顺序 | 来源 | 说明 |
| --- | --- | --- |
| 1 | 内置品牌卡 | 项目自带八张成品卡：芒果、奇异果、酷喵、极光、央视频、小电视、虎牙、红果 |
| 2 | 应用自带 banner | 读取 APK 中的 leanback banner，即 16:9 规格图 |
| 3 | 即时合成 | 从图标提取主色与辅色，实时绘制 640×360 大图 |

第三级确保后装的任意应用均有可用大图，即使该应用未提供任何图像资源。

### 动态 Dock

首页图标栏并非固定清单。首次启动时从已安装应用中按推荐顺序生成；此后可在设置中自行勾选，排列顺序即勾选列表顺序；未安装的包自动跳过，不留空位。

更换设备或增删应用后，图标栏随之调整。

### 全部应用

按上键进入，展示设备上所有可启动的应用，名称取自应用自身的 label。

### 天气信息

右上角显示当前天气，通过公网 IP 定位、Open-Meteo 取数，无需 API key。定位精度至区县，境内显示「省 / 市 · 区县」，境外仅显示城市名。离线时保留上次结果，不显示错误提示。

### 开机动画

开机后播放约一秒半的入场动画，元素依次浮入。由 `BootReceiver` 拉起，不会停留在原厂桌面。

### 按键音效

采用海信自带的「喜上眉梢」三音（焦点、确认、返回），由桌面自身播放。无障碍服务将同一套音效覆盖至其他应用，使设置页与视频应用内按键同样发声。单次按键仅播放一次。

可在设置中开关。

---

## 使用说明

### 遥控器按键映射

**首页**

| 按键 | 行为 |
| --- | --- |
| ← → | 在图标栏左右移动焦点 |
| 上 | 进入全部应用 |
| OK | 启动当前应用 |
| 菜单键 | 打开设置 |
| 返回 | 无操作 |

**全部应用**

方向键在网格内移动，OK 启动，返回回到首页。

**设置页**

上下切换项目，OK 确认，返回关闭。

### 设置项说明

按遥控器**菜单键**打开，部分遥控器标注为「设置」键。

| 项目 | 说明 |
| --- | --- |
| 天气城市 | 手动指定城市，留空则按 IP 自动定位 |
| 按键音效 | 开关，默认开启 |
| 待机轮换 | 开启后 15 秒无操作，焦点自动移至下一个应用 |
| 开机动画 | 开关 |
| Dock 应用 | 进入勾选面板，决定首页显示哪些应用 |

### Dock 配置流程

面板列出设备上所有可启动应用，带 `✓` 的为当前选中项。

- 单击切换选中状态
- 「保存」写入配置并立即刷新首页
- 「恢复推荐」清除自选，返回默认列表
- 「取消」放弃修改

面板内焦点闭环移动：行至末项后继续向下将回到按钮区，不会越出至背景上的应用卡片。

### ADB 调试接口

```bash
PKG=io.github.aura.tvlauncher     # 替换为实际 applicationId

# 仅使用公开测试地名，避免将个人地址写入命令历史或发送给地理编码服务
read -r -p "测试城市（中文或英文字母） " TEST_CITY
if [[ "$TEST_CITY" =~ ^[[:alpha:]]+$ ]]; then
  adb shell am start -n "$PKG/io.github.aura.tvlauncher.MainActivity" --es set_city "$TEST_CITY"
fi

# 重播开机动画，无需重启设备
adb shell am start -n $PKG/io.github.aura.tvlauncher.MainActivity --ez force_intro true

# 查看应用加载与取色来源
adb logcat -s AuraTV:I
```

日志为每个应用输出一行，示例已隐去名称和包名。

```
APP [package] | [label] | main=#2F86FF accent=#20D6F2 src=preset | banner=1.78 icon=256x256
```

`src=preset` 表示使用内置品牌卡，`src=icon` 表示颜色提取自图标。

---

## 构建

### 环境要求

无需 Gradle 与 Android Studio。需要 JDK、Android SDK 的 build-tools 与任一 platform，以及 Python 3（用于将 dex 写入 APK）。

`ANDROID_HOME` 下应包含以下内容：

```
build-tools/<version>/aapt2
build-tools/<version>/zipalign
build-tools/<version>/lib/d8.jar
build-tools/<version>/lib/apksigner.jar
platforms/<version>/android.jar
```

Windows 下脚本自动补全 `.exe` 后缀；未设置 `JAVA_HOME` 时回退至 PATH 中的 `java`、`javac`、`keytool`。

### 构建命令与参数

```bash
# 默认包名 io.github.aura.tvlauncher
ANDROID_HOME=/path/to/android-sdk ./app/build_apk.sh

# 指定包名；覆盖已有桌面时必须沿用其原 applicationId 才能升级
APP_ID=com.example.mytv ANDROID_HOME=/path/to/android-sdk ./app/build_apk.sh

# 同时修改版本号与输出文件名
APP_ID=com.example.mytv VERSION_CODE=2 VERSION_NAME=1.1 OUT_NAME=AuraTV-1.1 \
  ANDROID_HOME=/path/to/android-sdk ./app/build_apk.sh

# 使用自有签名
KEYSTORE=/path/to/my.keystore ./app/build_apk.sh
```

产物位于 `app/dist/`，构建结束后输出 sha256。

### 构建流程

与 Gradle 的步骤一致，由脚本逐步执行：

```
aapt2 compile   →  编译资源
aapt2 link      →  链接资源、生成 R.java、写入包名
javac           →  编译 Java
d8              →  class 转 dex
zip             →  写入 classes.dex
zipalign        →  四字节对齐
apksigner       →  签名
```

### 签名管理

首次构建会在 `app/keys/` 生成一个 keystore。后续升级必须使用同一个，否则系统会拒绝覆盖安装。正式发布应替换为自有密钥并妥善保存。

---

## 部署

### 安装步骤

前提为设备已开启 ADB 调试。海信 VIDAA 在「设置 → 关于 → 开发者选项」中开启，其他品牌路径相近。

```bash
# 1. 连接；按提示输入设备地址和端口
read -r -p "电视 IP 和端口 " TV_ENDPOINT
if [[ -n "$TV_ENDPOINT" ]]; then adb connect "$TV_ENDPOINT"; fi
adb devices

# 2. 安装
adb install -r app/dist/AuraTV-1.0.apk

# 3. 设为默认桌面（类名必须完整）
adb shell cmd package set-home-activity \
    io.github.aura.tvlauncher/io.github.aura.tvlauncher.MainActivity

# 4. 启用无障碍服务（全局按键音依赖它，类名同样必须完整）
adb shell settings put secure enabled_accessibility_services \
    io.github.aura.tvlauncher/io.github.aura.tvlauncher.AuraBootAccessibilityService
adb shell settings put secure accessibility_enabled 1

# 5. 启动
adb shell am start -n io.github.aura.tvlauncher/io.github.aura.tvlauncher.MainActivity
```

将 `io.github.aura.tvlauncher` 替换为构建时使用的 `APP_ID`。

### 常见问题

**组件类名不可简写。** 完整路径为 `io.github.aura.tvlauncher.MainActivity`，写成 `.MainActivity` 会失败：

```
java.lang.IllegalArgumentException: Component ... cannot be home on user 0
```

**重装后需重新绑定无障碍服务。** 卸载重装会清除绑定，表现为桌面内有按键音、其他应用无声。重新执行第 4 步；若仍不生效，重置开关以触发重新绑定：

```bash
adb shell settings put secure accessibility_enabled 0
adb shell settings put secure accessibility_enabled 1
```

确认绑定状态：

```bash
adb shell dumpsys accessibility | grep "Aura TV"
```

### 恢复原厂桌面

```bash
adb shell cmd package set-home-activity com.jamdeo.tv.vod/.MainActivity
```

`com.jamdeo.tv.vod` 为海信原厂桌面，其他品牌替换为对应包名。该包不应停用，停用后开机可能长时间停留在「信号搜索中」。

---

## 通用性设计

不绑定特定设备，也不绑定固定应用清单。

### 应用发现机制

不依赖白名单，按以下顺序查找：

1. `CATEGORY_LEANBACK_LAUNCHER`，即电视专用应用
2. 结果为空时回退 `CATEGORY_LAUNCHER`，普通安卓应用同样纳入，兼容非 TV 设备
3. 排除自身、系统设置页及显式排除的包

### 应用名称解析

内置表中已有的采用精修名称（如「云视听极光」而非「腾讯视频」）；表中未收录的直接读取应用自身 label，读取失败则以包名作为回退。

### 主题色提取

不依赖人工配色表，由 `BrandPalette` 从图标计算主色：

1. 将图标缩放至 48×48 采样
2. 过滤透明度过低、饱和度过低、过暗与过亮的像素
3. 按 24 个色相桶加权统计，取权重最高的色相
4. 色相旋转 +34° 得到辅助色

该逻辑对任意图标有效。已验证的极端样本包括 96×96 小图标、纯文字 logo 与复杂插画图标。

### 大图三级回退

按前述三级来源依次尝试。没有内置品牌卡且应用不提供横幅时，桌面使用图标与提取色合成 640×360 大图。


---

## 实现说明

### 渲染性能

三项措施保证流畅度。

**低分辨率中间缓冲。** 极光内部按 480×270 绘制，再通过 `Canvas.scale` 放大至 1920×1080。实测直接按 1080p 绘制为 216–242 毫秒每帧，约合 4 帧每秒；480×270 为 18–22 毫秒，约合 55 帧。超过 960×540 后帧率开始下降。

**无布局嵌套。** 整个界面由一个 `FrameLayout` 与若干自定义 View 构成，不使用 `RecyclerView`，也不存在多层 `ConstraintLayout`。焦点变化直接触发状态重绘，不触发 `requestLayout`。

**绘制路径零分配。** 渐变、画笔、矩形均预先创建并复用，避免 GC 抖动。

### 多 applicationId 构建

Java 包名固定为 `io.github.aura.tvlauncher`，源码不变。`AndroidManifest.xml` 中写入模板包名，构建时由 `aapt2 link --rename-manifest-package "$APP_ID"` 覆盖为目标包名。

```bash
APP_ID=io.github.aura.tvlauncher ./build_apk.sh    # 全新安装
APP_ID=com.your.tvhome ./build_apk.sh              # 覆盖设备上已有桌面
```

后者对系统而言仍是同一应用，因此用户数据、Dock 自选与无障碍绑定均得以保留。

### 按键音实现

厂商固件中的全局按键音由广告服务提供（海信为 `com.hisense.business.ad` 中的 `WatchingAccessibilityService`）。停用这些包后系统级按键音链路随即中断：设置页试听仍可发声，因其直接播放 ogg 文件，但其他界面按键无声。

处理方式是将官方三个 ogg 内置至 APK（`res/raw/sfx_hs_*.ogg`），由桌面通过 `SoundPool` 播放；无障碍服务同时监听其他应用的按键事件，播放同一套音效。由此无需启用广告包，全局仍具备按键音。

需要注意：海信按键音经由 native/HAL 层输出，不产生 `AudioTrack` 日志，因此无法通过 logcat 判断是否播放。

### 无障碍服务职责

`AuraBootAccessibilityService` 承担两项功能：

1. 开机后将前台切换至 Aura，启动较慢时多次重试
2. 为其他应用补充按键音

上述两处注册均需写入完整类名路径，简写会静默失效。

---

## 源码结构

```
app/
  AndroidManifest.xml        模板包名，构建时被 --rename-manifest-package 覆盖
  build_apk.sh               aapt2 → javac → d8 → zipalign → apksigner
  assets/fonts/              Quicksand（SIL OFL 授权）
  res/drawable-nodpi/        内置品牌大图，共八张
  res/raw/                   海信官方按键音
  src/io/github/aura/tvlauncher/
    MainActivity.java              界面主体：焦点、模式切换、设置、Dock 配置
    AuroraBackdropView.java        实时极光，内部 480×270
    StaticAuroraView.java          设置页静态同色背景
    DockView.java                  首页图标栏
    AllAppsView.java               全部应用
    FocusPreviewView.java          左侧大图
    AppEntry.java                  应用条目装载，含大图三级回退
    BrandPalette.java              图标取色，24 色相桶
    IconArt.java                   图标处理与大图合成
    WeatherRepository.java         定位与天气
    WeatherIconView.java           绘制式天气图标，不使用图片资源
    Sfx.java                       按键音，SoundPool 单流
    AuraBootAccessibilityService.java  开机交接与全局按键音
    BootReceiver.java              开机广播
    BootIntroView.java             开机动画
    Ui.java                        字体与颜色工具
```

---

## 许可

代码以 **MIT** 许可发布，见 [LICENSE](LICENSE)。

| 资源 | 来源 |
| --- | --- |
| `assets/fonts/Quicksand-Bold.ttf` | SIL Open Font License 1.1，许可文本见同目录 `OFL.txt` |
| `res/raw/sfx_hs_*.ogg` | 取自海信电视固件，仅用于按键音兼容 |
| `res/drawable-nodpi/brand_*.jpg` | 应用图标与商标归各自权利人所有，此处仅作展示 |
