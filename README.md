# 打工人闹钟 · Weekday Alarm

*A shift-aware alarm clock for Android — rings only on the days you actually work. [English](#english)*

**按你的班表算上班日，只在上班日响。**

![CI](https://github.com/IosephusChen/weekday-alarm/actions/workflows/android.yml/badge.svg?branch=main)

`Android 8.0+` · `MITNC-1.0` · 约 2.3 MB · 全部数据留在本机

**[下载最新版 APK](https://github.com/IosephusChen/weekday-alarm/releases/latest)** · **[使用说明](docs/打工人闹钟-使用说明.md)** · **[更新日志](docs/更新日志.md)**

---

## 它解决什么问题

手机自带的闹钟只能按「星期几」重复。可我的休息日不跟着星期走——这周双休、下周单休，
再加上每年国务院临时发的调休补班，一个都不能漏。

大小周最容易算错：这周的周六要上班，下周的周六就休息。按星期几设，单休那周漏响，
双休那周白响。我因为这个迟到过好几次。

手动改闹钟还有个问题：改的时候记得，过两个月就忘了当初为什么这么设。所以我做了这个：
**把排班规则设一次，之后的每一天它自己算。** 节假日和补班自动跟上，请假、加班标一下，
那天就不响。

它不收费、没有广告、没有账号，断网也照响——我只是需要一个不会算错的闹钟。

## 截图

<p align="center">
  <img src="docs/screenshots/1-home.jpg" width="235" alt="首页：今天上不上班、下次闹钟、本月班表">
  <img src="docs/screenshots/2-settings.jpg" width="235" alt="设置页：响铃 / 周休与节假日 / 提醒 / 更多">
  <img src="docs/screenshots/3-ringing.jpg" width="235" alt="响铃页：滑动停止、5 分钟后再响">
</p>

<p align="center"><sub>首页 · 设置 · 响铃</sub></p>

不点开 App，桌面上就能看见「今天上不上班」和「下次几点响」。

<p align="center">
  <img src="docs/screenshots/5-widget-home.jpg" width="235" alt="桌面 4×2 小组件：今天上不上班、下次闹钟、本周七天班休">
  <img src="docs/screenshots/4-widget-month.jpg" width="235" alt="本月班表小组件：4×4 带底部统计行、4×3 极简">
</p>

<p align="center"><sub>4×2 今天 / 下次闹钟 · 4×4 本月班表 · 4×3 极简</sub></p>

- **4×2**：今天上不上班、下次几点响、本周七天是班还是休，都在上面
- **4×4 / 4×3**：整月班休格子，农历节日、二十四节气、调休补班都按日历页同一套规则标；4×3 去掉底部统计行，更省桌面高度
- 每格的标签和日历页优先级完全一致（班 / 休 / 假 / 补 / 节气 / 节日），不会同一个格子出现两种说法
- 添加路径：长按桌面空白处 → 小部件 → 全部应用 → 最底下的「安卓小部件」→ 打工人闹钟

## 功能

- **周休制度推算**：双休 / 单休（周日休、周六休）/ 大小周，设一次就不用管
- **自定义 / 轮班**：按 N 天一轮排（1~62 天），逐天标「上哪个班 / 休息」，填一个起始日就能推下去；
  轮班默认不跟节假日（医院、工厂春节照上班），想要放假可自己打开
- **按班表换时间**：班表里给每天填过时刻的，闹钟选「跟随我的班表」就连时间一起跟——
  早班 7:30、晚班 19:30，一条闹钟跟着走，不必按班型建两条
- **节假日与调休**：内置 2007–2027 年法定节假日数据，可在线增量更新
- **日历标记**：农历节日、二十四节气、基督教节日可开关；请假 / 加班手动标，标了当天不响
- **提醒链路**：睡前提醒（明天要不要早起）→ 响铃前提前提醒 → 响铃 → 稍后提醒，四段都能单独开关；
  睡前那条通知上就能直接标明天请假
- **响铃**：铃声可全局设，也可每条单独指定；音量直接用系统「闹钟」那一档；支持渐响与震动。
  解锁时是小悬浮窗，锁屏 / 息屏直接全屏
- **响铃时长**：默认 10 分钟后自动停，也可设 1 / 3 / 5 分钟，或选「不限」一直响到手动停
- **桌面小组件**：4×2 / 4×4 / 4×3（见上）
- **备份**：闹钟（含各自的铃声）、排班、请假加班标记，导出一个文件，换机一键恢复
- **站内更新**：首页提示新版本，点一下就在应用内下载安装，不用跳浏览器（v1.24.0）
- **关机闹钟**：设置在响铃 → 关机闹钟，开着时关机到点也能由系统把手机叫醒（v1.26.0，看机型；**小米 MIUI / HyperOS 不可用**，v1.27.16 起会直接标注）
- **换机迁移**：闹钟、班表、请假加班随系统换机 / 云备份一起走，也可以导出配置文件手动搬（v1.27.0 起）
- 深色模式、无账号、无广告、无统计

## 下载与安装

**v1.27.17（2026-12-16）**：[下载 APK](https://github.com/IosephusChen/weekday-alarm/releases/latest) · 最新版

每个版本都建了 tag 与 Release，APK 与 `mapping.txt`（崩溃栈反混淆用）一起放，历史版本都在
[Releases](https://github.com/IosephusChen/weekday-alarm/releases) 里。
支持 Android 8.0 及以上（API 26），安装包约 2.3 MB。

第一次用？[使用说明](docs/打工人闹钟-使用说明.md) 里有安装、逐步设置与常见问题。
每版改了什么、为什么改，见 [更新日志](docs/更新日志.md)。

### 安装时可能看到这个弹窗

<p align="center">
  <img src="docs/screenshots/install-icp-warning.jpg" width="240" alt="系统提示未查询到 ICP 备案信息">
</p>

**点「继续安装」就行**，功能不受影响。

2023 年起，国产系统（小米 / 华为 / OPPO / vivo）在安装**非应用商店来源**的 APK 时会去查
App 备案库，查不到就弹这个提示——系统提示原文里就写着「可能为境外应用、**单机应用**或未履行备案手续」。
原生 Android 不会弹。本项目单人维护、不收费、不上架，没有做备案；装完照常用。

## 权限说明（15 条）

| 权限 | 用途 |
| --- | --- |
| `POST_NOTIFICATIONS` | 响铃通知、提前提醒、睡前提醒 |
| `INTERNET` | 只有两处，都是只读 GET：节假日数据（holiday-cn 仓库）、版本号（本仓库根的 `version.json`）。不带设备信息，不上传任何数据 |
| `MODIFY_AUDIO_SETTINGS` | 设置页的音量条直接读写系统「闹钟」音量档位（v0.91.0 起）。只改这一路，不碰铃声、通话、媒体 |
| `VIBRATE` | 响铃震动 |
| `WAKE_LOCK` | 响铃期间保持 CPU 唤醒，息屏也能响完 |
| `RECEIVE_BOOT_COMPLETED` | 开机后恢复排程 |
| `FOREGROUND_SERVICE` | 响铃期间以前台服务保活 |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | 前台服务类型：播放铃声（Android 10+ 要求声明） |
| `USE_FULL_SCREEN_INTENT` | 锁屏时直接弹出全屏响铃页 |
| `SYSTEM_ALERT_WINDOW` | 解锁使用时弹出响铃小悬浮窗；MIUI 还需「后台弹出界面」权限配合 |
| `SCHEDULE_EXACT_ALARM` | 精确闹钟（Android 12–13） |
| `USE_EXACT_ALARM` | 精确闹钟（Android 13+，闹钟类应用安装时授予） |
| `REQUEST_INSTALL_PACKAGES` | 站内更新时拉起系统安装器（v1.24.0）。只用来装本应用自己的新版本，装前核对包名、版本号与签名；每次安装都要你亲手点确认，不会静默安装 |
| `moe.shizuku.manager.permission.API_V23` | Shizuku 的授权（v1.27.7）。只在装了 Shizuku 时用得上：借它的 shell 身份授予下面那条关机闹钟权限。不装 Shizuku 就走 adb 命令，这条权限不起作用 |
| `org.codeaurora.permission.POWER_OFF_ALARM` | 关机闹钟（v1.26.0）。把「下一次响铃」交给系统的关机闹钟组件，由它写进 RTC，关机后也能把手机叫醒。只在带这个组件的机型上出现，其余机型系统会忽略它。**这条权限在系统里没有权限分组，不会弹授权框**（v1.27.7）：需在设置 → 响铃 → 关机闹钟里用 Shizuku 或 adb 命令授权一次。ROOT 那条代码已写但**没有真机验证过**。**小米 / 红米的 MIUI、HyperOS 已不接收第三方关机闹钟**（2026-12-16 实测；v1.27.16 起页面标「系统不支持」）；LineageOS / AOSP 派生 ROM 与不少骁龙原厂 ROM 仍可用 |

## 隐私与免责

**闹钟靠系统接口触发，能不能响还看系统的后台限制、厂商省电设置和权限状态。**
重要场合（考试、航班、面试、就医）请另设一个备用闹钟。

不收集任何个人信息：没有账号、没有统计 SDK、没有广告、没有设备指纹。

只有两个网络请求，都是只读的：

- 从 [holiday-cn](https://github.com/NateScarlet/holiday-cn) 拉节假日数据
- 从本仓库根的 `version.json` 拉版本号，「关于」页用它判断有没有新版

两者各有一个 CDN 主源（jsDelivr）与一个 raw 备源，同一份数据、失败时自动换一个。
都只带一个版本号作 UA 标识，不携带设备信息、位置或使用记录。检查更新 7 天一次，
失败就隔天再试，查到新版也不弹窗。

闹钟、班表、请假加班记录和设置都只存在这台手机上，不上传也不同步。
卸载或清数据就没了，换机前先用「导出配置」存一份。

## 关于

作者：**追寻的风**（[IosephusChen](https://github.com/IosephusChen)）

我不是程序员，没学过编程语言。这个 App 是我用 AI 辅助一行行做出来的：**878 次提交、
98 个 Java 文件、约 2.74 万行主源码、约 1400 条自动化测试**。工具是
[WorkBuddy](https://www.workbuddy.cn) 和 [Trae](https://www.trae.ai)，主力模型 DeepSeek-V4.1 Flash。

写在这里是因为它会改变你怎么读这个仓库：`docs/` 里那些逐条记着「为什么这么改」的日志、
`AGENTS.md` 里「动代码前先拿许可」这类规矩，都是一个看不懂代码的人为了管住 AI 而立的。

正因为看不懂代码，每改一处都得先让测试跑一遍，红了就退回去重来——这些测试是我唯一能确认
「没改坏」的办法。**约 1400 条测试、0 失败**，就是每次改动的底线。

源码公开，所以上面的每个数字你都能自己核：代码可以读，测试可以跑，网络请求只有两处
（节假日数据、版本号），都在源码里写着。

我不承诺它没有 bug，也不承诺每个都能修好——手上只有一台小米手机，很多问题出在别人
机器上；代码也只能靠 AI 帮我看。但每一条反馈我都会认真看：能修的修，修不了的说清为什么。

我自己每天用它起床，不会放着不管。

## 项目状态

**定位**：解决自己需求的工具，顺手把源码公开给有同样问题的人。不做国际化（大小周、调休是
中文职场的概念），不上应用商店（一个人维护，付不起备案和每次过审的注意力）。

**关于 PR**：issue 欢迎，PR 也欢迎，但有三个前提——说清你在什么设备上验过、带上测试、
一次只改一件事。重构、引入依赖、大范围格式化、加账号或云同步，这几类不用提。

我不会逐行看代码——看不懂。我看的是「你有没有验过」和「CI 绿不绿」。

**回应节奏**：一个人维护，issue 不定期看，通常一两周内会回。闹钟没响、响了关不掉、
数据丢了这类会优先看；功能建议可能很久才回，或者直接说做不了——不是没看见。

提 bug 请走模板，写清手机型号、系统版本，以及这条闹钟是怎么设的。我只有一台小米手机，
拿不到你的设备，信息不全的话我判断不了。

开发日志和版本记录在 [`docs/`](docs/)，写给下一个接手的人，也包括未来的自己。

## 仓库结构

```
weekday-alarm/
├── app/                     # 唯一模块。98 个类全在 io.github.iosephuschen.weekdayalarm 一个包里
│   └── src/test/java/…      # 163 个 Robolectric 测试类，与主代码同包
├── docs/                    # 文档（19 份 + 索引），入口 docs/README.md
├── tools/                   # 26 个脚本，统一用 ./wda <命令> 调（＝bash tools/wda）
├── .githooks/pre-commit     # 20 KB 文件闸门：单文件超限拒绝提交
├── .github/workflows/       # CI：单测 + lint + 文档版本一致性
├── AGENTS.md                # 给 AI 助手的硬规矩（每个会话必读）
├── PLAN.md                  # 交接条 + 未归档方案 + 越界表
├── version.json             # 更新检查的数据源（release.sh 生成）
└── gradlew / build.gradle / settings.gradle / gradle.properties
```

- `local.properties`、`keystore.properties` 是本机文件（已 gitignore）：前者写 SDK 路径，后者写签名口令，**别提交**。
- 找文档看 [`docs/README.md`](docs/README.md)；找规矩看 `AGENTS.md`；看「现在做到哪」看 `PLAN.md` 的交接条。

## 自己构建

环境：**JDK 17–25**（项目用 25）、**Android SDK 37**（`compileSdk 37` + minor 2，build-tools `37.0.0`）。
Gradle 9.9.3 由 wrapper 自动取，AGP 9.5.3 由 Gradle 从 Maven 拉，不用单独装。

```bash
# 单元测试（约 1400 条，Robolectric + JUnit）
./gradlew testDebugUnitTest

# lint
./gradlew lint

# 出包（release 已开 R8 + 资源压缩）
./gradlew assembleRelease
```

> **国内网络**：依赖来自 `google()` / `mavenCentral()`，直连通常很慢。在 `~/.gradle/init.gradle`
> 里把镜像加在所有仓库之前即可（不需要改本仓库的任何文件），例如：
>
> ```groovy
> allprojects {
>   buildscript {
>     repositories {
>       maven { url 'https://mirrors.tencent.com/nexus/repository/maven-public/' }
>     }
>   }
> }
> ```
>
> 仓库的 `build.gradle` 不写任何 Maven 镜像：一是我的机器上已有全局配置，二是写死镜像会让境外构建
> 多一跳不必要的重试。但 `gradle/wrapper/gradle-wrapper.properties` 里的 `distributionUrl` 指向
> 腾讯镜像——那是首构建要下的 130MB 分发包，国内等不起。境外环境换回
> `https://services.gradle.org/distributions/` 即可，本仓库的 CI 就是每次这么做。

release 包经过 R8 混淆：线上崩溃栈要用 `app/build/outputs/mapping/release/mapping.txt`
反混淆（`retrace`）。规则只保四样兜底（源文件名与行号、自定义 View 构造器、枚举、
Parcelable CREATOR），见 `proguard-rules.pro`。

**签名**：正式版用 RSA 4096 的自签证书（`weekdayalarm-release.jks`，有效期到 2054 年）。
密钥与口令都不在仓库里：

- 仓库根有 `keystore.properties`（已 gitignore）→ 用里面的正式签名；
- 没有这个文件 → 回落 `~/.android/debug.keystore`，照样能构建、能跑测试；
- 两者都没有 → 产出未签名的 release 包，debug 包走 AGP 默认签名。

想自己签：在仓库根建一份 `keystore.properties`，写 `storeFile` / `storePassword` /
`keyAlias` / `keyPassword` 四项即可，不用改 `build.gradle`。
**仓库里没有任何密钥文件。**

## English

**Weekday Alarm** is an Android alarm clock that knows your work schedule.

Most alarm apps treat "weekday" as Monday–Friday. If you work 6-day weeks, alternate between
5- and 6-day weeks (大小周), or have to show up on a Chinese make-up workday (调休), a plain
weekly alarm gets the wrong answer on every 调休 workday — and on every other Saturday if you
alternate weeks.

This app computes actual workdays from three inputs:

- your schedule pattern (5-day / 6-day / alternating 5–6, or a custom N-day rotation up to 62 days)
- Chinese public holidays and make-up workdays (fetched online, bundled fallback for 2007–2027)
- your own leave / overtime marks

…and only rings on days you actually work. Bedtime reminder → pre-alarm notice → alarm →
snooze, each configurable. Three home-screen widgets (next alarm, full month, compact month).

**Facts**: single-module Java, 96 source files / ~28.6k lines, ~1,400 unit tests. Runtime deps are
only AndroidX / Material plus Shizuku API (MIT, for granting the power-off alarm permission via
shell). No account, no ads, no analytics, all data stays on device, MITNC-1.0 licensed.
Android 8.0+ (API 26), ~2.3 MB.

The only network calls are holiday data and one static version file for the update check — each
with a jsDelivr CDN primary and a raw.githubusercontent fallback.

Built with AI assistance — [WorkBuddy](https://www.workbuddy.cn) and [Trae](https://www.trae.ai),
driving DeepSeek-V4.1 Flash. The author doesn't read Java, so the test suite is how every change
gets checked.

**Interface is Chinese only** — deliberately. The concepts it models (大小周, 调休补班) don't
translate cleanly into English, and a half-translated UI reads worse than an honest one.

```bash
./gradlew assembleRelease      # JDK 25, Android SDK 37
./gradlew testDebugUnitTest    # ~1,400 unit tests
```

## License

[MITNC-1.0（MIT + NO CLAUDE）](LICENSE) —— 除 Anthropic, PBC 及其关联方等排除对象外，可自由使用、修改、分发、商用；须保留版权声明、许可声明和排除条款。

这是 **source-available** 许可（不是 OSI 认可的开源协议）。已发布的旧版本仍按其原来的 MIT 许可授权，不能撤回；从本提交起按 MITNC-1.0 发布。
