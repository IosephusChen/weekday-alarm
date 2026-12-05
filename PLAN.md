# 当前方案

## 交接条（换会话先读这几行，其余不用）

- **做到哪**：**v1.27.6 / 334 已出包、已发布**（2026-12-03，Release #467114904）：targetSdk 36→37 适配 **Android 17**、compileSdk 锁 37.2、build-tools 37.0.0，2,386,682 字节 / MD5 `762ac9889eac607de91306ccfe2d1f95`，全量 **1354 条 / 0 失败 / 3 跳过**，lint 0 error。上一版 **v1.27.5 / 333**（Release #466421077，2,386,335 字节 / MD5 `32cd3d420709a60b6290ddc7300a42ce`，targetSdk 36）： **2026-12-03 后续（不占版本、未出包）**：工具链收进共享 `$HOME/toolchain`（jdk/25 + android-sdk 37.2 + gradle-home + robo-home，两项目共用）；`tools/test.sh` 修 `core.quotePath` 缺陷（中文名文档曾被误判回退全量）；`setup-env.sh` 与 4 处文档的 SDK 版本同步到 37.2/37.0.0；`docs/恢复说明.md` 修四类失真 + 记「共用 GRADLE_USER_HOME 不能同时构建」；**跑全量前接内存闸门**（`tools/wda test` 调共享 `$HOME/toolchain/bin/mem-gate.py --brief`，只提醒不拦截、共享区不在就跳过；判据与内存总量无关，换内存条不用改）；**CI 连红三次已修**（`SystemSurfaceNightTest` 漏写 `@Config` → 拉 248MB 的 API37 构件失败，判据同时换成逐方法的 `tools/check_test_config.py`），CI 已绿。提交 7621848/7e20b16/92106d8 + 097f550。
- **开工**：**2026-11-23 起开发端已移交 NAS 上的 DSH**（DeepSeek Harness，有 shell、能装包、负责出包与发布），那边照 `docs/移交给NAS-Agent.md` 开工（先看 §0.5 的权限档与容器持久化，再看 `/root` 硬编码、NAT 回环、x86_64 三处换机器的坑）；下面这套沙箱三步只给**临时会话**用。`/workspace` 保留与否**两种都出现过**（11-14 实测保留、11-15 换回 WorkBuddy 时被一起清空）；`/root` 与 `/opt` 每次都清。**别赌哪种**。三步，顺序别换：
  ① 先判 `/workspace/weekday-alarm/.git`：在就 `git checkout main && git pull --rebase`，不在才 `git clone https://gh-proxy.com/https://github.com/IosephusChen/weekday-alarm.git`；然后 `cd weekday-alarm && bash tools/setup-env.sh`（补 JDK 检查、身份、local.properties、Android SDK，最后跑单测，只补缺的，实测 18.2 秒装完 SDK）。直连 github.com 会卡死，别试。
  ② 凭据（**2026-12-03 起本地模式，无 NAS**）：`tools/set-access.sh` / `tools/nas.sh` 已删除。GitHub PAT 放 `$HOME/.github_token`（600，可从 `~/keys/github-token.txt` 复制：`cp ~/keys/github-token.txt $HOME/.github_token && chmod 600`）；签名材料只在出包时 `tools/fetch-keys.sh` 从本机 `~/keys` 取。不用再向用户要 NAS 账号。
  ③ `bash tools/wda status`（就是 `tools/handoff.sh`）：HEAD、远端差、版本、凭据与签名密钥在不在、清单进度、本交接条、上次测试一次看全；末尾按「当前缺什么」排好序给「下一步」。不用再翻三个文件。**本机环境已就绪**（JDK 25 在 `$HOME/toolchain/jdk/25`、SDK 在 `$HOME/toolchain/android-sdk`、token 在 `~/.github_token`、签名材料在 `~/keys`；2026-12-03 起工具链全部共享到 `$HOME/toolchain`，旧 `~/jdk`(JDK20)/`~/android-sdk` 已删），新会话不用再装；**DSH 权限档不必给 Full Access**（2026-12-02 起构建缓存在工作区，`tools/wda-env.sh` 自愈；Workspace Write 够用）；其余子命令 `check` / `test` / `release` / `ship` / `push` 见 `bash tools/wda help`。**跑构建前先 `chmod -R u+rwX .` 并 `export LANG=C.utf8`**，否则会撞上 fnOS 权限位那个坑（见越界表 2026-11-30 那三条）。 纯 git 操作（`status`/`log`/`show`）在这块盘上会报 `dubious ownership`，在命令前加 `git -c safe.directory=/vol1/1000/weekday-alarm …`。
- **下一步**（**待办只认这一行**：handoff.sh 无阻塞项时也是指回这里；别处的待办要么是它的摘要、要么是历史存档，对不上以这里为准。2026-11-15 整理成编号组，按优先级）：⓪ **D 已落地**（2026-12-02，`tools/wda-env.sh`，新会话不必切 Full Access）；① **验机 · adb 验关机闹钟**（唯一阻塞项）：`adb shell pm grant io.github.iosephuschen.weekdayalarm org.codeaurora.permission.POWER_OFF_ALARM` → `adb shell pm check-permission …`；grant 成功就设一条近时闹钟、关机试响；grant 失败或关机不响，就按「系统未开放」处理（具体文案待定，别先改代码）。**同一趟顺带** `adb shell dumpsys package queries | grep -A 40 forceQueryable`，看有没有 `com.qualcomm.qti.poweroffalarm`——这是修 8 处 bug 里 `queries` 包可见性声明那条的真机结论，白天连电脑一并给。② **验机 · 真机验收 v1.27.6（最新，Android 17）**（装 v1.27.6 一次覆盖到当前）：**本版重点**——你是 Android 17，装 v1.27.6（targetSdk 37）验边到边 10 屏 + 返回键行为（真 Android 17 行为）；顺带 v1.27.4 的那四条：设置页未授权时看「未授权」是否出现且不挤、授权后是否消失；帮助页第 2 节第 5 条是新口径；安装包约 2.4 MB（2,439,335 字节）。**本版新增一条**：设 21:47 → 关掉睡前提醒 → 再进来点「其他时间」，滚轮停在 21:47、最后一张卡显示「其他时间 · 21:47」。顺便把 v1.27.2 的备份 / 换机恢复项与 v1.27.1 的开关项一起看：恢复后关机闹钟仍能挂上、关掉开关后关机不响。③ **验机 · 观感与遗留两项**：设置页「响铃」卡末尾那条说明在小屏是否压得住（v1.24.1 遗留观感项）；站内更新能否真的拉起安装器（v1.24.0 遗留，签名口径只在真机有意义）。这两项都要看屏幕，看不到就别改、也不催。④ **验机 · v1.27.4 已带的三处回归**（原写「下一版」，11-17 出包后成立）：修 8 处 bug 里 App 侧三处（提前通知 / 自动停止的降级对齐、远程放假否定内置补班、`queries` 包可见性声明）已随 v1.27.4 到手机，验机项见 `docs/验机清单.md` 的 v1.27.4 节；`queries` 那条与 ① 的 adb 同一趟看。⑤ **README 截图 3 张**（首页上班日 / 设置 / 本月小组件 4×4 或 4×3），用户给图后压到 235 宽、改文件名、更新 alt 与图注。等真机 / 等用户回复的项一律别替他判断。历史验收项集中在 `docs/验机清单.md`（按版本分节），用户明确「最后统一处理」，不催。**工具侧**：`check_refs.py` / `check_holiday_horizon.py` 接在 `release.sh` 与 CI 里，改完文档先跑前者；文档里的 `文件:行号#锚点` 指不准会直接红。**出包闸门会拦三件事**：方案节状态必须先是 `状态：**已批准**`、`> 目标版本：` 那行**只准出现版本号一个数字**、出完包脚本自己改成「已出包 · 批准已作废」。
- **验收**：待真机验的项按版本集中在 `docs/验机清单.md`（每组写「看到什么算过 / 没过」），当前该验哪几组见「下一步」②③；用户明确「最后统一处理」，不催。已通过的结论与 v1.23.33 逐像素证据搬去 `docs/方案存档.md` 的 v1.23.33 节存档，交接条不再复述。
- **欠账**：无。三笔已结清（GitHub 工单 `#4996458`、安全接口读权限、WebDAV 退场）——正文 2026-12-02 移到 `docs/方案存档.md` 的「欠账三笔结清」节，为给 PLAN 腾 20 KB 钩子空间。
- 2027 节假日那笔已由 v1.23.22 还清；`check_holiday_horizon.py` 会在 12 月起把 CI、`release.sh`、`handoff.sh` 一起变红，红的时候直接列「怎么办」四处。2028 年安排预计 2027-11 公布，届时照那四处做。
- **清单**：41 条正文在 `docs/待裁决清单.md`，**状态列只在那份文件改**。已做 24 条、部分已做 0 条、复核不成立 7 条、判定不改 10 条；剩 0 条待裁决，第二次清空。这行数字由 `tools/check_version.py` 校验，和清单对不上直接红。
- **分发链路已换（2026-11-09）**：包在本地出（`tools/fetch-keys.sh` 取密钥 → `tools/release.sh` → `tools/nas.sh put`），CI 只剩单测 + lint，`release:` 提交只是发布边界的标记。改 `.github/workflows/` 需要 `Workflows` 权限，fine-grained 那把已勾上 Read and write，别再为这件事新建 classic。详见 `AGENTS.md` 第七节。**2026-11-29 起 WebDAV 将退场，上面这条链路的取密钥与传包两段会断，按欠账 ③ 处理。**
- **历史已重写（11-13 ~ 11-14，五次）**：651 个提交 SHA 全变，84 tag / Release 保留，tip `f878968`；其他端拉取后 `git fetch && git reset --hard origin/main`。清单与教训见 `docs/方案存档.md`「文档整理 · 2026-11-15」。
- **源码灾备 bundle**：`env/wd-source-<日期>.bundle`，只留最新一份，**只在你说了「刷了吧」才刷**；坏包坑见 `docs/方案存档.md`「文档整理 · 2026-11-15」。
- **别碰**：密钥安全（用户已明确不重视，见 AGENTS.md「密钥只有一把」，别主动提）。**美丑不许凭代码猜**——看不到屏幕就等截图，改出来的东西用户没要求过就是白改（v1.13.3 有过一次）。**「还没保存」弹窗跳帧**是用户 2026-11-07 明确放弃的，别再主动重提。**引导收尾提示的跨页那一半**——v1.23.29 起由 `Hint.next` + 设置页 `showPending` 解决了（提示条会跟着 `finish()` 一起没，所以必须交给目标页说），别再重提「用系统 Toast 兜一下」。**文案里别再出现「通知没开就不会响」，也别再写「闹钟照响」这种没前提的结论**——v1.23.15 修了前半句，v1.23.16 又修了后半句。一句只说一项开关管什么（自启动＝响不响，其余＝怎么响 / 准不准 / 怎么关）。**别再给新装用户预置闹钟**——v1.23.17 起「稍后设置」就是真的没设，任何「为了开箱不空」的兜底都算回退（v0.45.0 删过一次，这次连预置也删了）。**别再为「查权限」另建页面**——v1.23.18 起第 3 页就是权限页，复制一份清单出来，以后加权限要改两处。**那页上「系统读不到」的两行不许改成假勾**：自启动没有 API 可读，写成已开启就是骗人。**别再提「引导页加一页日历」**——2026-11-09 已按 A 方案落地（首页一次性提示）；`AGENTS.md` 第六节两条判据（默认值准不准 / 错了代价大不大）日历都不满足，加页等于把引导页改成功能导览。**引导页的「看过」标记不能再退回「只有点按钮才写」**——v1.23.25 起返回键也写 `onboard_done`（用户实测：「都回到首页了，再打开又弹一遍」）；漏掉的设置由补课卡和设置页「新手引导 · 重看」兜。**补课卡那行的判据不许换回 `onboard_done`**——它区分不了「关掉了引导」和「看过了权限清单」，v1.23.25 就是因为这个，真正点「稍后设置」的人反而看不到那行。**别再让「保存第一条闹钟」直接弹系统通知框**——v1.23.23 那样做过一版，被 v1.23.24 替掉：按「这一项决定什么」排，自启动（响不响）在通知（响了从哪儿关）之前，只在用户走完权限页、回来仍未开时才问（2026-11-10 用户原话）。**别用 `JAVA_TOOL_OPTIONS` 全局掰 `user.home`**——会把 Gradle 守护进程和 debug keystore 一起挪走，只给测试 JVM 传。
- **11-15 ~ 11-17 的 8 笔（都已在 main、不占版本，细节全在 `docs/方案存档.md`，别再翻交接条找）**：文档整理三轮、外部摘要三条复核、docs-only 判据收敛成 `tools/docs-only-re.sh` 一处（`test.sh` 与 CI 都 source 它，别再写第二份）、隐私闸门入口由自动发现取代手工表且只看代码行（注释里提一句不算接了闸门）、死代码清理（删 `WeekGrid` 与 8 个 `Prefs` 死方法）、恢复 `get/setBedtimeLast` 真读真写（v1.27.4 已带，别再当死代码删）。
- **清死代码时别误删的两类**：`day_holiday_bg` / `day_holiday_stroke`（配置备份与老版本回滚要对上名字）、全部 `KEY_*` 常量（迁移要读 + `FrozenKeysTest` 冻结）——lint 的 `UnusedResources` 只剩前两条是预期，不是欠账。


## 当前方案 · 发 v1.27.7（关机闹钟三种授权模式）

> 状态：**已出包 · 批准已作废**
> 出包：2026-12-05 09:20（再出包须重写方案并重新确认）
> 目标版本：335
> 批准：2026-12-05 用户原话「改」

**为什么改**：2026-12-04 在 Redmi Note 12 Turbo（HyperOS 3.0 / Android 15）上实测：vendor 应用在、
`POWER_OFF_ALARM` 仍是 `dangerous`、`pm grant` 能生效，但 `pm list permissions -g -d` 里它落在
**`ungrouped:`** 段。运行时授权框按权限组渲染，没有组就不弹框、不授予、不报错，于是点那一行永远
「没反应」。备用机与主力机（Android 17）一致 → 与 targetSdk 无关。

**链路已验证（2026-12-05 00:42，同一台机器）**：授权后 App 自己发 SET_ALARM，`dumpsys activity
broadcasts` 记录 `caller=io.github…weekdayalarm uid=10308` → `DELIVERED … +2ms` →
`com.qualcomm.qti.poweroffalarm.PowerOffAlarmBroadcastReceiver`，`reason: remote app`，无
Permission Denial。**三种模式在机制上全部成立**，不再是推测。

**本版内容**：
1. **三种授权模式**（用户 2026-12-05 定）：ADB / ROOT / Shizuku，按可用性依次探测。
   - **Shizuku**：装了且服务在跑 → 调 `IPackageManager.grantRuntimePermission`，App 内一键授权。
   - **ROOT**：`su -c pm grant`（仅 root 设备，检测到 `su` 才显示）。
   - **ADB**：兜底，显示完整命令 + 复制按钮，用户自己去电脑上跑。
2. **新增「实验功能」页**（`LabActivity`）：设置 → 更多 → 实验功能 → 管理关机闹钟。
   页内显示：机型支持、授权状态、当前可用模式、总开关、已交给 RTC 的时刻、授权入口。
3. `settings_power_off_ungranted` 由「未授权」改成「需授权」；点行不再静默，弹框说明三条路。
4. 命令只在 `PowerOffAlarm.adbCommand()` 拼一份，弹框 / 实验页 / 帮助页三处引用同一来源。
5. 帮助页、使用说明、README 权限表同步成三种模式的口径。

**改哪些文件**：新增 `LabActivity.java` + `activity_lab.xml` + `PowerGrant.java`（三模式入口）；
`PowerOffAlarm.java`、`SettingsActivity.java`、`activity_more_settings.xml`、`AndroidManifest.xml`、
`strings.xml`、`activity_help.xml`、`使用说明.md`、`README.md`、`SettingsPowerOffTest.java`、
`app/build.gradle`(335 + Shizuku 依赖)、`libs.versions.toml`、`Changelog.java`、
`docs/更新日志.md`、`docs/项目状态.md`、`version.json`。

**依赖**：`dev.rikka.shizuku:api` + `provider`（13.1.5，实测 AAR 共约 31 KB，可忽略）。腾讯镜像已有。

**不做什么**：
- 不删关机闹钟；不 root 用户设备、不写 sysfs、不伪造「已开启」。
- 不改 `supported()` / `granted()` 判据，不动 `sync()` 的广播逻辑与 CANCEL 语义。
- 实验页不做成通用框架（不加开关表、不加第二个实验项）。
- 不动 targetSdk / compileSdk、不碰排程与响铃链路、不改备份格式。

**怎么验**：`wda check` → 全量 → `bash tools/wda release` → `ship` → 推 main 看 CI。
**真机**：未授权时点行弹框说明三条路；实验页能看到当前可用模式；Shizuku 授权后开关能打开。

## 越界表（执行中撞见、但不属于本轮的问题）

**2026-12-03 全量测试 `java.io.EOFException` 是内存不足（只记录，不改脚本）**：跑全量时机器 3 个 Gradle daemon 吃满 11G 内存（free 只剩 540M），测试 JVM 被 OOM 杀掉、Gradle 报 `java.io.EOFException`、0 条结果。`./gradlew --stop` 停掉多余 daemon（free 回升到 3.4G）后重跑，1354/0/3 正常。**不是代码问题，是资源问题**：跑全量前先 `./gradlew --stop` 清 daemon。

**2026-12-03 与 weld 共用 `GRADLE_USER_HOME` → 不能同时构建（用户已确认，2026-12-03 记入 docs/恢复说明.md 第十节）**：`$HOME/toolchain/gradle-home` 两项目共用；`./gradlew --stop` 按 Gradle 版本生效、不分项目，会停掉两边所有 daemon；一个 daemon 同时只跑一个构建。并发会互相打断（`stop command received` / `EOFException`）。**要并发必须给其中一个项目单独的 `GRADLE_USER_HOME`**。判据是内存：可用 <1G 开始互相干扰，4.9G+ 并发也能过。跑全量前 `--stop` 时先确认 weld 没在构建。

**2026-12-03 CI 连红三次：测试漏写 `@Config`（已修，判据换成会自己红的那条）**：targetSdk 升 37 后 `SystemSurfaceNightTest.systemSurfaceFiles_useNightlessTokens`（唯一没写 `@Config` 的方法）跟随 targetSdk 去现拉 API37 构件（248MB），CI 拉不到 → `SocketException`，整类沙箱起不来；**本地永远绿**（缓存里已有 17）。修：该法加 `@Config(sdk = 34)`。**旧判据 `grep -q @Config $f` 只查文件级，一个文件有一处就过**，所以潜伏了一整版——换成 `tools/check_test_config.py`（逐方法，带 `--self-test`），接在 `wda check` / `release.sh` / CI 三处。全过程与三态反向验证见 `docs/方案存档.md`。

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
- **2026-11-30 `handoff.sh` 有 token 却没装 `gh`，「线上」报成未知（2026-12-02 已修）**：
  `tools/handoff.sh` 原来把查 `releases/latest` 整段包在 `command -v gh` 里；本机 `gh` 未安装，
  于是落到「未知（无 token 或网络不通）」。实测 token 可用、`curl` 直查 `api.github.com` 得
  `v1.27.4`——不是网络问题，是脚本只认 `gh` 一个入口。修法：没 `gh` 但 `curl` 与 token 都在时
  直接打 `api.github.com`，仍然只认 `vX.Y.Z` 这种真 tag。
- **2026-12-02 `./gradlew --tests` 跑定向会把「上次测试」基线清掉（只记录，不改脚本）**：
  Gradle 每次跑 `testDebugUnitTest` 都会清空 `app/build/test-results/`，只留这次跑到的类；
  `handoff.sh` 的「上次测试」按 XML 现算，于是定向跑完基线就从 1350 变成那几条（2026-12-02
  实测：反向验证只跑 1 个类，基线变 4 条，补跑全量才恢复）。**日常迭代照旧可以定向**，但那不是
  基线；要可信的基线就跑一次全量。
- **2026-11-30 交接条「1349 条」与 `wda status`「1350 条」对不上（只记录，不改数字）**：
  交接条「做到哪」写的是 v1.27.4 出包当次（11-17）的全量 1349 条，`tools/wda status` 记的
  上次测试是 1350 条。差的那 1 条应是 11-17 之后新增的测试，但没在交接条留痕；**具体是哪条
  未定位**（要跑全量才看得出，跑之前先解决权限档，见交接条「开工」）。发版数字以当次
  `release.sh` 输出为准，交接条那处回不回填等发版时一并定。
