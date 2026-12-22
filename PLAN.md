# 当前方案

> 状态：**待确认**
> 目标版本：未定（只改 README，不占版本，不发版）
> 批准：（待用户）
> 方案提出：2026-12-22（README 重写）

## 本轮方案 · README 重写（2026-12-22）

**诊断（实测）**：README 17,476 B / 286 行 / 12 节；13 条功能与 15 行权限表占去大半。数字过期且中英打架：提交 878（实 958）、英文 96 文件 / 28.6k 行（中文 98 / 2.74 万）、docs「19 份」（实 20）；这些无守门，发版也不更新。

**做什么**：只改 `README.md`，参考 ReadYou（截图带 + Features/Download/Build）、AntennaPod（一句定位、细节外链）、GKD（中文短句、分组要点），按「看懂 → 下载 → 适合谁 → 功能 → 权限隐私 → 开发关于 → 许可」重排：
① 首屏一句定位 + 下载 / 使用说明 / 更新日志 + 3 张主图，英文压成 5 行；
② 13 条功能压成 5–6 组短列表，保留「不是考勤工具」「依赖系统限制、另设备用闹钟」；
③ 保留 `## 权限说明` 与 15 个权限名（`WordingTest`），表可折叠，隐私只留结论；
④ 合并关于 / 项目状态 / 构建 / 仓库结构，保留 AI 辅助、测试底线、issue / PR 边界与构建命令，删易过期计数和重复版本史；
⑤ 顶部写明 MITNC-1.0 是 source-available，许可节保留「旧版本仍按 MIT」。

**不做什么**：不动 App 代码、截图、许可正文、`docs/`、CI / 工具 / 版本；不升版本、不出包；不拆 `README.en.md`、不加 shields.io；不新增功能承诺；不顺手改别处。

**验收**：≤ 150 行、≤ 12 KB；首屏有定位 + 下载 + 主截图；本地链接可达；保留 `**v1.27.17` 与 `## 权限说明`；`WordingTest`、`check_version.py`、`check_agents.py`、`check_refs.py` 绿；逐项核版本 / 大小 / 权限 / 链接。用户批准后才动 README。

## 交接条（换会话先读这几行，其余不用）

- **做到哪**：**v1.27.17 / 345 已发布**（2026-12-16，release 提交 `36b4d07`，Release #484027981；明细在 `docs/方案存档.md`「v1.27.17 · 正常发」）。main 上还有三笔**未升版本、未发布**的改动，都已推送：`761fcba` 开机 / 覆盖安装后的重排修复（`RescheduleGuard` 先落标记 + 预挂重试）、`0685bf6` 无障碍第 1 批（84 个 `m_dot_*` 补 contentDescription=法定假、22 处 11sp→12sp、`AccessibilityGuardTest` 2 条）、`d38c186` 协议由 MIT 切到 MITNC-1.0（LICENSE / README / 关于页；source-available，排除 Anthropic）。2026-12-20 全量 **1399 / 0 / 3**、`wda check` 通过；`0685bf6` CI 的 Unit tests + lint / Version consistency 均 success。两笔的真机复验都未做（无线 adb 掉线）；2026-12-20 已用 WSL AVD（Android 14 / API 34 x86_64）补验：覆盖安装 + 重启后重排通过、月小组件 `m_dot` 的读屏属性读到「法定假」（详见 `docs/验机清单.md`「2026-12-20 模拟器补验」）；真机 HyperOS 仍未验。
- **2026-12-10 迁移与整理（不占版本、未出包）**：仓库从 NAS 迁到 WSL2（`~/weekday-alarm`，工具链 `~/toolchain`）；随后三笔整理——迁移后路径修正、工作区清理（`PLAN.md` 20.2→14.7 KB）、文档索引搬到 `docs/README.md`。**没动 App 代码、没升版本**，明细在 `docs/方案存档.md`「2026-12-10 迁到 WSL2 + 三次整理」。
- **✅ 工作目录权限异常（2026-12-05 → 2026-12-09 已修，成因已查清）**：用户开共享时 fnOS 重写 trimacl，缺 Harness 的 uid 971，根目录与 `apk/ keys/ env/ patches/ verify/` 被挡（`ls .` 报 `could not open directory '.'`、Gradle 报不含 build）。`chmod`/`chown`/`setfacl` 都无效，只能 `fnos-cli file acl set`（整体替换，必须带上原条目）；复发判据一句：`ls .` 报 `Permission denied`。完整命令、两个坑、与「文件 mode 000」那条的区别在 `docs/方案存档.md`「工作目录 trimacl 故障」。

- **开工**：**先跑 `bash tools/handoff.sh`**（＝`tools/wda status`）——HEAD、远端差、版本、凭据与密钥、清单进度、本交接条、上次测试一次看全；子命令见 `bash tools/wda help`。**本机已就绪**（2026-12-10 迁到游戏本 WSL2 Ubuntu 26.04）：仓库 `~/weekday-alarm`、工具链 `~/toolchain`（JDK 25 / SDK / Gradle 缓存）、`~/keys`、`~/.github_token`；`adb` 在 `~/toolchain/android-sdk/platform-tools/adb`（不在 PATH）。`LANG` 由 `tools/wda-env.sh` 设。换机器照 `docs/恢复说明.md` 第十一节（含迁移结果）。旧 NAS 仓库是回滚点，trimacl/safe.directory 那套只在旧机适用。
- **下一步**（**待办只认这一行**）：**没有在飞的版本**。按优先级：
  ⓪ **README 重写方案待用户确认**（见「本轮方案」）；批准前不动 README。
  ① **候选优化第 2 批（小组件布局）待出方案、待用户确认**：两个月视图布局 2,274 + 2,206 行、lint NestedWeights 14 / TooManyViews 5；第 3 批（拆 `GuideActivity` / `Prefs`）等第 2 批做完再出方案。
  ② **真机 HyperOS 抽验（模拟器能覆盖的已于 2026-12-20 做完，见 `docs/验机清单.md`「2026-12-20 模拟器补验」）**：模拟器（Android 14 / API 34，AOSP，非 HyperOS）已验证 `761fcba` 覆盖安装 / 重启重排（活动 60 条 ALARM、无 `RESCHEDULE_RETRY`）与 `0685bf6` 月小组件 `m_dot_*` 的 `content-desc=法定假`；剩余低内存杀进程、读屏语音等真机 HyperOS 抽验，等无线 adb 连上备用机再做。
  ③ **挂条件**：非 HyperOS 机型那条要换机 / 另一台机再验；云备份 1 条还差云端 + 新机恢复（框架层已用 `bmgr` 验过）、签名不符 1 条等真有人报再记机型与原文。
  **已关闭，不再跟**：引导页（用户 2026-12-20「引导页你不用管」）；ROOT 2 条（用户 2026-12-20「从待办里面移除，我没有条件做这个，我也不太在意」；实测默认 AVD 的 `adb root` 不等于 app 的 ROOT 分支）。
  **发版**：main 上三笔未发版改动（`761fcba` / `0685bf6` / `d38c186`）；本地 release 包是 `761fcba` 时出的、**不含 `0685bf6`**；**要不要发版（升 1.27.18 / 346）等用户说。**
  **真机设备状态**：备用机 Redmi Note 12 Turbo（HyperOS 3.0 / Android 15）当前装 **v1.27.17 / 345（Release 包）**；班表双休；两条闹钟 01:50 / 07:30 都是「仅上班日」、开关都关（2026-12-16 02:20 验完复原）；闹钟音量 7%；通知 / 精确闹钟 / 自启动已开；关机闹钟页能进（红字 / 开关灰 /「不适用」）；无线 adb **已断线**（2026-12-17 09:07 复查仍无设备；锁屏会掉，重连要 `adb pair` 或等 mDNS 发现）。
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


## 上一版方案 · 候选优化第 1 批：无障碍（已完成，未发布）

正文已搬进 `docs/方案存档.md`「候选优化第 1 批：无障碍（2026-12-16，已完成，未发布）」。

## 上一版方案 · 开机 / 重装后的重排先落标记（已修，未发布）

正文已搬进 `docs/方案存档.md`「开机 / 覆盖安装后的重排：先落标记、预挂重试（2026-12-16，未发版）」。

## 上一版方案 · v1.27.17 正常发（已出包）

正文已搬进 `docs/方案存档.md`「v1.27.17 · 正常发」。

## 上一版方案 · v1.27.16 恢复 HyperOS 关机闹钟页入口（已出包）

正文已搬进 `docs/方案存档.md`「v1.27.16 · 同版重建：恢复 HyperOS 关机闹钟页入口」。

## 上一版方案 · v1.27.16 文案收短（已出包）

正文已搬进 `docs/方案存档.md`「v1.27.16 · 文案收短（同版重建）」。

## 上一版方案 · v1.27.15（已出包）

正文已搬进 `docs/方案存档.md`「v1.27.15 · 音量刻度统一」。

## 上一版方案 · v1.27.13（已出包）

正文已搬进 `docs/方案存档.md`「发 v1.27.13：导出配置漏两个键 + 跳过法定节假日对多模式失效」。

## 上一版方案 · v1.27.12（已出包）

正文已搬进 `docs/方案存档.md`「v1.27.12 · 关机闹钟 label + 工具侧假绿修复」。

## 越界表（执行中撞见、但不属于本轮的问题）

**2026-12-16 改 12sp 后引导第 3 页出现 34dp 滚动（只记录，未修；2026-12-20 用户定不用管，关闭）**：Robolectric 400×832dp（NATIVE）同法渲染，引导第 3 页内容高 1632px / 视口 1530px（改前 1548px / 1530px，本来只差 6dp）；改后锁屏卡底部「去开启」落在折叠下方，且「精确闹钟」说明从 1 行变 2 行。这是方案里「22 处 11sp→12sp」的副产物；修法要么把这 6 处回退 11sp（与守门规则冲突，需加豁免）、要么压缩间距 / 文案（本轮「不做什么」明确不动）。真机无线 adb 掉线，未复核；等用户定。**2026-12-20 AVD 实测补充**：当前 main debug 包在 `weldtest`（Android 14 / API 34，AOSP）`wm size 1050x2184`（400×832dp / 420 dpi）下第 3 页从标题到锁屏卡「去开启 · 在「其他权限」里」及底部按钮全部在屏内，无需下滚；但该机 `USE_EXACT_ALARM granted=true`，「精确闹钟」行 GONE，与 Robolectric（该行可见）不是同一状态；Android 12 尚无镜像，未验。证据 `/tmp/weekday-emu-probe/main-400x832-guide3.png`（临时）。

**2026-12-16 开机后重排进程被 lowmemorykiller 杀（✅ 已修，见 `docs/方案存档.md`「开机 / 覆盖安装后的重排：先落标记、预挂重试（2026-12-16，未发版）」）**：01:39 那次开机，App 的 `BootReceiver` 进程 01:38:51 起、01:39:34 被 lowmemorykiller 杀掉；vendor 没收到开机后的 `SET_ALARM`，重排可能没跑完（`RescheduleGuard` 靠线程里成功/失败记账，进程被杀就留不下标记）。修法：开跑前先落欠账标记并预挂 60 秒重试，成功后清标记、撤重试（守门见 `RescheduleGuardTest`）。

**2026-12-12 `release.sh` 回填没命中（当轮已修）**：安装包回填正则原来要求那一行以 `` `打工人闹钟-v…apk` `` 开头，而 `docs/项目状态.md` 的「安装包」行写的是 `weekday-alarm-…apk`，于是每次出包都走「没找到」、只能手工填（v1.27.14 就是手填的）。修法两处：正则同时认两种文件名；并且**锚定到「| 安装包 |」行**——只按文件名放宽会先命中「线上」行，把 sha256 覆盖成 MD5（沙箱里用假值实测：修前改错行、修后只改第 30 行）。

**2026-12-09「导出配置」漏两个用户设置（已修，见 `docs/方案存档.md`「发 v1.27.13：导出配置漏两个键 + 跳过法定节假日对多模式失效」）**：迁移实测发现 `ConfigBackup` 的导出白名单里没有 `KEY_POWER_OFF_ENABLED`（关机闹钟总开关）和 `KEY_BEDTIME_LAST`（睡前提醒上次选的时刻）。`pm clear` + 导入后：关机闹钟那一行变「已关闭」（要手动再开），睡前提醒的 21:47 回到 22:00。`power_off_armed` 是设备专属、故意不导出是对的；这两个是用户偏好，应当跟着走。修法：导出端各加一行 `p.put(...)`、导入端用 `has` 判断写回，配两条往返测试；已按用户 2026-12-09「修」落地。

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
