# 当前方案

## 交接条（换会话先读这几行，其余不用）

- **做到哪**：**v1.27.11 / 339 已发布**（2026-12-05，Release #469994822）：修关于页「检查更新」标签停在「检查中…」+ 关机闹钟页两处文案返工，2,409,037 字节 / MD5 `a9d7a056…`，全量 **1364 条 / 0 失败 / 3 跳过**。上两版 v1.27.10 / 338（依赖说明补全）、v1.27.9 / 337（入口收拢 + Shizuku 版权）。**关键结论**：`POWER_OFF_ALARM` 在系统里是 `ungrouped`（vendor 没写 permissionGroup），运行时授权框根本不出现它——这才是「点了没反应」的根因，与 targetSdk 无关。**ROOT 那条路一次真机都没跑过**，文档一律标「未验」。**授权能撑过什么（实测）**：覆盖升级不丢、卸载重装才丢。
- **开工**：开发端在 NAS 上的 DSH（DeepSeek Harness，有 shell、能装包、负责出包与发布）；换机器时照 `docs/移交给NAS-Agent.md`（§0.5 权限档与容器持久化，再 `/root` 硬编码、NAT 回环、x86_64 三处坑）。**本机环境已就绪**：JDK 25 / SDK / token / 签名材料都在 `$HOME`（工具链 2026-12-03 起共享到 `$HOME/toolchain`），新会话不用再装。**先跑 `bash tools/handoff.sh`**（＝`tools/wda status`）——HEAD、远端差、版本、凭据与密钥在不在、清单进度、本交接条、上次测试一次看全，末尾按「当前缺什么」排好序。子命令见 `bash tools/wda help`。**跑构建前先 `chmod -R u+rwX .` 并 `export LANG=C.utf8`**（fnOS 权限位那个坑，见越界表）；纯 git 操作加 `-c safe.directory=/vol1/1000/weekday-alarm`。**临时沙箱**另走三步：判 `/workspace/weekday-alarm/.git` → 不在才 `git clone https://gh-proxy.com/...`（直连 github.com 会卡死）→ `bash tools/setup-env.sh`；凭据放 `$HOME/.github_token`（600）。
- **下一步**（**待办只认这一行**；已结项正文在 `docs/方案存档.md`，这里只留没做的）：⓪ **【优先】验机 · 备用机**：Redmi Note 12 Turbo（HyperOS 3.0 / Android 15），无线 adb。**开工**：`adb pair` → `adb connect`（两个端口、每次重启都变；**锁屏会断无线调试**）→ `chmod 644 apk/*.apk` → `adb install -r apk/打工人闹钟-v1.27.11.apk`（**10 秒确认窗**，超时返回 `INSTALL_FAILED_USER_RESTRICTED` 重跑即可）。**本版先看** `docs/验机清单.md` v1.27.11 节——两处文案换过，v1.27.7 节的「✅ 实测」对应**旧句子**。其余按价值：(a) 入口收拢（响铃 → 关机闹钟能进、更多设置无「实验功能」、标题对）；(b) 睡前时刻记忆（设 21:47 → 关提醒 → 滚轮停在 21:47）；(c) 提前通知 / 自动停止降级对齐；(d) 内置补班 vs 请假；(e) 开关真正生效（关掉后关机到点**不响**，要真关机等）；(f) 设置页「响铃」卡末尾说明在小屏压不压得住、站内更新能否拉起安装器。**验完写进对应节**，别只写在对话里。① **【工具】PLAN.md 瘦身**：本版做完一轮（交接条 15.2K → 约 12K），剩余大头是「开工」「别碰」。**必须保住**：`## 交接条`～下一个 `## `、`- **下一步**` 行、清单摘要行、`## 当前方案` 节、`> 状态：` 行。② **主力机（Android 17）验 Shizuku 授权**：v1.27.7 那轮只在备用机验过。③ **README 截图 3 张**，用户给图后压到 235 宽、改文件名、更新 alt 与图注。等真机 / 等回复的项别替他判断。**改完文档先跑 `tools/check_refs.py`**。**出包闸门拦三件事**：状态须先是 `已批准`、`> 目标版本：` 只准一个数字、出完包自动改「已出包 · 批准已作废」。
- **验收**：真机项按版本集中在 `docs/验机清单.md`（每组写「看到什么算过 / 没过」），该验哪几组见「下一步」⓪。用户明确「最后统一处理」，不催。
- **欠账**：无。三笔已结清（GitHub 工单、安全接口读权限、WebDAV 退场），正文见 `docs/方案存档.md`「欠账三笔结清」。
- 2027 节假日已由 v1.23.22 还清；`check_holiday_horizon.py` 12 月起会让 CI / `release.sh` / `handoff.sh` 一起红，红时直接列「怎么办」。2028 年安排预计 2027-11 公布。
- **清单**：41 条正文在 `docs/待裁决清单.md`，**状态列只在那份文件改**。已做 24 条、部分已做 0 条、复核不成立 7 条、判定不改 10 条；剩 0 条待裁决，第二次清空。这行数字由 `tools/check_version.py` 校验，对不上直接红。
- **分发链路**：包在本地出（`fetch-keys.sh` → `release.sh` → `ship.sh`），CI 只跑单测 + lint，`release:` 提交只是发布边界标记。改 `.github/workflows/` 需 `Workflows` 权限（fine-grained 已勾）。详见 `AGENTS.md` 第七节。
- **历史已重写（11-13 ~ 11-14，五次）**：651 个提交 SHA 全变，84 tag / Release 保留；其他端 `git fetch && git reset --hard origin/main`。见存档「文档整理 · 2026-11-15」。
- **源码灾备 bundle**：`env/wd-source-<日期>.bundle`，只留最新一份，**只在用户说「刷了吧」才刷**。
- **别碰**：密钥安全（用户不重视，见 `AGENTS.md`「密钥只有一把」，别主动提）。**美丑不许凭代码猜**——看不到屏幕就等截图（v1.13.3 有过一次白改）。**「还没保存」弹窗跳帧**是 2026-11-07 用户明确放弃的。**文案里别写「闹钟照响」这种没前提的结论**（v1.23.15/16 修过两轮，一句只说一项开关管什么）。**别给新装用户预置闹钟**（v1.23.17 起「稍后设置」就是真没设）。**别为「查权限」另建页面**（v1.23.18 起第 3 页就是权限页）。**那页上「系统读不到」的两行不许改成假勾**。**别再提「引导页加一页日历」**（`AGENTS.md` 第六节两条判据都不满足）。**引导页「看过」标记不能退回「只有点按钮才写」**（v1.23.25 起返回键也写 `onboard_done`），补课卡判据不许换回 `onboard_done`。**别再让「保存第一条闹钟」直接弹系统通知框**（v1.23.24 定的顺序：自启动在通知之前）。**别用 `JAVA_TOOL_OPTIONS` 全局掰 `user.home`**（会连 Gradle daemon 与 debug keystore 一起挪）。**历史禁令的完整理由**（为什么当初这么定、否掉了什么）在 `docs/方案存档.md` 与 `AGENTS.md` 第四/六节，别在交接条里重抄。
- **11-15 ~ 11-17 的 8 笔**（都已在 main、不占版本，细节全在 `docs/方案存档.md`，别再翻交接条找）：文档整理三轮、外部摘要复核、docs-only 判据收敛成 `tools/docs-only-re.sh` 一处、隐私闸门自动发现、死代码清理、恢复 `get/setBedtimeLast` 真读真写。
- **清死代码时别误删的两类**：`day_holiday_bg` / `day_holiday_stroke`（配置备份与老版本回滚要对上名字）、全部 `KEY_*` 常量（迁移要读 + `FrozenKeysTest` 冻结）——lint 的 `UnusedResources` 只剩前两条是预期，不是欠账。


## 当前方案 · 发 v1.27.11（检查更新 bug + 关机闹钟两处文案）

> 状态：**已出包 · 批准已作废**
> 出包：2026-12-05 11:43（再出包须重写方案并重新确认）
> 目标版本：339（patch 版）
> 批准：用户 2026-12-05 原话「你手上的任务完成之后，直接出包吧」

**改什么**（三处，全部已落代码）：① `AboutActivity.checkUpdate` 把 `refreshUpdateLabel()`
提到 `AVAILABLE` 分支前（守门 `AboutActivityTest.checkUpdate_available_clearsCheckingLabelAfterDialogDismissed`）；
② `lab_tip` 去掉没前提的「闹钟照响」（守门 `SettingsPowerOffTest.labTip_doesNotPromiseRingingWithoutPrecondition`）；
③ `LabActivity.showGrantGuide` 补「先开 USB 调试」与「授一次就够、覆盖升级不丢」
（守门 `SettingsPowerOffTest.grantGuide_explainsUsbDebuggingBeforeCommand`）。

**不做什么**：不动授权逻辑与广播、不动 `help_s2_b6` 那句 v1.10.1 起的老口径、不动 ROOT 未验路径、不改布局。

## 越界表（执行中撞见、但不属于本轮的问题）

**2026-12-05 `docs-only` 时本地一条测试都不跑（已修）**：`tools/docs-only-re.sh` 把根 `*.md` 全算纯文档，`test.sh` 原来据此直接 `exit 0`——但 `DocsConsistencyTest` 读 `PLAN.md`、`ChangelogTest` / `WordingTest` 读 `docs/`。当天翻车：`PLAN.md` 瘦身把一个字串改没了，本地判「不用跑测试」、CI 跑全量才红。修：纯文档改动时至少跑 `*DocsConsistencyTest*`（带 `--rerun-tasks`，否则 UP-TO-DATE 是假绿），其余类照旧不跑。反向验证：删光 `PLAN.md` 里的 `tools/handoff.sh` → 红 1 条，恢复 → 绿。

**2026-12-03 全量测试 `java.io.EOFException` 是内存不足（只记录，不改脚本）**：跑全量时机器 3 个 Gradle daemon 吃满 11G 内存（free 只剩 540M），测试 JVM 被 OOM 杀掉、Gradle 报 `java.io.EOFException`、0 条结果。`./gradlew --stop` 停掉多余 daemon（free 回升到 3.4G）后重跑，1354/0/3 正常。**不是代码问题，是资源问题**：跑全量前先 `./gradlew --stop` 清 daemon。

**2026-12-03 与 weld 共用 `GRADLE_USER_HOME` → 不能同时构建（用户已确认，见 `docs/恢复说明.md` 第十节）**：`--stop` 不分项目、会停掉两边所有 daemon，并发互相打断（`stop command received` / `EOFException`）。**要并发必须给其中一个项目单独的 `GRADLE_USER_HOME`**。判据是内存：可用 <1G 开始干扰，4.9G+ 能过。跑全量前 `--stop` 时先确认 weld 没在构建。

**2026-12-03 CI 连红三次：测试漏写 `@Config`（已修）**：判据已换成 `tools/check_test_config.py`（逐方法），接在 `wda check` / `release.sh` / CI 三处。全过程见 `docs/方案存档.md`。

- **2026-11-13 `release.sh` 闸门误命中（已破例修掉）**：A 把 PLAN 里的真实状态行搬走后，闸门仍报「ok 已批准」，
  因为旧写法 `grep -qF '状态：**已批准**'` 匹配的是交接条里那句说明文字。不修就等于这轮瘦身顺手把出包闸门废了，
  所以当轮改成行首匹配并验过红绿两态。**其余范围外的照旧只记不改**——见 `AGENTS.md` 第一节。
- **2026-11-30 工作区文件权限位被 fnOS `trimacl` 写成 `000`（只记录，不改脚本）**：`git checkout`
  出来的源码在这块盘上 mode 是 `000`，AGP 打资源包按源文件属性复制，输出成了 `--w-------`（0200，只写
  不可读），Gradle 回头算 MD5 报 `Failed to create MD5 hash … as it does not exist`，全量单测跑不起来。
  处置（每条命令里手工做，不进 `tools/`）：构建前 `chmod -R u+rwX .` + `chmod +x gradlew`；
  `keys/`、`apk/`、`env/` 属主不是 DSH 用户，改不动也不需要。另：这台机器 `LANG` 为空，JVM 读不了
  中文文件名（报 `docs/????.md` 不存在），跑 Gradle 要 `export LANG=C.utf8`
  （2026-12-02 起由 `tools/wda-env.sh` 统一设，只需 chmod）。
  **成因未确认**，不猜；等它再咬人再出方案。
- **2026-11-30 `handoff.sh` 有 token 却没装 `gh`（2026-12-02 已修）**：改成没 `gh` 时用 `curl` 直查 `api.github.com`，仍只认 `vX.Y.Z` 真 tag。
- **2026-12-02 `./gradlew --tests` 跑定向会把「上次测试」基线清掉（只记录，不改脚本）**：
  Gradle 每次跑 `testDebugUnitTest` 都会清空 `app/build/test-results/`，只留这次跑到的类；
  `handoff.sh` 的「上次测试」按 XML 现算，于是定向跑完基线就从 1350 变成那几条（2026-12-02
  实测：反向验证只跑 1 个类，基线变 4 条，补跑全量才恢复）。**日常迭代照旧可以定向**，但那不是
  基线；要可信的基线就跑一次全量。
- ~~2026-11-30 交接条「1349 条」与 `wda status`「1350 条」对不上~~ **已自然消解**：条数以 `release.sh` 当次输出为准，交接条不再写死。
