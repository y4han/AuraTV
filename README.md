# Aura TV

**把电视首页留给你常用的应用。**

只要电视、盒子或投影仪运行 **Android 8.0 或更高版本**，并且能安装**第三方 APK**，就可以试用 Aura TV。

Aura TV 是一款轻量的 Android TV 桌面，安装包约 530 KiB。无广告、无推荐位，无需登录。

![Aura TV 首页，底部选中芒果 TV，左侧展示品牌大图，背景渐变为橙红色](docs/preview.jpg)

把直播、视频、投屏和本地播放器放在同一排，全家常用的应用一眼就能找到。「全部应用」会记住上次浏览的位置，也可以从「最近使用」直接打开应用。

切换应用时，左侧的大图和背后的极光一起变化。从芒果 TV 切到银河奇异果，屏幕上的橙红色就渐渐过渡到青绿色。

首页闲置时可以轮换预览，也可以停在选中的应用上。常用栏、按键音和开机动画都能在[设置](docs/installation.md#自定义首页)里调整。

**只有天气会联网。** 默认根据公网 IP 估算城市，也可以手动指定。关掉天气后，桌面可完全离线使用，时钟照常显示。[天气与隐私](docs/installation.md#天气与隐私)

## 安装与试用

| 使用方式 | 适用条件 |
| --- | --- |
| 先试用 | 装好 APK 就能像普通应用一样打开，保留原桌面，无需开启无障碍服务 |
| 按 HOME 回到 Aura TV | 系统允许[更换默认桌面](docs/installation.md#设为默认桌面)，且 HOME 键跟随该设置 |
| 开机自动进入 | 系统允许开机自启，并开启「开机自动进入」。该选项默认开启，保留原桌面也可能自动进入 |

目前可[从源码构建](docs/development.md#构建第一个-apk)试用。[APK 发布页](https://github.com/y4han/AuraTV/releases) 暂无正式安装包。

[适用设备与安装](docs/installation.md#哪些设备能用) · [恢复原桌面](docs/installation.md#恢复原桌面) · [更新日志](CHANGELOG.md) · [反馈问题](https://github.com/y4han/AuraTV/issues)

## 许可

代码以 **MIT** 许可发布，见 [LICENSE](LICENSE)。

| 资源 | 来源 |
| --- | --- |
| `assets/fonts/Quicksand-Bold.ttf` | SIL Open Font License 1.1，许可文本见同目录 `OFL.txt` |
| `res/raw/sfx_hs_*.ogg` | 取自海信电视固件，仅用于按键音兼容 |
| `res/drawable-nodpi/brand_*.jpg` | 应用图标与商标归各自权利人所有，此处仅作展示 |
