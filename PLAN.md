# 当前方案

## 交接条（换会话先读这几行，其余不用）

- **做到哪**：**v1.27.13 / 341 已发布**（2026-12-09，Release #474663974，2,410,037 字节 / MD5 `4b77eabc3d2528572f8612413d886e58`；asset sha256 与本地一致，`releases/latest` 已是本版）。六项修复：① 通知权限冷启动重弹；② 英文班次名腰斩；③ 长班次名撑破首页大字；④ 「跳过法定节假日」对多数模式失效；⑤ 睡前「先设时刻再关掉」丢时刻；⑥ 「导出配置」漏 `power_off_enabled` / `bedtime_last_minutes`。**2026-12-09 两轮真机**：日期两项（「这次不响」次日仍响、跨零点夜班次日 06:00 仍响）、覆盖安装重排（开自启动后过）、以及六项修复的复核与迁移往返回复验，全部验过；全量 **1390 条 / 0 失败 / 3 跳过**。判据在 `docs/验机清单.md`（v1.23.38 / v1.27.13 节），发布信息与两轮细节在 `docs/方案存档.md`「2026-12-09 真机两轮」。
- **✅ 工作目录权限异常（2026-12-05 → 2026-12-09 已修，成因已查清）**：用户开共享时 fnOS 重写 trimacl，缺 Harness 的 uid 971，根目录与 `apk/ keys/ env/ patches/ verify/` 被挡（`ls .` 报 `could not open directory '.'`、Gradle 报不含 build）。`chmod`/`chown`/`setfacl` 都无效，只能 `fnos-cli file acl set`（整体替换，必须带上原条目）；复发判据一句：`ls .` 报 `Permission denied`。完整命令、两个坑、与「文件 mode 000」那条的区别在 `docs/方案存档.md`「工作目录 trimacl 故障」。

- **开工**：**先跑 `bash tools/handoff.sh`**（＝`tools/wda status`）——HEAD、远端差、版本、凭据与密钥、清单进度、本交接条、上次测试一次看全，末尾按「当前缺什么」排序；子命令见 `bash tools/wda help`。**本机已就绪**：JDK 25 / SDK / token / 签名材料都在 `$HOME`（工具链共享在 `$HOME/toolchain`），新会话不用再装。**跑构建前 `export LANG=C.utf8`**（fnOS 权限位坑）；**权限报错先看上面那条 trimacl**，属主不是自己的路径 `chmod -R` 一律 `Operation not permitted`，别白试；纯 git 操作加 `-c safe.directory=/vol1/1000/weekday-alarm`。换机器照 `docs/恢复说明.md`；临时沙箱先判 `/workspace/.../.git`，不在才 `git clone https://gh-proxy.com/...`（直连会卡死）再 `tools/setup-env.sh`。
- **下一步**（**待办只认这一行**）：**继续真机测试**，清单还剩 **8 条**（12-09 已验完 4 条；迁移那组「开关仍是开」修好后已真机复验通过），逐条状态与判据在 `docs/验机清单.md`（**只改那一份，别在别处抄**）。按优先级：
  ⓪ **【要用户物理配合】关机相关 4 条**（`docs/验机清单.md` v1.27.0 §1/§2 + v1.27.2）：开开关关一次、关开关再关一次、时钟 App 那条 RTC 开关关掉后本 App 是否仍生效、换机恢复后关机仍响；再加「备份到云 / 云端恢复」2 条（要小米云或第二台机器）。方法：闹钟设到十几分钟后 →「设置 → 响铃 → 关机闹钟」开「关机后也响」→ **彻底关机** → 到点看响不响；**测完把开关关回去**，否则每天占 RTC。**注意**：这台 HyperOS 3.0 上 vendor 收到 `SET_ALARM` 后 `setAlarmToRtc` 抛「AIDL service 未声明」异常，界面照样写「已交给系统」——别把这句当成必响，关机实测才算数。
  ① **自启动已由 2026-12-09 这轮打开**（设置 → 应用管理 → 打工人闹钟），`MY_PACKAGE_REPLACED` 已验过；若系统重置或重装 App，这条要重新打开再验。
  ② **云端备份 1 条**（v1.27.0 §2「备份到云」）：要小米云或第二台机器；「导出配置 → 导入」那条已修好并真机复验通过。
  ③ **签名不符 1 条**：要一份签名不同的包，暂不主动造。
  ④ **ROOT 2 条**：没有 root 设备，长期挂着。
  ⑤ 顺带一项（不占清单）：`docs/历史-版本记录.md` 621 KB 与 `docs/social-preview.png` 182 KB 两处体积，用户 2026-12-05 说「你说不动就不动」。
  **真机设备状态**：备用机 Redmi Note 12 Turbo（HyperOS 3.0 / Android 15）当前装的是**本地从 main 打的 340 包**（含 12-09 五个修复，版本号未升；不是仓库里的正式 340 包）。班表已恢复双休、闹钟 07:30 跟随班表、通知权限已授予、**自启动已开**（`pm clear` 后会被系统重置回禁止，本轮又开了一次）、**关机闹钟已授权且开启**（已交给系统 12月10日 07:30，vendor 侧有 AIDL 异常，关机实测才算数）、系统时间已同步真实时间；本轮建的测试班次已删；迁移测试做过一次 `pm clear` 并从导出文件导入恢复；现在装的就是 **v1.27.13 / 341 的正式发布包**（覆盖升级，数据没清）。无线 adb 断开后要重新 `adb pair`（码在手机上，端口每次都变；**锁屏会断无线调试**）。
- **验收**：真机项按版本集中在 `docs/验机清单.md` 及其三份专项文件（每组写「看到什么算过 / 没过」），该验哪几组见「下一步」⓪。用户明确「最后统一处理」，不催。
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


## 当前方案 · 修「导出配置」漏两个键（v1.27.13 / 341）

> 状态：**已出包 · 批准已作废**
> 出包：2026-12-09 12:01（再出包须重写方案并重新确认）
> 目标版本：341（patch 版）
> 批准：用户 2026-12-09 原话「修」（回应上一轮汇报里「导出漏的两个键要不要修」）
> **实现状态：已进 v1.27.13 / 341 发版（本轮）。**

**要修的 bug**：`ConfigBackup` 的导出白名单漏了 `power_off_enabled`（关机闹钟总开关）与
`bedtime_last_minutes`（睡前提醒上次选的时刻）。真机实测：导出 → `pm clear` → 「导入旧配置」后，
关机闹钟那一行变「已关闭」（要手动再开）、睡前提醒的 21:47 回到 22:00。

**改什么**（`ConfigBackup.java`，2 处导出 + 2 处导入）
1. 导出：`p.put(KEY_POWER_OFF_ENABLED, PowerOffAlarm.enabled(ctx))`——走 `enabled()` 而不是直接读
   Prefs，v1.26.x 升级上来、还没有这个键的用户会按「已授权」迁移成 true，不会被写成关。
2. 导出：`p.put(KEY_BEDTIME_LAST, Prefs.getBedtimeLast(ctx))`。
3. 导入：两个键都用 `p.has(...)` 判断，**老备份没有就保留本机现值**——用 `opt` 的缺省值写回会把
   目标机的开关冲成 false、时刻冲成 22:00。`bedtime_last` 夹在 0~1439。
4. 守门 `ConfigBackupTest` 两条：往返恢复 + 老备份不冲掉本机值。

**反向验证（四处逐条做）**：分别删掉「导出 power_off」「导出 bedtime_last」「导入 power_off」
「导入 bedtime_last」，`import_roundTrip_restoresPowerOffEnabledAndBedtimeLast` 都变红；还原后绿。

**不做什么**
- 不动 `power_off_armed`（设备专属，故意不进备份）。
- 不加新字段名、不升配置格式版本（保持向后兼容）。
- 不顺手改其它导出项。
- 版本号只在 `release:` 提交里动。

**出包后要你做的**：导出配置 → 清数据 → 导入，确认关机闹钟那行仍是「已开启」、
睡前提醒「其他时间」仍停在上次选的时刻。

## 当前方案 · 修好「跳过法定节假日」（v1.27.13 / 341）

> 状态：**已出包 · 批准已作废**
> 目标版本：341（patch 版）
> 批准：用户 2026-12-09 原话「那为什么要隐藏，我们把 bug 修好不就得了」，并选定方案 A（让它对所有模式生效）
> **实现状态：代码已落地并推 main（`a158c58`），随 v1.27.13 / 341 一并发布。**

**要修的 bug**：编辑页那一行「跳过法定节假日」，对**不自带班表**的闹钟（跟随我的班表 /
每天 / 仅休息日 / 仅一次，含默认的那一种）是空转的——拨了存不住、存住也不进排程，
但 UI 照样能拨、还给出确定的承诺。用户以为设好了，春节却照样响。

真机对照（同一台机、同一操作）：`每天` 拨完保存重开 → 回到「也照常上班」（丢）；
`自己排一周` → 仍显示「自动标成休」（保住）。与使用说明
（`docs/打工人闹钟-使用说明.md:157`「在每条闹钟的编辑页把这一项关掉」）对得上，
说明书没限定模式，所以现在这行为是错的。

**为什么不选「隐藏这一行」**（用户原话：「那为什么要隐藏，我们把 bug 修好不就得了」）：
隐藏只是绕开，`Alarm.cycleHoliday` 这个字段继续半死不活；修好则是让「开关管单条」
这件事对所有模式都成立。

**改什么**（已落代码，3 处 + 测试）

1. `Alarm.appliesTo`：节假日闸门对所有模式生效——`cycleHoliday && isHoliday(d) && !overtime`
   直接不响；关掉时改用既有的 `WeekSchedule.isScheduledWorkday`（v1.2.0 就有，
   语义正是「只看班表本身，不看节假日」），**不新造第二套判据**。
   「仅一次」例外：它只看日期，节假日也照响（它的存在意义）。
2. `Alarm` 的读取默认值：`defaultHolidayForMode()`——跟随班表 / 仅休息日 → true（过去
   节假日从不上班，等效跳过），每天 / 自己排一周 / 仅一次 → false（过去不看节假日）。
   **这一个必须做**：否则老备份里没有这个键、一律读成 false，会让所有老闹钟在春节突然响。
3. `toJson` 无论真假都写 `cycleHoliday`。只写 true 的话，「关掉」这个选择存不住。
4. 守门 `HolidayTogglePersistTest` 11 条（落盘往返 4 + 响铃判定 7，含「仅一次照响」
   与「加班优先」两条边界）。

**反向验证三处，各精确命中**：
- 去掉节假日闸门 → `dailyAlarm_skipsHoliday_whenOn` 红
- 撤掉 `ignoreHoliday` 分岔 → `workdayAlarm_ringsOnHoliday_whenOff` 红
- 落盘退回只在自带班表时写 → 两条往返测试红

**会碰别处吗**：会碰一处，且已处理——`fromJson` 的默认值。剩下不碰：
`Alarm.cycleHoliday` 字段本身、全局 `Prefs.KEY_CYCLE_HOLIDAY`、编辑页文案、
授权逻辑与响铃链路。

**不做什么**
- 不改全局那个开关（它仍是「没设过单条时用哪个」的默认）。
- 不移除 UI、不改两句文案：开关对所有模式都显示且都有效。
- 不动授权逻辑、响铃链路、关机闹钟。
- 不在这一版顺手改别的东西（越界表里的三笔照旧攒着）。
- **版本号只在 `release:` 提交里动**（`AGENTS.md` 第七节），这次功能提交不升版本。

**出包后要你做的**：建一条「跟随我的班表」的闹钟 → 编辑页把「跳过法定节假日」打开 →
保存 → 再打开，**开关还是开着的**（旧版会变回去）；再关掉 → 重开仍是关的。

## 上一版方案 · v1.27.12（已出包）

## 上一版方案 · v1.27.12（已出包）

正文已搬进 `docs/方案存档.md`「v1.27.12 · 关机闹钟 label + 工具侧假绿修复」。

## 越界表（执行中撞见、但不属于本轮的问题）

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
