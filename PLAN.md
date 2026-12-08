# 当前方案

## 交接条（换会话先读这几行，其余不用）

- **做到哪**：**v1.27.12 / 340 已发布**（2026-12-05 14:47，Release #470094505，2,409,072 字节 / MD5 `313d4fd4dca0c0d5782d2884aa9c1152`，匿名下载 200、MD5 与本地一致），**之后又落 5 个提交，全是文档 / 工具侧，不占版本**：① README 重写（6 处过期数字核准到实况：提交 878 / 测试条数现算别手抄 / 主源码 96 文件 28,647 行 / APK 2.3 MB / compileSdk 37 原文两处打架；下载区改指 `releases/latest`；隐私段补「CDN 主源 + raw 备源」）；② 清 2 处内网代理地址 `192.168.5.9:7890`（`docs/新会话提示词.md`、`tools/push_via_api.py`），全历史只此 2 处、不涉及重写历史；③ 删 3 份内部文档（`新会话提示词` / `移交给NAS-Agent` / `封版验收提示词`，-919 行），`docs/` 18→15 份，仍 >10 不动测试断言；④ 守门「docs 索引表必须与实际文件一致」——补登记 3 份漏的（协作细节 / 方案存档 / 验机清单）；⑤ **`post-push.sh` 直查 GitHub 真实 SHA**：`origin` 的 fetch 是 gh-proxy 只读镜像、可能滞后，原来只比 `origin/main` 会把「镜像追上了」误当成「GitHub 收到了」，现在打三处 SHA 并以 api.github.com 为准，查不到就明说「未核对」。全量 **1376 条 / 0 失败 / 3 跳过**（2026-12-09 真机测试后，含新增 `NotifyAskedOnceTest` 2 条、`TodayCardTest` 2 条、`TodayCardLayoutTest` 2 条），CI 绿（`3795716`）。**本会话自己犯过两次错、都已纠正并留档**：出包方案初稿把 v1.27.11 已发的三条又列进 340（出包前自查抓到）；清理 docs 时推荐删 9 份，前提只查了「零代码引用」、漏了文档交叉引用与 `docs/方案存档.md:500` 的「明确不动」结论，发现后缩到 3 份。
- **✅ 工作目录权限异常（2026-12-05 22:50 → 2026-12-09 01:45 已修）**：**成因是用户开了共享**——开共享时 fnOS 重写该目录的 trimacl，只写 `owner` + `uid 1001`（dav-agent / WebDAV），**没写 Harness 的 uid 971**。只有 owner=971 的自身子目录（`app/ tools/ docs/ .git/ build/`）还能读写，根目录与 `apk/ keys/ env/ patches/ verify/` 全被挡（`ls .` / `git status` 报 `could not open directory '.'`；Gradle 报 `Directory ... does not contain a Gradle build`）。
  **`chmod` / `chown` / `setfacl` 救不了这个故障**：挂载带 `trimacl`，本地位与真实权限脱钩（`/vol1` 本地是 `000` 却照样能穿越）。属主是自己的路径 `chmod` 依然生效（`app/ docs/ tools/` 实测 exit 0），**但故障路径属主是 Iosephus / dav-agent，改报 `Operation not permitted`**——而故障要修的恰好是根目录与 `apk/ keys/ env/ patches/ verify/`。**真正的修法**：用 `fnos-cli`（profile `home` 登录的是 Iosephus，管理员）改 ACL——
  `fnos-cli file acl set --permset '[{"inherit":7,"perm":14287,"uid":1001},{"inherit":7,"perm":14287,"uid":971}]' /vol1/1000/weekday-alarm --yes`。
  **两个坑**：① `acl set` 是**整体替换**，必须把原有条目（尤其 uid 1001）原样带上，漏一条就是撤掉 WebDAV；② 只给根目录加、不加 `--sub`，子目录靠继承即可（探针实测递归与非递归都能读，`--sub` 非必需）。修完 `share info` 仍是 `shareName: weekday-alarm`，共享没被破坏。
  **会复发**：再次改动共享设置（开关共享 / 改共享用户）会重写 trimacl。复发判据就一句——`ls .` 报 `Permission denied` 即中招，按上面那条命令重加。**别把「Gradle 报错」当成代码坏了。**
  **与后面「2026-11-30 文件 mode 000」那条的区分**：那一条报的是**文件**读不了 / MD5 算不出，`chmod` 对症；这一条报的是**目录** `could not open directory '.'` / `does not contain a Gradle build`，`chmod` 一律无效，只能改 ACL。

- **开工**：**先跑 `bash tools/handoff.sh`**（＝`tools/wda status`）——HEAD、远端差、版本、凭据与密钥、清单进度、本交接条、上次测试一次看全，末尾按「当前缺什么」排序；子命令见 `bash tools/wda help`。**本机已就绪**：JDK 25 / SDK / token / 签名材料都在 `$HOME`（工具链共享在 `$HOME/toolchain`），新会话不用再装。**跑构建前 `export LANG=C.utf8`**（fnOS 权限位坑）；**权限报错先看上面那条 trimacl**，属主不是自己的路径 `chmod -R` 一律 `Operation not permitted`，别白试；纯 git 操作加 `-c safe.directory=/vol1/1000/weekday-alarm`。换机器照 `docs/恢复说明.md`；临时沙箱先判 `/workspace/.../.git`，不在才 `git clone https://gh-proxy.com/...`（直连会卡死）再 `tools/setup-env.sh`。
- **下一步**（**待办只认这一行**；已结项正文在 `docs/方案存档.md`）：⓪ ~~**【优先】验机 v1.27.12**~~ **✅ 2026-12-09 已验完**（Redmi Note 12 Turbo / HyperOS 3.0 / Android 15 / 无线 adb）：label 两处都对（最近任务卡片「打工人闹钟」、卡内页头「关机闹钟」）、v1.27.11 两组文案十项全过、到点响 / 滑动停止 / 5 分钟后再响（次数正确递减）三条真实链路走通、导出导入往返（改坏的「10 分钟×1 次」导入后恢复「5 分钟×3 次」）、adb 授权关机闹钟后 RTC 真写入（`alarm hal setAlarm`）。**同批查出并修掉一个 bug：通知权限每次冷启动重弹**（详见 `docs/验机-底线链路.md` 与守门 `NotifyAskedOnceTest`）。细节与逐条判据在 `docs/验机-v1.27.12.md`、`docs/验机-v1.27.11.md`、`docs/验机-底线链路.md`。备用机 Redmi Note 12 Turbo（HyperOS 3.0 / Android 15），无线 adb（`adb pair`→`connect`，两端口每次重启都变；**锁屏会断无线调试**；`chmod 644 apk/*.apk` 后 `adb install -r`，**10 秒确认窗**超时返 `INSTALL_FAILED_USER_RESTRICTED` 重跑即可）。① **主力机（Android 17）验 Shizuku 授权**。② **README 截图 3 张**（压到 235 宽、改 alt 与图注）——README 2026-12-05 重写过，图注可能要对一遍。③ **【小】两处文案**（越界表有详情）：引导页补「5 分钟后自动停」；`about_disclaimer_body` 与引导页口径对齐。④ **【可选，用户未拍板】两处体积**：`docs/历史-版本记录.md` 621 KB（全仓最大，但被 `DocsConsistencyTest` 读，压缩要改断言）；`docs/social-preview.png` 182 KB（README 不引用，只是 GitHub 社交预览的源文件）。用户 2026-12-05 说「你说不动就不动」。**改完文档先跑 `check_refs.py`**。**出包闸门**：状态须 `已批准`、`> 目标版本：` 只准一个数字、出完包自动改「已出包」。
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


## 当前方案 · 发 v1.27.12（关机闹钟 label + 工具侧假绿修复）

> 状态：**已出包 · 批准已作废**
> 出包：2026-12-05 14:45（再出包须重写方案并重新确认）
> 目标版本：340（patch 版）
> 批准：用户 2026-12-05 原话「可以」

**改什么**（用户可见 1 处 + 工具侧 6 处，全部已落代码、已提交、全量绿）：

① **用户可见 bug（本版唯一）**：`AndroidManifest.xml` 里 `LabActivity` 的 label 还是「实验功能」，
   而页面标题 v1.27.9 就改成「关机闹钟」了。页面本身看不出来，但**最近任务、系统返回栈、
   崩溃日志用的都是 label**——那里显示旧名。已改成 `@string/lab_title`，与标题同出处
   （守门 `SettingsLayoutTest.labActivity_labelUsesSameStringAsTitle`）。

② **工具侧假绿修复（不占版本内容，但随本版一起发）**：全量单测在 Gradle 判 UP-TO-DATE 时
   一条不跑却报绿，根因是 `app/build.gradle` 只声明 `inputs.dir(docs)`，测试还读
   `AGENTS.md`/`PLAN.md`/`version.json`/`android.yml`/`tools/*`。已补声明，五处入口
   （`wda test`/`test.sh`/`release.sh`/`setup-env.sh`/CI）统一改
   `cleanTestDebugUnitTest testDebugUnitTest`。新增守门 2 条，反向验证六条全过。

> **更正（2026-12-05 14:35，出包前自查）**：本方案初稿把「检查更新标签停在『检查中…』」
> 与「关机闹钟页两处文案」也列进了 340。**这是错的**——那三条已在 **v1.27.11 / 339**
> （11:43 出包，Release #469994822）发出去，`Changelog.java` 的 Entry(339) 里就有。
> 340 的用户可见改动只有 label 一条。方案与 `Changelog.java` 均已改正。

**不做什么**：
- 不动授权逻辑与广播、不动 ROOT 未验路径、不改任何布局。
- 不动越界表里记的三笔：`handoff.sh` 的 curl 代理问题（攒批）、引导页「5 分钟后自动停」
  与 `about_disclaimer_body` 两处文案（攒批）、零权限降级结论（已确认无 bug）。
- 不新增功能、不动版本号以外的产品行为。

**要动的五处版本号**：`app/build.gradle`（339→340 / 1.27.11→1.27.12）、
`Changelog.java`（顶部加 Entry）、`docs/更新日志.md`、`docs/打工人闹钟-使用说明.md`、
`README.md`、`docs/项目状态.md` 首行、`version.json`（`release.sh` 自动生成）。

**出包后要你做的**：真机装一次，重点看**划开最近任务时那个名字**是不是「关机闹钟」
（这是本版唯一用户可见的变化）。

## 越界表（执行中撞见、但不属于本轮的问题）

**2026-12-05 全量单测「假绿」根因（已修，不占版本）**：`bash tools/wda test` 不带参数报「BUILD SUCCESSFUL in 3s / 29 个任务全 UP-TO-DATE」，一条测试没跑却绿。根因不是漏 flag，是 **Gradle 不知道测试会读仓库里的文本**：`app/build.gradle` 只声明了 `inputs.dir(docs)`，而 `DocsConsistencyTest` 还读 `AGENTS.md` / `PLAN.md` / `version.json` / `.github/workflows/android.yml` / `tools/*`（8 个脚本）。实测往 `AGENTS.md` 追加一个换行，`testDebugUnitTest` 仍是 `UP-TO-DATE`（2 秒），而那条测试恰好断言 AGENTS.md 里有 `tools/setup-env.sh`。**修两处**：① `app/build.gradle` 补 `inputs.dir(tools)` + 4 个 `inputs.file`（AGENTS.md / PLAN.md / version.json / android.yml）；② 五处「声称跑全量」的入口统一改 `cleanTestDebugUnitTest testDebugUnitTest`（只清结果不重编，实测 3m00s vs `--rerun-tasks` 3m16s）：`tools/wda` / `tools/test.sh`（回退全量 + 定向两处）/ `tools/release.sh`（**出包闸门，这条最要命**）/ `tools/setup-env.sh`（新会话基线）/ `.github/workflows/android.yml`（两处）。**守门 2 条**（`DocsConsistencyTest`）：`fullTestEntries_forceRerunInsteadOfUpToDate`（逐文件扫 gradle 调用行，带 `--rerun-tasks` 或 `cleanTestDebugUnitTest` 才算数）、`repoFilesReadByTests_areDeclaredAsTestInputs`（扫 `new File(root(), …)` 字面量，逐个核对 build.gradle 声明）。**反向验证六条全过**：改回 wda / test.sh / release.sh / setup-env.sh / android.yml 各一处 → 红且指名对应文件；删 `inputs.dir(tools)` → 红并逐条列出 8 个漏网脚本。全量 **1368 条 / 0 失败 / 3 跳过**（+2 条守门）。

**2026-12-05 `wda status` 的「线上」报未知＝本机代理挡 curl（只记录，不改）**：`HTTPS_PROXY` 在 `env` 里，`handoff.sh` 查 `releases/latest` 时 curl TLS 握手失败（exit 35），落到「未知」——**token 没问题**，`env -u HTTP_PROXY -u HTTPS_PROXY` 后同一请求 200 / `v1.27.11`。`push_via_api.py` 早加了 `trust_env=False`，`handoff.sh` 漏了。修法：那两处 curl 加 `--noproxy '*'`。属工具侧，攒批。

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
