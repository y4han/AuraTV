# Aura TV

面向电视设备的轻量桌面环境。

纯 Java 与原生 View 实现，不使用 Gradle，不引入第三方库，也不内嵌 WebView。源码四千余行，APK 体积 510 KB。

![Aura TV 主界面](docs/preview.jpg)

预览图已隐藏顶部日期、时间和天气信息。实际桌面保留这些功能。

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

首页图标栏并非固定清单。首次启动时从已安装应用中按推荐顺序生成；此后可在设置中自行勾选，保存后按选择面板从上到下排列；未安装的包自动跳过，不留空位。

安装、卸载、更新或启停应用后，桌面自动刷新。在其他应用或设置页时，刷新推迟到返回桌面。卸载本身不会抹掉自选记录，重新安装后可回到原位。

### 全部应用

按上键进入，电视和普通安卓应用都能显示。同一应用的电视入口优先。

### 天气信息

天气默认开启。首次启动若没有手动城市或有效缓存，桌面会尝试 IP 自动定位。定位结果为估算值，部分地区显示英文地名。右上角仅在有天气数据时显示温度和城市。

- **保存城市**　手动输入的地名先发送到 OpenStreetMap 的 Nominatim，查不到时尝试 Open-Meteo 地理编码。已保存的手动模式不会查询 IP 定位服务。输入框留空不会改变现有模式。
- **IP 自动定位**　通过 ipwho.is 估计地区，使用公网出口 IP，无需设备位置权限。定位通常缓存 24 小时。主动选用该项会移除原手动选择。
- **查询天气**　坐标保留四位小数，交由 Open-Meteo 获取天气，通常每 30 分钟刷新。服务方可以看到连接的出口 IP。以上请求使用 HTTPS。地名数据来自 OpenStreetMap 贡献者及 Open-Meteo，天气数据来自 Open-Meteo。
- **关闭天气**　隐藏天气，停止定时刷新和后续请求，尝试中断正在进行的连接。已发出的请求无法撤回。关闭状态跨重启保留。城市、坐标与上次天气保留在应用本地。重新保存有效城市或选择 IP 自动定位可开启天气。

### 开机动画

开机后播放约一秒半的入场动画，元素依次浮入。由 `BootReceiver` 拉起，不会停留在原厂桌面。

### 按键音效

采用海信自带的「喜上眉梢」三音（焦点、确认、返回），由桌面自身播放。开启 Aura TV 无障碍服务后，可在其他应用内补充同一套按键音。关闭「桌面与全局按键音」会同时停止两处的 Aura 音效，不会静音其他应用自身的声音，也不会关闭开机交接。

可在设置中开关。

---

## 使用说明

### 遥控器按键映射

**首页**

| 按键 | 行为 |
| --- | --- |
| ← → | 在图标栏左右循环移动，较长的列表跟随焦点平移 |
| 上 | 进入全部应用 |
| OK | 启动当前应用 |
| 菜单键 | 打开设置 |
| 返回 | 无操作 |

**全部应用**

每页 4 列、3 行。方向键移动焦点，在末行按下进入下一页，在首行按上返回前一页。带翻页键的遥控器也可直接使用 Page Up / Page Down。OK 启动当前高亮应用，返回键回到首页。

从 Dock 的具体应用按上进入时，网格直接定位到它所在的页。从「全部应用」入口进入时，恢复上次网格焦点。

**设置页**

上下切换项目，OK 确认，返回关闭。

### 设置项说明

按遥控器**菜单键**打开，部分遥控器标注为「设置」键。

| 项目 | 说明 |
| --- | --- |
| 天气城市 | 保存城市、IP 自动定位或关闭天气 |
| 桌面与全局按键音 | 默认开启，升级后沿用原开关状态。全局补音需要无障碍服务 |
| 待机轮换 | 开启后 15 秒无操作，焦点自动移至下一个应用 |
| 开机动画 | 开关 |
| Dock 应用 | 进入勾选面板，决定首页显示哪些应用 |

### Dock 配置流程

面板列出设备上所有可启动应用，带 `✓` 的为当前选中项。

- 单击切换选中状态
- 「保存」按面板顺序写入配置并立即刷新首页。取消全部勾选后只保留「全部应用」入口
- 「恢复推荐」清除自选，返回默认列表
- 「取消」放弃修改

旧版使用无序集合保存自选成员。首次升级会固定当时读到的顺序，重新保存后按面板顺序排列。

面板内焦点闭环移动：行至末项后继续向下将回到按钮区，不会越出至背景上的应用卡片。

### ADB 调试接口

普通构建忽略 `set_city` 和 `force_intro`，不输出逐应用的预览日志。仅在隔离测试设备上使用诊断构建。下例使用独立包名，输出文件名自动追加 `-diagnostic`。诊断包的这两个参数也能被其他可启动桌面的应用调用，请勿分发。天气关闭时，诊断参数也不能重开天气。

```bash
APP_ID=io.github.aura.tvlauncher.localdiag AURA_DIAGNOSTICS=1 OUT_NAME=AuraTV-local ./app/build_apk.sh
adb install -r app/dist/AuraTV-local-diagnostic.apk
```

```bash
PKG=io.github.aura.tvlauncher.localdiag     # 诊断包的实际 applicationId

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

诊断包在装载预览时只记录取色来源和横幅是否存在。普通包和诊断包均不记录应用名称、包名、全局按键事件或其他应用的前台窗口变化。

```
preview src=preset banner=true
```

`src=preset` 表示使用预设颜色，`src=icon` 表示从图标取色，`src=fallback` 表示使用默认颜色。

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

# 指向已有且与脚本的调试别名和口令一致的密钥，先确认文件存在
KEYSTORE=/path/to/existing.keystore
test -f "$KEYSTORE" && KEYSTORE="$KEYSTORE" ./app/build_apk.sh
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

默认构建在本机 `app/keys/` 创建调试密钥。不同机器生成的密钥通常不同。Android 8 覆盖安装要沿用原包名和原签名证书，版本码不得降低。首次发布前确定并备份签名密钥，发布后不要直接换签。当前脚本固定使用调试别名和口令，单独设置 `KEYSTORE` 不支持任意自有密钥，指定路径不存在时还会生成调试密钥。

---

## 部署

### 安装步骤

仅在可信网络中开启电视的 ADB 调试，核对设备地址和授权提示。以下命令在电脑的 Bash 中执行，示例假设只连接一台电视。先保留原厂桌面，并确认可以用遥控器进入系统设置。

**1. 记录原状态。** 在本机输入电视地址，私下记下默认桌面的完整组件和已启用的无障碍服务。若系统返回选择器、没有默认项或不支持查询，在系统设置里核对并记录，不要把选择器当作原厂桌面。

```bash
read -r -p "电视 IP 和端口 " TV_ENDPOINT
if [[ -n "$TV_ENDPOINT" ]]; then adb connect "$TV_ENDPOINT"; fi
adb devices
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
adb shell settings get secure enabled_accessibility_services
```

公开反馈问题时，只摘录必要的错误信息。请遮盖序列号、网络地址、账户名、城市、个人应用和无障碍服务列表。不要上传完整的设备日志、偏好文件或签名密钥。

**2. 安装并试用。** 按实际 APK 修改 `PKG` 和文件名。组件名只有斜杠左侧使用安装包名，右侧固定为完整 Java 类名。先检查能否正常启动、进入设置、返回。此时无需更改默认桌面或启用无障碍。

```bash
PKG=io.github.aura.tvlauncher
APK=app/dist/AuraTV-1.0.apk
MAIN="$PKG/io.github.aura.tvlauncher.MainActivity"
adb install -r "$APK" && adb shell am start -n "$MAIN"
```

**3. 按需设为默认桌面。** 优先在系统设置中选择 Aura TV。支持以下命令的固件也可在同一终端执行，随后按 HOME 验证。若系统拒绝，保留原桌面，不要停用它。

```bash
adb shell cmd package set-home-activity "$MAIN"
```

**4. 按需开启全局按键音和开机交接。** 在系统设置的无障碍服务中单独启用对应的 Aura TV。该服务可感知其他应用的窗口和按键事件，开机时可能主动切回桌面。桌面内按键音不依赖这项授权。若系统限制开启，可继续使用基础桌面。不要覆盖服务列表或重置无障碍总开关。

### 常见问题

- **安装失败。** 先检查包名、签名证书和版本码。为保留用户数据，不要通过卸载旧版或清除数据解决冲突。更换包名会另装一份，配置相互独立。
- **找不到组件。** 确认变量 `PKG` 与 APK 一致。即使安装包名为 `com.example.mytv`，组件也应写成 `com.example.mytv/io.github.aura.tvlauncher.MainActivity`。
- **全局音效失效。** 在系统设置确认 Aura TV 的授权，必要时只重新开启该服务。用以下只读命令核对绑定，并确认之前启用的其他服务仍在。

```bash
adb shell settings get secure enabled_accessibility_services
adb shell dumpsys accessibility
```

### 恢复原厂桌面

1. 只撤销此次为 Aura TV 新开启的无障碍服务，其他服务保持原状。
2. 在系统设置中选回记录的桌面。若原来没有默认项，清除 Aura TV 的默认选择。也可将下方变量设为安装前记录的真实组件后执行。不要照搬其他机型的组件名。
3. 按 HOME 并重启验证。切回原桌面不会自动关闭 Aura TV 的开机广播。仅为试用新装的副本如仍自动启动，可在系统应用设置中停用该副本。不要停用原厂桌面。完成后断开 ADB，按需关闭调试。

```bash
read -r -p "输入已记录的原桌面组件（包名/类名）：" OLD_HOME
if [[ "$OLD_HOME" =~ ^[a-zA-Z0-9_.]+/[a-zA-Z0-9_.]+$ ]]; then
  adb shell cmd package set-home-activity "$OLD_HOME"
fi
```

---

## 通用性设计

不绑定特定设备，也不绑定固定应用清单。

### 应用发现机制

网格和 Dock 选择器使用相同的入口查询规则。

1. 同时查询 `CATEGORY_LEANBACK_LAUNCHER` 和 `CATEGORY_LAUNCHER`，按包名去重。电视入口优先，缺少时使用普通入口。
2. 保留可启动的系统应用和内置电视设置入口。通用查询跳过桌面自身、`com.android.settings` 和 `com.dangbei.tvlauncher`。
3. 个别普通安卓应用可能只支持触摸操作。

### 应用名称解析

内置表中已有的采用精修名称（如「云视听极光」而非「腾讯视频」）；表中未收录的直接读取应用自身 label，读取失败则以包名作为回退。

### 列表与预览内存

应用目录保存包名与显示名。Dock 可见区、当前网格页和最近使用栏按需生成图标，离开可见区后释放对应条目的图标引用。完整预览按需加载，前台缓存最多 4 项，桌面停止显示后最多保留 1 项。收到系统内存压力通知时可清空预览缓存，界面隐藏时也可释放普通图标引用。

离开桌面后停止时钟定时更新、自动天气请求、图标加载和待机轮换，已提交的手动选城仍可完成。回到桌面后按需恢复。只有 Dock 中至少有两个真实应用时才会启动待机轮换。

### 主题色提取

不依赖人工配色表，由 `BrandPalette` 从图标计算主色：

1. 将图标缩放至 48×48 采样
2. 过滤透明度过低、饱和度过低、过暗与过亮的像素
3. 按 24 个色相桶加权统计，取权重最高的色相
4. 色相旋转 +34° 得到辅助色

该逻辑对任意图标有效。已验证的极端样本包括 96×96 小图标、纯文字 logo 与复杂插画图标。

### 大图三级回退

按前述三级来源依次尝试。没有内置品牌卡且应用不提供横幅时，桌面使用图标与提取色合成 640×360 大图。诊断日志中的 `banner=false` 表示没有加载到应用横幅，`src` 仅说明取色来源。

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

仅当后者的包名、签名证书与已安装版本一致且版本码不降低时，才可原地升级并保留应用数据。升级后核对 Dock 自选、天气设置、默认桌面及无障碍绑定。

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
    AppCatalog.java                电视与普通应用入口查询
    DockPreferences.java           自选成员与顺序兼容
    AllAppsView.java               全部应用的当前页
    AppPages.java                  网格跨页及 Dock 可见范围
    AppTile.java                   应用名称和可见图标
    TileLoader.java                在后台生成可见图标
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
