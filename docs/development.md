# 构建与开发

[返回首页](../README.md) · [安装到电视](installation.md) · [多包名与覆盖升级](#多包名与覆盖升级) · [本地诊断](#本地诊断) · [源码导览](#源码导览) · [兼容性评估](compatibility.md) · [发布前核对](#发布前核对)

Aura TV 使用纯 Java 与 Android 原生 View。仓库中的 [构建脚本](../app/build_apk.sh) 直接调用 Android SDK 和 JDK，不需要 Gradle、Android Studio 或第三方运行库。`minSdkVersion` 为 26，`targetSdkVersion` 为 28。

## 构建第一个 APK

以下命令在仓库根目录的 Bash 中运行。建议从已验证的 Linux 环境开始，使用 JDK 21、Android SDK Platform 35、Build Tools 35.0.0 和 Python 3。脚本以 Java 8 源码级别编译，脚本需要支持 `mapfile -d` 的 Bash 4.4 或更新版本。

- `java`、`javac` 和 `keytool` 可从 `JAVA_HOME/bin` 或 `PATH` 找到。
- 脚本调用 `python` 写入 DEX，请确认它指向 Python 3。另需 `sort -V` 和 `sha256sum`。
- `ANDROID_HOME` 指向包含 `platforms/` 和 `build-tools/` 的 SDK 根目录。未设置时使用仓库内的 `toolchain/sdk/`。脚本按版本排序，分别使用两个目录中的最高版本。
- Windows 路径适配面向 Git Bash、MSYS2 和 Cygwin。Windows 自动构建使用 Git Bash，在带空格的路径内构建三个变体。使用 `AURA_PLATFORM=android-35` 和 `AURA_BUILD_TOOLS=35.0.0` 可固定 SDK 版本。

```bash
# 先将 ANDROID_HOME 设为本机 SDK 根目录，或将 SDK 放在 toolchain/sdk/
python --version
./app/build_apk.sh
```

默认输出为 `app/dist/AuraTV-1.0.apk`。脚本会打印应用包名、版本、签名验证结果和文件 SHA-256。安装步骤见[首次启动](installation.md#安装与首次启动)。

| 步骤 | 脚本做了什么 |
| --- | --- |
| `aapt2 compile` 与 `aapt2 link` | 编译资源，生成 `R.java`，写入安装包名和版本 |
| `javac` 与 `d8` | 编译 Java 源码，生成 `classes.dex` |
| Python 与 `zipalign` | 把 DEX 写入 APK，执行四字节对齐 |
| `apksigner` 与 `aapt2 dump badging` | 签名、验签，核对成品包名和版本 |

## 多包名与覆盖升级

**希望与现有桌面并存**时，使用新的 `APP_ID`。下面的示例会生成独立安装的 `app/dist/AuraTV-test.apk`。两个副本的设置互相独立，开机时也可能分别启动。

```bash
APP_ID=com.example.auratv.test OUT_NAME=AuraTV-test ./app/build_apk.sh
```

**希望覆盖已有安装**时，先核对旧包的安装包名、版本码与签名证书。以下示例演示如何升级刚才的测试包，默认沿用同一工作目录中的调试密钥。

```bash
APP_ID=com.example.auratv.test VERSION_CODE=2 VERSION_NAME=1.1 \
  OUT_NAME=AuraTV-test-1.1 ./app/build_apk.sh
```

| 环境变量 | 默认值 | 用途 |
| --- | --- | --- |
| `APP_ID` | `io.github.aura.tvlauncher` | 安装包名。覆盖安装时与旧版一致 |
| `VERSION_CODE` | `1` | 正整数。升级时建议递增，不可低于旧版 |
| `VERSION_NAME` | `1.0` | 面向用户的版本名 |
| `OUT_NAME` | `AuraTV-1.0` | 输出文件名，不含扩展名。版本名变化时需单独设置 |
| `KEYSTORE` | `app/keys/aura-debug.keystore` | 指定已有密钥库时，文件必须存在且可读 |
| `AURA_SIGNING` | `debug` | 设置为 `release` 后启用正式签名核对 |
| `AURA_DIAGNOSTICS` | `0` | 设为 `1` 启用诊断，文件名自动追加 `-diagnostic` |

Java 类包名固定为 `io.github.aura.tvlauncher`。脚本通过 `aapt2 link --rename-manifest-package` 改写安装包名。例如，独立测试包的主界面组件写作 `com.example.auratv.test/io.github.aura.tvlauncher.MainActivity`。

### 签名与版本核对

仅在默认调试模式且未指定 `KEYSTORE` 时，脚本会按需生成本机调试密钥。显式传入不存在的路径会停止构建。既有调试安装可沿用原调试密钥和原安装包名升级。**请勿将调试密钥用于正式发布。** 正式模式拒绝诊断构建和默认调试别名，要求指定已有密钥库、别名、口令及预期证书指纹。

核对上面的两个示例 APK 时，将 `BT` 指向实际使用的 Build Tools 目录。比较两次输出的包名和签名证书 SHA-256，并确认新版版本码更高。

```bash
BT="${ANDROID_HOME:-$PWD/toolchain/sdk}/build-tools/35.0.0"
for APK in app/dist/AuraTV-test.apk app/dist/AuraTV-test-1.1.apk; do
  "$BT/aapt2" dump badging "$APK" | sed -n '1p'
  java -jar "$BT/lib/apksigner.jar" verify --print-certs "$APK"
  sha256sum "$APK"
done
```

证书指纹用来核对签名身份。文件 SHA-256 用来核对同一个 APK 在传输前后是否一致，不同版本的文件摘要通常不同。请在仓库外安全备份已有签名密钥，升级冲突时不要先卸载旧版。

### 使用已有正式签名

先从可信的旧 APK 核对包名、最高版本码和签名证书指纹。首次发布时应在受控环境中创建、备份密钥并独立核准证书指纹。密钥库放在仓库外。调试密钥和正式密钥不同，不能靠修改版本码让两者互相覆盖。

在本地 Bash 中运行下面的命令。口令通过隐藏输入读取，子 shell 退出后变量随之释放。签名证书指纹请使用 `apksigner verify --print-certs` 输出的 64 位证书 SHA-256，不含冒号。签名与版本核对通过后才会将新 APK 移入输出位置。构建失败时不要发布目录中残留的旧 APK。

```bash
(
  set +x
  set -eu
  export AURA_SIGNING=release
  read -r -p "安装包名 " APP_ID
  read -r -p "版本码 " VERSION_CODE
  read -r -p "版本名 " VERSION_NAME
  read -r -p "密钥库绝对路径 " KEYSTORE
  read -r -p "私钥别名 " AURA_KEY_ALIAS
  read -r -p "预期证书 SHA-256 " AURA_CERT_SHA256
  : "${APP_ID:?}" "${VERSION_CODE:?}" "${VERSION_NAME:?}"
  read -r -s -p "密钥库口令 " AURA_STORE_PASS
  echo
  read -r -s -p "私钥口令（与库口令相同可留空） " AURA_KEY_PASS
  echo
  export APP_ID VERSION_CODE VERSION_NAME KEYSTORE AURA_KEY_ALIAS
  export AURA_CERT_SHA256 AURA_STORE_PASS AURA_KEY_PASS
  OUT_NAME="AuraTV-$VERSION_NAME-release" ./app/build_apk.sh
)
```

不要把口令、环境变量转储、签名文件或未脱敏日志放进工单。用 `bash tests/signing.sh` 可在临时目录生成一次性测试密钥，检查签名路径、错误口令、错误指纹和诊断包拒绝逻辑。测试密钥与 APK 均随测试清理。

## 自动构建与回归

[![Android 构建与回归](https://github.com/y4han/AuraTV/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/y4han/AuraTV/actions/workflows/build.yml)

向 `main` 推送、向 `main` 提交拉取请求或手动触发时，[Android build](https://github.com/y4han/AuraTV/actions/workflows/build.yml) 会在 Linux 上用 JDK 21、Android Platform 35 和 Build Tools 35.0.0 运行以下命令。Windows 作业另用 Git Bash 检查三种包的元数据、签名、权限和资源。

```bash
bash tests/ci.sh
```

完整检查需要第一个 APK 所用的本地工具。仅运行交互逻辑测试时，在仓库根目录执行 `bash tests/offline/run.sh`，只需 Bash、JDK 和 Python 3。测试中的 Android、JSON、网络和音频替身只在宿主机编译，部分检查会提取源码中的方法。它们不进入 APK，也不能代替电视上的声音、显示和性能验收。

完整检查在临时目录中生成调试密钥和签名测试用密钥，构建默认包、独立包名和诊断包。检查内容包括 APK 对齐、v2/v3 签名、包名、版本、SDK、权限、诊断标记、资源内容和两种普通包的 DEX 一致性。结束后删除临时目录。工作流只读取仓库内容，不使用正式密钥，不上传 APK，也不自动发布 Release。不同运行使用不同测试证书，产物摘要仅用于对应的一次构建。

## 本地诊断

普通构建忽略 `set_city` 和 `force_intro`，也不记录单个应用的预览信息。诊断构建只用于隔离的测试设备，其他应用也可能通过 Intent 传入诊断参数。请勿公开分发诊断包。

```bash
PKG=io.github.aura.tvlauncher.localdiag
APP_ID="$PKG" AURA_DIAGNOSTICS=1 OUT_NAME=AuraTV-local ./app/build_apk.sh
adb install -r app/dist/AuraTV-local-diagnostic.apk
MAIN="$PKG/io.github.aura.tvlauncher.MainActivity"
```

在同一终端中按需运行以下命令。开机动画开关关闭时不会重播。天气关闭时，诊断参数不会重新开启天气。城市查询会请求地理编码服务，只使用公开测试地名。

```bash
adb shell am start -n "$MAIN" --ez force_intro true
read -r -p "测试城市（中文或英文字母） " TEST_CITY
if [[ "$TEST_CITY" =~ ^[[:alpha:]]+$ ]]; then
  adb shell am start -n "$MAIN" --es set_city "$TEST_CITY"
fi
adb logcat -s AuraTV:I
```

预览诊断日志只包含取色来源和横幅状态，例如 `preview src=preset banner=true`。`preset` 表示预设颜色，`icon` 表示图标取色，`fallback` 表示默认配色。`banner=true` 表示加载到了可用横幅，但内置品牌卡的显示优先级更高。

## 源码导览

| 从哪里开始 | 实现要点 |
| --- | --- |
| [MainActivity](../app/src/io/github/aura/tvlauncher/MainActivity.java) | 首页与网格切换、按键分发、设置面板、生命周期和待机轮换 |
| [DockPicker](../app/src/io/github/aura/tvlauncher/DockPicker.java) · [PanelUi](../app/src/io/github/aura/tvlauncher/PanelUi.java) | 临时勾选、焦点循环、共用面板样式 |
| [BootPolicy](../app/src/io/github/aura/tvlauncher/BootPolicy.java) | 开机开关、计时、重试限制和当前开机周期的完成标记 |
| [AppCatalog](../app/src/io/github/aura/tvlauncher/AppCatalog.java) · [DockPreferences](../app/src/io/github/aura/tvlauncher/DockPreferences.java) | 合并电视与普通启动入口，按包名去重。兼容旧版勾选集合并单独保存顺序 |
| [AppPages](../app/src/io/github/aura/tvlauncher/AppPages.java) · [DockView](../app/src/io/github/aura/tvlauncher/DockView.java) · [AllAppsView](../app/src/io/github/aura/tvlauncher/AllAppsView.java) | 计算网格分页、焦点位置和常用栏可见范围 |
| [AppTile](../app/src/io/github/aura/tvlauncher/AppTile.java) · [TileLoader](../app/src/io/github/aura/tvlauncher/TileLoader.java) | 按需加载可见图标，离开前台时暂停任务并忽略过期结果 |
| [AppEntry](../app/src/io/github/aura/tvlauncher/AppEntry.java) · [IconArt](../app/src/io/github/aura/tvlauncher/IconArt.java) · [FocusPreviewView](../app/src/io/github/aura/tvlauncher/FocusPreviewView.java) | 先找内置品牌卡，再取应用横幅，最后尝试合成 640 × 360 预览图 |
| [BrandPalette](../app/src/io/github/aura/tvlauncher/BrandPalette.java) · [AuroraBackdropView](../app/src/io/github/aura/tvlauncher/AuroraBackdropView.java) | 优先使用预设配色。需要取色时采样 48 × 48 图标，按 24 个色相区间加权。极光在 480 × 270 缓冲区绘制，目标间隔 41 毫秒 |
| [WeatherRepository](../app/src/io/github/aura/tvlauncher/WeatherRepository.java) · [WeatherIconView](../app/src/io/github/aura/tvlauncher/WeatherIconView.java) | 城市解析、IP 定位、天气请求和本机缓存。天气图标在本地绘制 |
| [BootReceiver](../app/src/io/github/aura/tvlauncher/BootReceiver.java) · [BootIntroView](../app/src/io/github/aura/tvlauncher/BootIntroView.java) | 开机广播与入场动画，动画开关仅控制播放 |
| [AuraBootAccessibilityService](../app/src/io/github/aura/tvlauncher/AuraBootAccessibilityService.java) · [Sfx](../app/src/io/github/aura/tvlauncher/Sfx.java) | 开机切回桌面、全局按键音、音效去重以及共用开关 |

完整预览缓存前台最多保留 4 项，桌面停止显示后最多保留 1 项。

### 改动后如何验证

1. 分别用默认包名和独立包名构建，检查产物的包名、版本、签名和大小。确认 `minSdkVersion` 仍为 26、`targetSdkVersion` 仍为 28。
2. 在测试设备上保存常用栏、手动城市和按键音状态，使用相同包名与密钥覆盖安装，检查这三项以及 HOME 和无障碍绑定。
3. 验证空常用栏、超过一页的应用列表、最后一行不满四个图标、安装或移除应用后返回桌面等场景。
4. 关闭天气并重启，确认天气仍隐藏且无后续天气请求。手动城市模式下不应发起 IP 定位。
5. 在目标电视（海信 VIDAA，Android 8.0，2 GB 内存）上多次进入视频应用后按 HOME，观察焦点和预览恢复。比较相同场景下的 `dumpsys meminfo` 与 `dumpsys gfxinfo`，分别记录内存和卡顿帧。渲染定时器的目标间隔不能代替真机帧率。

## 发布前核对

有历史 APK 时，先在本机运行以下命令。脚本核对包名、证书、递增版本码、签名方案及诊断标记，默认排除 Android 调试证书。原机设置能否保留仍要实际覆盖安装验证。

```bash
python3 tests/check_upgrade.py old.apk candidate.apk
```


- [ ] 确认[更新日志](../CHANGELOG.md)中的版本、日期与本次改动相符。核对[素材与天气服务](distribution.md)的分发授权，保留来源及许可文本。
- [ ] 确认目标提交的 Android build 通过。从该提交的干净工作区按[正式签名步骤](#使用已有正式签名)构建，检查构建输出为 `signing mode: release`。不要从旧的输出目录批量选取附件。
- [ ] 对每个拟发布的 APK 分别运行下方命令，检查包名、版本码、SDK、签名和文件摘要。将签名证书指纹与独立保存的可信记录比对，检查 v2、v3 验签结果。
- [ ] 用最终 APK 在目标电视上完成[真机检查](#改动后如何验证)。已有正式版时，按[覆盖升级](installation.md#覆盖升级)验证旧版偏好保留。独立测试包的升级结果只适用于它自己的包名和签名。
- [ ] 从已验证的提交创建发布标签。在 [Releases](https://github.com/y4han/AuraTV/releases) 逐个列出文件名、包名、版本名、版本码、字节数、APK SHA-256、证书 SHA-256、升级条件和已知限制。只上传核对过的正式 APK，下载后复核文件摘要。

在仓库根目录执行，按实际 SDK 版本调整 `BT`。只在本机查看证书详情，公开记录只需证书指纹。

```bash
(
  set -euo pipefail
  BT="${ANDROID_HOME:-$PWD/toolchain/sdk}/build-tools/35.0.0"
  read -r -p "待发布 APK 路径 " APK
  test -f "$APK"
  "$BT/aapt2" dump badging "$APK" | sed -n '1p;/^minSdkVersion:/p;/^sdkVersion:/p;/^targetSdkVersion:/p'
  "$BT/zipalign" -c 4 "$APK"
  java -jar "$BT/lib/apksigner.jar" verify --min-sdk-version 26 --verbose --print-certs "$APK"
  wc -c < "$APK"
  sha256sum "$APK"
)
```
