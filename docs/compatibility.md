# Android 兼容性评估

[构建指南](development.md) · [安装条件](installation.md#哪些设备能用)

常规构建保持 minSdk 26、targetSdk 28。现阶段优先保持已安装版本的应用列表、开机行为和界面布局。能编译更高目标版本的安装包，只能说明构建链路兼容。

| 平台 | 影响 | 本次处理 |
| --- | --- | --- |
| Android 8.0 | 目标电视的基础系统 | 用 API 26 的 android.jar 单独编译全部 Java 源码。实际显示与性能由电视验收 |
| Android 10 及以上 | [后台启动 Activity](https://developer.android.com/guide/components/activities/background-starts) 可能受限。收到开机广播不代表能显示桌面 | 允许关闭自动进入，限制重试次数，不申请悬浮窗权限 |
| Android 11 及以上 | [应用可见性过滤](https://developer.android.com/training/package-visibility) 会影响目标版本达到 30 后的查询 | 在实验清单中声明普通和电视两种可启动入口的 queries，避免申请所有包的可见性。需要核对厂商专用入口 |
| Android 12 及以上 | [带过滤器的组件](https://developer.android.com/about/versions/12/behavior-changes-12) 需要显式声明 exported | 现有 Activity、Receiver 和 Service 都已声明。服务仍受 BIND_ACCESSIBILITY_SERVICE 保护 |
| Android 14 及以上 | [动态广播接收器](https://developer.android.com/about/versions/14/behavior-changes-14) 的导出约束 | 当前只监听系统发出的应用安装、卸载、更换和变更事件。扩充到非系统事件时需要重新审查 |
| Android 15 及以上 | [目标 35 的界面行为](https://developer.android.com/about/versions/15/behavior-changes-15) 发生变化 | 检查全屏边界、系统栏遮挡、软键盘和设置面板。仍需在新版系统上实际比较 |

运行 `bash tests/target35.sh` 可在临时目录复核实验包，使用与正式版分离的包名和一次性签名，执行后清理。升级目标版本前，对比两版的可见应用、HOME、开机、全局音效、设置焦点与数据保留。任何安装冲突均先保留原安装。
