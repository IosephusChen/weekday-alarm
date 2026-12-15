# 当前方案

> 状态：**已出包 · 批准已作废**
> 出包：2026-12-16 02:04（再出包须重写方案并重新确认）
> 目标版本：344（patch）
> 批准：2026-12-16「那就留着吧，文案里写清楚」；同日「关机闹钟需要间隔 10 分钟以上，这个文案也要写上去」
> 方案提出：2026-12-16（用户选「4：诚实标注 + 引导系统时钟 / 定时开机」）

## 本轮方案 · v1.27.16（HyperOS 上的关机闹钟：标注不可用 + 引导系统时钟）

**背景（2026-12-16 真机 + 外部证据）**：Redmi Note 12 Turbo / HyperOS 3.0 上三轮实测（设闹钟 →
开关开着 → 彻底关机 → 到点）都不响：bootreason 是 `shutdown,userrequested`（手动开机），
手机没被唤醒。日志证明 App 四层全对（`POWER_OFF_ALARM`=granted、开关开、vendor 收到
`SET_ALARM`、AIDL 没服务后回退 HIDL 并调到 `setAlarm`）。外部同样结论：BlackyHawky/Clock #88
的 Redmi Note 12 用户也失败，维护者说小米已弃用 Qualcomm PowerOffAlarm、只有 custom ROM 能用。
系统时钟走 MIUI 私有 `miui.security.SecurityManager.setWakeUpTime`，要
`com.miui.permission.MANAGE_BOOT_TIME`（signature|privileged，`com.miui.rom` 声明）——
shell 调服务和 `pm grant` 都被拒；每次开机系统还会给 vendor 发 `SET_ALARM(time=0)` 清空。
**用户选 4：诚实标注 + 引导到系统时钟的「关机闹钟」/「定时开机」。**

**做什么**：
1. `PowerOffAlarm` 加只读判断 `romBlocksThirdParty()`：`Build.VERSION.INCREMENTAL` 以 `OS` 开头
   （这台 = `OS3.0.5.0.VMRCNXM`，HyperOS）→ 视为系统不接收第三方关机闹钟；拆分纯函数便于测试。
2. 关机闹钟页（`LabActivity` + `activity_lab.xml` + `strings.xml`）：命中时页顶加提示「这台手机的
   系统（MIUI / HyperOS）不接收第三方应用的关机闹钟，开了也不会在关机时响。要关机后响铃，
   请用系统「时钟」App 的「关机闹钟」——它的说明要求关机时间距响铃时间不少于 10 分钟；
   或先用系统「定时开机」把手机叫醒。」；「关机后也响」
   开关置灰不可点；「已请求系统」行写「不适用」；设置页那一行状态写「系统不支持」且不可点。
   未命中机型原样不动。
3. 文案去误导（全机型）：`lab_row_armed`「已交给系统」→「已请求系统」（它只表示发出了请求）；
   `lab_tip` 末尾补一句「关机时间距响铃时间建议不少于 10 分钟（系统时钟的说明）」。
4. 文档：`docs/方案存档.md` 记这次诊断（三轮实测、日志、反编译、外链）；`docs/验机清单.md`
   的关机 4 条改判「机型限制 · HyperOS 3.0 第三方关机闹钟不可用」并加 v1.27.16 节；
   `docs/打工人闹钟-使用说明.md:190`、`README.md` 权限表加同名结论；`docs/项目状态.md` 同步；
   升 344 / 1.27.16（六处版本 + `changelog`）。
5. 测试：`PowerOffAlarm` 判定纯函数用例（`OS3.0.5.0.VMRCNXM` → 命中；`eng.xxx` / `V14...` → 不命中）；
   `LabActivity` / `SettingsPowerOffTest` 命中时提示出现、开关不可点、行写「不适用」、文案含「10 分钟」；
   反向验证：判定恒 false → 新用例红。

**不做什么**：不改 `PowerOffAlarm.sync` / 广播 / 授权 / `Prefs`，不删关机闹钟入口；不代用户改系统
时钟的闹钟或「定时开机」设置、不发 `AlarmClock.ACTION_SET_ALARM`；不碰 root / 刷机方案；
不动其他待验项与 `docs/历史-版本记录.md`。

**验收**：全量单测 0 失败、lint 0 errors、`tools/check_version.py` 绿；装 1.27.16 看关机闹钟页
提示出现、开关灰、状态「不适用」。

## 交接条（换会话先读这几行，其余不用）

- **做到哪**：**v1.27.16 / 344 已出包**（2026-12-16，`apk/打工人闹钟-v1.27.16.apk`，2,403,988 字节 / MD5 `3998a20b41779dc48e43ef6ff5deb263`，**尚未挂 Release**）。内容是 HyperOS 上把关机闹钟标成「系统不支持」并引导系统时钟（`docs/验机清单.md` v1.27.16 节）；**v1.27.15 / 343 已发布**（2026-12-12，Release #479261338，tag `v1.27.15`；asset `weekday-alarm-1.27.15.apk` 2,402,941 字节 / sha256 `74950f28…ee80`，匿名下载 MD5 `a105898c…` 与本地一致；`version.json` 已到 343）。内容是音量刻度统一，判据见 `docs/验机清单.md` v1.27.15 节。**v1.27.14 / 342 已发布**（2026-12-12，Release #478783407，tag `v1.27.14`；asset `weekday-alarm-1.27.14.apk` 2,403,049 字节 / sha256 `8d9b2573…7113d`，匿名下载 MD5 `70dcd2f1…` 与本地一致；`version.json` 已到 342）。内容是 12-12 的两笔清理（三处去重 + 更新日志数据外置），无行为变化。**v1.27.13 / 341 已发布**（2026-12-09，Release #474663974，2,410,037 字节 / MD5 `4b77eabc3d2528572f8612413d886e58`；asset sha256 与本地一致，`releases/latest` 已是本版）。六项修复：① 通知权限冷启动重弹；② 英文班次名腰斩；③ 长班次名撑破首页大字；④ 「跳过法定节假日」对多数模式失效；⑤ 睡前「先设时刻再关掉」丢时刻；⑥ 「导出配置」漏 `power_off_enabled` / `bedtime_last_minutes`。**2026-12-09 两轮真机**：日期两项（「这次不响」次日仍响、跨零点夜班次日 06:00 仍响）、覆盖安装重排（开自启动后过）、以及六项修复的复核与迁移往返回复验，全部验过；全量 **1390 条 / 0 失败 / 3 跳过**。判据在 `docs/验机清单.md`（v1.23.38 / v1.27.13 节），发布信息与两轮细节在 `docs/方案存档.md`「2026-12-09 真机两轮」。
- **2026-12-10 迁移与整理（不占版本、未出包）**：仓库从 NAS 迁到 WSL2（`~/weekday-alarm`，工具链 `~/toolchain`）；随后三笔整理——迁移后路径修正、工作区清理（`PLAN.md` 20.2→14.7 KB）、文档索引搬到 `docs/README.md`。**没动 App 代码、没升版本**，明细在 `docs/方案存档.md`「2026-12-10 迁到 WSL2 + 三次整理」。
- **✅ 工作目录权限异常（2026-12-05 → 2026-12-09 已修，成因已查清）**：用户开共享时 fnOS 重写 trimacl，缺 Harness 的 uid 971，根目录与 `apk/ keys/ env/ patches/ verify/` 被挡（`ls .` 报 `could not open directory '.'`、Gradle 报不含 build）。`chmod`/`chown`/`setfacl` 都无效，只能 `fnos-cli file acl set`（整体替换，必须带上原条目）；复发判据一句：`ls .` 报 `Permission denied`。完整命令、两个坑、与「文件 mode 000」那条的区别在 `docs/方案存档.md`「工作目录 trimacl 故障」。

- **开工**：**先跑 `bash tools/handoff.sh`**（＝`tools/wda status`）——HEAD、远端差、版本、凭据与密钥、清单进度、本交接条、上次测试一次看全；子命令见 `bash tools/wda help`。**本机已就绪**（2026-12-10 迁到游戏本 WSL2 Ubuntu 26.04）：仓库 `~/weekday-alarm`、工具链 `~/toolchain`（JDK 25 / SDK / Gradle 缓存）、`~/keys`、`~/.github_token`；`adb` 在 `~/toolchain/android-sdk/platform-tools/adb`（不在 PATH）。`LANG` 由 `tools/wda-env.sh` 设。换机器照 `docs/恢复说明.md` 第十一节（含迁移结果）。旧 NAS 仓库是回滚点，trimacl/safe.directory 那套只在旧机适用。
- **下一步**（**待办只认这一行**）：**v1.27.16 已出包（未发布）——装上看 `docs/验机清单.md` v1.27.16 节两条（提示/开关灰/不适用），并定要不要发布**。关机闹钟诊断已完成（2026-12-16）：Redmi Note 12 Turbo / HyperOS 3.0 上第三方关机闹钟不可用；外网同结论（BlackyHawky/Clock #88）、反编译显示系统时钟走 MIUI 私有 `setWakeUpTime`（要 `MANAGE_BOOT_TIME` 签名权限）——证据与链接在 `docs/方案存档.md`「关机闹钟在 HyperOS 上不可用」，旧关机 4 条在 `docs/验机清单.md` 已改判机型限制。其余未勾以 `docs/验机清单.md` 为准：云备份 1、签名不符 1、ROOT 2、v1.27.14 / v1.27.15 两节补测 5。
  **真机设备状态**：备用机 Redmi Note 12 Turbo（HyperOS 3.0 / Android 15）装 **v1.27.15 / 343 正式包**（v1.27.16 出好待装）；班表双休、闹钟 01:50 每天、通知/精确闹钟/自启动已开、关机闹钟已授权且开关开（**该机 HyperOS 不接收第三方关机闹钟**）；无线 adb 重开机后要重新 `adb pair` 或等 mDNS 发现（**锁屏会断无线调试**）。
- **验收**：真机项按版本集中在 `docs/验机清单.md` 及其三份专项文件（每组写「看到什么算过 / 没过」），用户明确「最后统一处理」，不催。
- **欠账**：无。三笔已结清（GitHub 工单、安全接口读权限、WebDAV 退场），正文见 `docs/方案存档.md`「欠账三笔结清」。
- 2027 节假日已由 v1.23.22 还清；`check_holiday_horizon.py` 12 月起会让 CI / `release.sh` / `handoff.sh` 一起红。2028 年安排预计 2027-11 公布。
- **清单**：41 条正文在 `docs/待裁决清单.md`，**状态列只在那份文件改**。已做 24 条、部分已做 0 条、复核不成立 7 条、判定不改 10 条；剩 0 条待裁决，第二次清空。这行数字由 `tools/check_version.py` 校验，对不上直接红。
- **确认「推上去了没有」看三处 SHA**（2026-12-05 起）：`bash tools/wda status` 的「远端」行读的是 **gh-proxy 只读镜像**，镜像自己也要从 github.com 同步、可能滞后——**它说「已最新」不等于 GitHub 已确认**。要确认 GitHub 真收到了，跑 `bash tools/wda postpush`：它打「本地 / origin / GitHub（api.github.com 真实分支）」三处 SHA，以第三处为准，查不到就明说「未核对」，不拿镜像冒充。守门 `DocsConsistencyTest.postPush_verifiesRealGitHubNotJustMirror`。
- **分发链路**：包在本地出（`fetch-keys.sh` → `release.sh` → `ship.sh`），CI 只跑单测 + lint，`release:` 提交只是发布边界标记。改 `.github/workflows/` 需 `Workflows` 权限（fine-grained 已勾）。详见 `AGENTS.md` 第七节。
- **历史已重写（11-13 ~ 11-14，五次）**：651 个提交 SHA 全变，84 tag / Release 保留；其他端 `git fetch && git reset --hard origin/main`。见存档「文档整理 · 2026-11-15」。
- **源码灾备 bundle**：`env/wd-source-<日期>.bundle`，只留最新一份，**只在用户说「刷了吧」才刷**。
- **别碰**：密钥安全（别主动提）。**美丑不许凭代码猜**，看不到屏幕就等截图。**「还没保存」弹窗跳帧**是 2026-11-07 明确放弃的。**文案里别写「闹钟照响」这种没前提的结论**（一句只说一项开关管什么）。**别给新装用户预置闹钟**（「稍后设置」就是真没设）。**别为「查权限」另建页面**，那页上「系统读不到」的两行不许改成假勾。**别再提「引导页加一页日历」**。**引导页「看过」标记不能退回「只有点按钮才写」**，补课卡判据不许换回 `onboard_done`。**别再让「保存第一条闹钟」直接弹系统通知框**。**别用 `JAVA_TOOL_OPTIONS` 掰 `user.home`**。**完整理由**在 `docs/方案存档.md` 与 `AGENTS.md` 第四/六节。
- **11-15 ~ 11-17 的 8 笔**（都已在 main、不占版本，细节全在 `docs/方案存档.md`，别再翻交接条找）：文档整理三轮、外部摘要复核、docs-only 判据收敛成 `tools/docs-only-re.sh` 一处、隐私闸门自动发现、死代码清理、恢复 `get/setBedtimeLast` 真读真写。
- **清死代码时别误删的两类**：`day_holiday_bg` / `day_holiday_stroke`（配置备份与老版本回滚要对上名字）、全部 `KEY_*` 常量（迁移要读 + `FrozenKeysTest` 冻结）——lint 的 `UnusedResources` 只剩前两条是预期，不是欠账。


## 上一版方案 · v1.27.15（已出包）

正文已搬进 `docs/方案存档.md`「v1.27.15 · 音量刻度统一」。

## 上一版方案 · v1.27.13（已出包）

正文已搬进 `docs/方案存档.md`「发 v1.27.13：导出配置漏两个键 + 跳过法定节假日对多模式失效」。

## 上一版方案 · v1.27.12（已出包）

正文已搬进 `docs/方案存档.md`「v1.27.12 · 关机闹钟 label + 工具侧假绿修复」。

## 越界表（执行中撞见、但不属于本轮的问题）

**2026-12-12 `release.sh` 回填没命中（当轮已修）**：安装包回填正则原来要求那一行以 `` `打工人闹钟-v…apk` `` 开头，而 `docs/项目状态.md` 的「安装包」行写的是 `weekday-alarm-…apk`，于是每次出包都走「没找到」、只能手工填（v1.27.14 就是手填的）。修法两处：正则同时认两种文件名；并且**锚定到「| 安装包 |」行**——只按文件名放宽会先命中「线上」行，把 sha256 覆盖成 MD5（沙箱里用假值实测：修前改错行、修后只改第 30 行）。

**2026-12-09「导出配置」漏两个用户设置（已修，见当前方案）**：迁移实测发现 `ConfigBackup` 的导出白名单里没有 `KEY_POWER_OFF_ENABLED`（关机闹钟总开关）和 `KEY_BEDTIME_LAST`（睡前提醒上次选的时刻）。`pm clear` + 导入后：关机闹钟那一行变「已关闭」（要手动再开），睡前提醒的 21:47 回到 22:00。`power_off_armed` 是设备专属、故意不导出是对的；这两个是用户偏好，应当跟着走。修法：导出端各加一行 `p.put(...)`、导入端用 `has` 判断写回，配两条往返测试；已按用户 2026-12-09「修」落地。

**2026-12-05 全量单测「假绿」根因（已修，不占版本）**：正文已搬进 `docs/方案存档.md`「全量单测假绿修复」。

**2026-12-05 / 12-09 本机代理挡 curl（只记录，不改）**：`HTTPS_PROXY` 在 `env` 里，`handoff.sh` 查 `releases/latest` 时 TLS 握手失败（exit 35）落成「未知」，`env -u HTTP_PROXY -u HTTPS_PROXY` 后 200；`push_via_api.py` 有 `trust_env=False`，`handoff.sh` 漏了。12-09 发版时 `publish_release.py` 也吃代理（TLS 断）、第 7 步匿名下载连不上 github.com，`env -u …` 后即过并改用 asset 的 `sha256` digest 核对。修法：那几处统一 `--noproxy '*'` / `trust_env=False`，工具侧攒批。

**2026-12-05 零权限降级：两处文案可补（只记录，不改）**：用户实测澎湃 OS4 零权限下闹钟响、界面不弹、通知栏空——**三条都与引导页第三页对得上，无文案错误**。可补两处：① 引导页悬浮窗那行加「（这种状态下 5 分钟后自动停）」，代码有兜底（`effectiveRingMinutes` 封顶 5 分钟）但没写出来；② `about_disclaimer_body` 把「权限状态」算进「响不响」的因子里，不如引导页准（那边区分响铃与表现）。均属锦上添花，攒批。全文见 `docs/验机-底线链路.md`「零权限下的降级行为」节。

**2026-12-05 `docs-only` 时本地一条测试都不跑（已修）**：`test.sh` 原来据此直接 `exit 0`，但 `DocsConsistencyTest` 读 `PLAN.md`、`ChangelogTest`/`WordingTest` 读 `docs/`。修：纯文档改动至少跑 `*DocsConsistencyTest*`（须带 `--rerun-tasks`，否则 UP-TO-DATE 是假绿）。反向验证：删光 `PLAN.md` 里的 `tools/handoff.sh` → 红 1 条。

**2026-12-03 全量测试 `java.io.EOFException` 是内存不足（只记录，不改脚本）**：跑全量时机器 3 个 Gradle daemon 吃满 11G 内存（free 只剩 540M），测试 JVM 被 OOM 杀掉、Gradle 报 `java.io.EOFException`、0 条结果。`./gradlew --stop` 停掉多余 daemon（free 回升到 3.4G）后重跑，1354/0/3 正常。**不是代码问题，是资源问题**：跑全量前先 `./gradlew --stop` 清 daemon。

**2026-12-03 与 weld 共用 `GRADLE_USER_HOME` → 不能同时构建（用户已确认，见 `docs/恢复说明.md` 第十节）**：`--stop` 不分项目、会停掉两边所有 daemon，并发互相打断（`stop command received` / `EOFException`）。**要并发必须给其中一个项目单独的 `GRADLE_USER_HOME`**。判据是内存：可用 <1G 开始干扰，4.9G+ 能过。跑全量前 `--stop` 时先确认 weld 没在构建。

**2026-12-03 CI 连红三次：测试漏写 `@Config`（已修）**：判据已换成 `tools/check_test_config.py`（逐方法），接在 `wda check` / `release.sh` / CI 三处。全过程见 `docs/方案存档.md`。

- **2026-11-13 `release.sh` 闸门误命中（已破例修掉）**：A 把 PLAN 里的真实状态行搬走后，闸门仍报「ok 已批准」，
  因为旧写法 `grep -qF '状态：**已批准**'` 匹配的是交接条里那句说明文字。不修就等于这轮瘦身顺手把出包闸门废了，
  所以当轮改成行首匹配并验过红绿两态。**其余范围外的照旧只记不改**——见 `AGENTS.md` 第一节。
- **2026-11-30 工作区文件权限位被写成 `000`（只记录，不改脚本）**：`git checkout`
  出来的源码在这块盘上 mode 是 `000`，AGP 打资源包按源文件属性复制，输出成了 `--w-------`（0200，只写
  不可读），Gradle 回头算 MD5 报 `Failed to create MD5 hash … as it does not exist`，全量单测跑不起来。
  处置（每条命令里手工做，不进 `tools/`）：构建前 `chmod -R u+rwX .` + `chmod +x gradlew`。
  **这条 `chmod` 对症**（2026-12-09 实测：属主自己的文件 `chmod 000` 后连属主都读写不了，`chmod 644` 即刻恢复）。
  **与头里「开共享后目录缺 uid 971」那条不是同一回事**，两者别混：
  - 报错是**文件读不了 / MD5 算不出** → 文件 mode 位问题 → `chmod`；
  - 报错是 **`could not open directory '.'` / `does not contain a Gradle build`** → 目录 trimacl 缺授权 → **只能改 ACL，`chmod` 一律无效**。
  另：这台机器 `LANG` 为空，JVM 读不了中文文件名（报 `docs/????.md` 不存在），跑 Gradle 要 `export LANG=C.utf8`
  （2026-12-02 起由 `tools/wda-env.sh` 统一设）。
  **成因未确认**，不猜；等它再咬人再出方案。
- **2026-11-30 `handoff.sh` 有 token 却没装 `gh`（2026-12-02 已修）**：改成没 `gh` 时用 `curl` 直查 `api.github.com`，仍只认 `vX.Y.Z` 真 tag。
- **2026-12-02 `./gradlew --tests` 跑定向会把「上次测试」基线清掉（只记录，不改脚本）**：
  Gradle 每次跑 `testDebugUnitTest` 都会清空 `app/build/test-results/`，只留这次跑到的类；
  `handoff.sh` 的「上次测试」按 XML 现算，于是定向跑完基线就从 1350 变成那几条（2026-12-02
  实测：反向验证只跑 1 个类，基线变 4 条，补跑全量才恢复）。**日常迭代照旧可以定向**，但那不是
  基线；要可信的基线就跑一次全量。
- ~~2026-11-30 交接条「1349 条」与 `wda status`「1350 条」对不上~~ **已自然消解**：条数以 `release.sh` 当次输出为准，交接条不再写死。
