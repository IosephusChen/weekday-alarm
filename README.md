# 打工人闹钟 · Weekday Alarm

**按你的班表算上班日，只在上班日响。** 双休、单休、大小周、轮班，加上法定节假日和调休补班，设一次规则，之后每天自动算。

[![CI](https://github.com/IosephusChen/weekday-alarm/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/IosephusChen/weekday-alarm/actions/workflows/android.yml)

`Android 8.0+` · `约 2.3 MB` · `MITNC-1.1（source-available）`

**[下载最新版 APK](https://github.com/IosephusChen/weekday-alarm/releases/latest)** · **[使用说明](docs/打工人闹钟-使用说明.md)** · **[更新日志](docs/更新日志.md)**

<p align="center">
  <img src="docs/screenshots/1-home.jpg" width="240" alt="首页：今天上不上班、下次闹钟、本月班表">
  <img src="docs/screenshots/2-settings.jpg" width="240" alt="设置页：响铃、周休与节假日、提醒、更多">
  <img src="docs/screenshots/3-ringing.jpg" width="240" alt="响铃页：滑动停止、5 分钟后再响">
</p>

<p align="center"><sub>首页 · 设置 · 响铃</sub></p>

## 它是什么

适合双休、单休、大小周和轮班的人：把规则设一次，之后每天自己算该不该响、几点响。支持按 N 天一轮的自定义班次（1–62 天）；在班表里给每天填好时刻后，闹钟可选「跟随我的班表」，早班 7:30、晚班 19:30 共用一条闹钟。

**它只回答「那天几点起」**：请假、调班、加班是对未来的指令，不是考勤记录。没有账号、广告、统计，断网也能用。

## 下载与安装

**v1.27.17（2026-12-16）**：[下载最新版 APK](https://github.com/IosephusChen/weekday-alarm/releases/latest)

Android 8.0 及以上（API 26）。每个版本都有 tag 和 Release，APK 与反混淆用的 `mapping.txt` 一起放；历史版本见 [Releases](https://github.com/IosephusChen/weekday-alarm/releases)。第一次用，看 [使用说明](docs/打工人闹钟-使用说明.md)；每版改了什么，看 [更新日志](docs/更新日志.md)。

装好后请按 App 引导授予权限；**「自启动」必须开**，否则重启手机后闹钟不会自动恢复。其他权限和系统设置只影响响铃界面、通知等表现。

> 国产系统安装时可能提示「未查询到此应用的 ICP 备案信息」。点「继续安装」即可：本项目不上应用商店，也没做备案，提示不影响功能。

> **重要场合请另设一个备用闹钟。** 闹钟靠系统接口触发，能不能响还受厂商省电策略、后台限制和权限状态影响。

## 功能

- **排班**：双休 / 单休（周日休、周六休）/ 大小周；自定义或轮班可按 N 天一轮（1–62 天）逐日设置。轮班默认不跟节假日（春节照常上班），想要放假可自己打开。
- **节假日与标记**：内置法定节假日与调休数据，可在线增量更新；农历节日、二十四节气、基督教节日可分别开关。请假 / 调班 / 加班标记直接决定那天响不响；睡前提醒的通知上也能直接标说明天请假。
- **提醒与响铃**：睡前提醒 → 响铃前提醒 → 响铃 → 稍后提醒，四段可单独开关。铃声可全局设或每条单独指定，直接使用系统「闹钟」音量；支持渐响、震动。默认 10 分钟后自动停，也可选 1 / 3 / 5 分钟或「不限」；解锁时是小悬浮窗，锁屏 / 息屏全屏。
- **桌面小组件**：4×2 今天 / 下次闹钟、4×4 整月班表、4×3 极简月历；标签与日历页同一套规则。
- **备份与迁移**：闹钟（含铃声）、班表、请假加班标记可导出一个文件，换机一键恢复；更换手机 / 云备份时也会随系统迁移。
- **其它**：站内检查并下载新版本；深色模式。部分机型支持关机闹钟（需 Shizuku 或 adb 授权，小米 / 红米 MIUI、HyperOS 不支持）。

### 桌面小组件

不点开 App，也能看「今天上不上班」和「下次几点响」。

<p align="center">
  <img src="docs/screenshots/5-widget-home.jpg" width="235" alt="4×2 小组件：今天上不上班、下次闹钟、本周七天班休">
  <img src="docs/screenshots/4-widget-month.jpg" width="235" alt="本月班表小组件：4×4 带底部统计行、4×3 极简">
</p>

<p align="center"><sub>4×2 今天 / 下次闹钟 · 4×4 本月班表 · 4×3 极简</sub></p>

添加路径：长按桌面空白处 → 小部件 → 全部应用 → 最底下的「安卓小部件」→ 打工人闹钟。

## 权限说明

共 16 条。每条都写在 [AndroidManifest.xml](app/src/main/AndroidManifest.xml) 里，下面逐条说明用途：

<details>
<summary>展开权限表</summary>

| 权限 | 用途 |
| --- | --- |
| `POST_NOTIFICATIONS` | 响铃、提前提醒、睡前提醒的通知 |
| `POST_PROMOTED_NOTIFICATIONS` | Android 16+ 实时活动 / 小米超级岛（灵动岛）：把「响铃前提醒」提升成常驻卡片；普通权限，安装即授予，还要系统里开着「实时动态」 |
| `INTERNET` | 只读 GET：从 holiday-cn 拉节假日数据、从本仓库的 `version.json` 查版本；不带设备信息，不上传数据 |
| `MODIFY_AUDIO_SETTINGS` | 设置页音量条直接读写系统「闹钟」音量档位，不碰铃声、通话、媒体 |
| `VIBRATE` | 响铃震动 |
| `WAKE_LOCK` | 响铃期间保持 CPU 唤醒 |
| `RECEIVE_BOOT_COMPLETED` | 开机后恢复排程 |
| `FOREGROUND_SERVICE` | 响铃期间以前台服务保活 |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | 前台服务类型：播放铃声（Android 10+ 要求） |
| `USE_FULL_SCREEN_INTENT` | 锁屏时显示全屏响铃页 |
| `SYSTEM_ALERT_WINDOW` | 解锁响铃时显示小悬浮窗；MIUI 还需「后台弹出界面」权限 |
| `SCHEDULE_EXACT_ALARM` | 精确闹钟（Android 12–13） |
| `USE_EXACT_ALARM` | 精确闹钟（Android 13+，安装时授予） |
| `REQUEST_INSTALL_PACKAGES` | 站内更新时拉起系统安装器；装前核对包名、版本号和签名，每次都要手动确认 |
| `org.codeaurora.permission.POWER_OFF_ALARM` | 把下一次响铃交给支持机型的系统关机闹钟组件；需用 Shizuku 或 adb 授权一次，ROOT 方式尚未真机验证；小米 / 红米 MIUI、HyperOS 不支持 |
| `moe.shizuku.manager.permission.API_V23` | 只用 Shizuku 给上面那条关机闹钟权限授权；不装 Shizuku 就不会用到 |

</details>

## 隐私与数据

**不收集任何个人信息**：没有账号、统计 SDK、广告或设备指纹。

联网只有两类只读请求：从 [holiday-cn](https://github.com/NateScarlet/holiday-cn) 拉节假日数据，从本仓库根目录的 `version.json` 查版本号。两者各有一个 jsDelivr CDN 主源和一个 raw 备源，失败自动切换；请求只带版本号 UA，不带设备信息、位置或使用记录。检查更新 7 天一次，查到新版也不弹窗。

闹钟、班表、请假加班记录和设置只存在这台手机上，不上传、不同步。卸载或清数据就没了，换机前先用「导出配置」存一份。

## 关于与反馈

作者：[IosephusChen](https://github.com/IosephusChen)（追寻的风）。这是解决自己需求的工具，源码公开给有同样问题的人。界面只做中文：大小周、调休是中文职场里的概念；也暂不上应用商店。功能用 AI 辅助开发，改动靠自动化测试兜底。

- **反馈**：欢迎提 issue。报 bug 请用模板，写清手机型号、系统版本、闹钟怎么设，以及实际和预期；有崩溃可导出崩溃日志。一个人维护，通常一两周内回；没响、关不掉、丢数据会优先看。
- **PR**：欢迎，但请说清在什么设备上验过、带上测试、一次只改一件事。重构、引入依赖、大范围格式化、账号或云同步暂不接受。
- **不做的**：考勤 / 工时统计，国际化，应用商店上架。

## 开发

环境：**JDK 17–25**（项目用 25）、**Android SDK 37**（`compileSdk 37` + minor 2，build-tools `37.0.0`）。Gradle 9.9.3 由 wrapper 自动取，AGP 9.5.3 由 Gradle 从 Maven 拉取。

```bash
./gradlew testDebugUnitTest   # 单元测试（Robolectric + JUnit）
./gradlew lint
./gradlew assembleRelease     # release 已开 R8 + 资源压缩
```

release 包经过 R8 混淆，线上崩溃栈用 `app/build/outputs/mapping/release/mapping.txt` 反混淆。签名密钥和口令不在仓库里：有 gitignore 的 `keystore.properties` 就用它，否则回落到 `~/.android/debug.keystore`；都没有则产出未签名的 release 包。

国内网络慢可在 `~/.gradle/init.gradle` 里配 Maven 镜像（不用改本仓库）；wrapper 的 `distributionUrl` 指向腾讯镜像，境外可换回 `https://services.gradle.org/distributions/`。仓库结构、脚本和协作规矩见 [AGENTS.md](AGENTS.md) 与 [docs/README.md](docs/README.md)。

## English

**Weekday Alarm** is an Android alarm clock that knows your work schedule. It handles 5-day, 6-day and alternating 5/6-day weeks, custom rotations up to 62 days, Chinese public holidays and make-up workdays, and per-day leave / shift-swap / overtime marks — then rings on the days you work. Bedtime reminder, pre-alarm notice, alarm, snooze, three widgets and local backup / restore are included. No account, no ads, no analytics; all data stays on device. Chinese UI only. Android 8.0+, MITNC-1.1 (MIT + No Capture, source-available, not OSI-approved). Built with AI assistance.

## 许可

[**MITNC-1.1（MIT + No Capture）**](LICENSE) —— 对未被排除的个人和机构，可自由使用、修改、分发、商用（NC 是 No Capture，不是「非商业」）；须保留版权声明、整份许可（含第 1、2 节）、SPDX 标识和作者要求的署名 / 权利管理信息。用公开作品训练通用 AI 模型的公司，若一边对公众限制科研、一边让内部模型不受限，或把前沿能力只开放给少数受邀对象而不给公众同等条件，即属排除对象；其相关人员（为代表它行事时）与相关服务同样排除。停止该行为并连续 30 天可公开验证后，权利自动恢复。所有文本与数据挖掘权利明示保留。

这是 **source-available** 许可，不是 OSI 认可的开源协议。已发布的旧版本仍按原来的 MIT 许可授权，不能撤回；MITNC-1.0 期间的副本仍按 1.0（其文本已冻结）；自 MITNC-1.1 起按 1.1 发布。
