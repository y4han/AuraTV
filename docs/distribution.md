# 素材与天气服务

[首页](../README.md) · [天气与隐私](installation.md#天气与隐私) · [发布前核对](development.md#发布前核对)

## 随包素材

| 内容 | 仓库中的依据 | 发布前需要核实 |
| --- | --- | --- |
| 八张应用大图 | [原文件](../app/res/drawable-nodpi)及[原标注](../README.md#许可)，对应哔哩哔哩、红果、虎牙、爱奇艺、芒果、腾讯视频、优酷、央视频 | 仓库没有附带覆盖这些图像和商标的再分发授权。逐张核实来源、授权主体、可发布的渠道及范围 |
| 三段海信按键音 | [原文件](../app/res/raw)，仓库标注来源为海信电视固件 | 核实随独立 APK 分发音效的许可范围，保留证明 |
| Quicksand Bold | [字体许可](../app/assets/fonts/OFL.txt)，SIL OFL 1.1，保留原字体和许可文本 | 构建时检查两份文件随 APK 一起保留 |
| Aura TV 横幅 | [电视入口](../app/res/drawable-xhdpi/tv_banner.png)，项目电视图形与 Quicksand 字样 | 独立于应用预览大图 |

代码采用 MIT 许可。发布记录要分别列明上述资源的依据，授权材料中的联系人、邮件地址和合同不放进公开仓库。

## 天气服务

- 天气来自 [Open-Meteo](https://open-meteo.com/)，显示时对温度取整并将天气代码转换为本地图标。数据依据 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)，免费接口有非商业用途及调用量限制，见[使用条款](https://open-meteo.com/en/terms)。
- 地名数据来自 [© OpenStreetMap contributors](https://www.openstreetmap.org/copyright)（ODbL）和 Open-Meteo 的 [GeoNames 地名数据](https://open-meteo.com/en/docs/geocoding-api)。应用会组合行政区名称以缩短显示。
- 自动定位使用 [ipwho.is](https://ipwhois.io/documentation)，位置缓存通常为 24 小时。上线前复核服务商的[方案及限制](https://ipwhois.io/terms)。
- [Nominatim 公共服务政策](https://operations.osmfoundation.org/policies/nominatim/)规定每个应用所有用户合计最多每秒一次，要求标识应用、注明来源、缓存并能切换服务。现有客户端对单进程请求限速、复用已保存城市坐标，未做输入联想。单机限速无法约束全部用户。公开分发前需确认服务容量与切换方案，或改用符合分发规模的地名服务。
