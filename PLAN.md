# 当前方案

## 交接条（换会话先读这几行，其余不用）

- **做到哪**：**v1.27.4 / 332 已出包、已发布**（2026-11-17，Release #447327163）：睡前提醒记住上次时刻（关闭态进来点「其他时间」，滚轮停在上次设的时刻，不再固定回 22:00），2,439,335 字节 / MD5 `1327c5774b06cd8eeb172885c4de45ea`，全量 **1349 条 / 0 失败 / 3 跳过**，lint 0 error。上一版 **v1.27.3 / 331**（Release #444942544）2,439,717 字节 / MD5 `4c5a87dd1337f7bc327086306b120fea`；**v1.27.2 / 330**（Release #444796961）2,980,489 字节 / MD5 `2e17c0dd53d7485f56d4f005b6c6c2cb`。三版的 Release 号与安装包明细在 `docs/项目状态.md` 第 1 节，别在这里抄第二份。2026-11-15 修的 8 处 bug（工具 5 + 核心 3）与交接流程优化已随本版到了手机，App 侧三处（降级对齐 / 远程放假否定内置补班 / `queries` 可见性）的回归验机见「下一步」④。**2026-11-30 只动了工具链，没动 App 代码、没占版本**：WebDAV 退场（`fetch-keys` 默认走本地 `~/keys`、`ship` 第 6 步可跳、`handoff` 把 NAS 降级）、新增 `tools/wda` 统一入口、装 20 KB 提交钩子、`AGENTS.md` 504→313 行。三次改动都记在 `docs/方案存档.md` 的 2026-11-30 三节里。**2026-12-02**：D 方案已批准并落地——构建缓存自愈到工作区（`tools/wda-env.sh`），新会话不必再切 Full Access；冷启动全量 **1350/0/3**、反向验证红 1 条（lock file）。同日 CI 因 Maven Central 限流（429）连红三次，改走腾讯镜像后两个 job 绿（`002578f`）。**2026-12-02 tidy 瘦身**：AGENTS.md 314→120 行（细节移 `docs/协作细节.md`）、删死脚本 `tools/load-access.sh`、两节归档进方案存档；不占版本、未出包。
- **开工**：**2026-11-23 起开发端已移交 NAS 上的 DSH**（DeepSeek Harness，有 shell、能装包、负责出包与发布），那边照 `docs/移交给NAS-Agent.md` 开工（先看 §0.5 的权限档与容器持久化，再看 `/root` 硬编码、NAT 回环、x86_64 三处换机器的坑）；下面这套沙箱三步只给**临时会话**用。`/workspace` 保留与否**两种都出现过**（11-14 实测保留、11-15 换回 WorkBuddy 时被一起清空）；`/root` 与 `/opt` 每次都清。**别赌哪种**。三步，顺序别换：
  ① 先判 `/workspace/weekday-alarm/.git`：在就 `git checkout main && git pull --rebase`，不在才 `git clone https://gh-proxy.com/https://github.com/IosephusChen/weekday-alarm.git`；然后 `cd weekday-alarm && bash tools/setup-env.sh`（补 JDK 检查、身份、local.properties、Android SDK，最后跑单测，只补缺的，实测 18.2 秒装完 SDK）。直连 github.com 会卡死，别试。
  ② 凭据：env 有 `NAS_USER` / `NAS_PASS` 时 `setup-env.sh` 自动落盘；没注入（11-15 换回 WorkBuddy 实测 env 为空、`NAS_BASE` 未注入、`gh` 未登录）就向用户要齐账号 / 密码 / 地址三样、一次给全：`bash tools/set-access.sh --base=<…/weekday-alarm> --user=U --pass=P`。GitHub PAT 从 NAS `keys/github-token.txt` 取回，签名材料只在出包时 `tools/fetch-keys.sh`。**`NAS_BASE` 要写到下面有 `keys/` 的那一层**，共享名含中文 / 空格要 URL 编码；只给 WebDAV 根时 `ping` 回 207 是**假成功**、`keys/` 才 404，`set-access.sh` 的 `ping-keys` 会当场拦下并回滚。完整写法见 `docs/新会话提示词.md`。
  ③ `bash tools/wda status`（就是 `tools/handoff.sh`）：HEAD、远端差、版本、凭据与签名密钥在不在、清单进度、本交接条、上次测试一次看全；末尾按「当前缺什么」排好序给「下一步」。不用再翻三个文件。**本机环境已就绪**（JDK 20 在 `~/jdk`、SDK 在 `~/android-sdk`、token 在 `~/.github_token`、签名材料在 `~/keys`），新会话不用再装；**DSH 权限档不必给 Full Access**（2026-12-02 起构建缓存在工作区，`tools/wda-env.sh` 自愈；Workspace Write 够用）；其余子命令 `check` / `test` / `release` / `ship` / `push` 见 `bash tools/wda help`。**跑构建前先 `chmod -R u+rwX .` 并 `export LANG=C.utf8`**，否则会撞上 fnOS 权限位那个坑（见越界表 2026-11-30 那三条）。 纯 git 操作（`status`/`log`/`show`）在这块盘上会报 `dubious ownership`，在命令前加 `git -c safe.directory=/vol1/1000/weekday-alarm …`。
- **下一步**（**待办只认这一行**：handoff.sh 无阻塞项时也是指回这里；别处的待办要么是它的摘要、要么是历史存档，对不上以这里为准。2026-11-15 整理成编号组，按优先级）：⓪ **D 已落地**（2026-12-02，`tools/wda-env.sh`，新会话不必切 Full Access）；① **验机 · adb 验关机闹钟**（唯一阻塞项）：`adb shell pm grant io.github.iosephuschen.weekdayalarm org.codeaurora.permission.POWER_OFF_ALARM` → `adb shell pm check-permission …`；grant 成功就设一条近时闹钟、关机试响；grant 失败或关机不响，就按「系统未开放」处理（具体文案待定，别先改代码）。**同一趟顺带** `adb shell dumpsys package queries | grep -A 40 forceQueryable`，看有没有 `com.qualcomm.qti.poweroffalarm`——这是修 8 处 bug 里 `queries` 包可见性声明那条的真机结论，白天连电脑一并给。② **验机 · 真机验收 v1.27.4**（装最新版一次覆盖 v1.27.3 那四条）：设置页未授权时看「未授权」是否出现且不挤、授权后是否消失；帮助页第 2 节第 5 条是新口径；安装包约 2.4 MB（2,439,335 字节）。**本版新增一条**：设 21:47 → 关掉睡前提醒 → 再进来点「其他时间」，滚轮停在 21:47、最后一张卡显示「其他时间 · 21:47」。顺便把 v1.27.2 的备份 / 换机恢复项与 v1.27.1 的开关项一起看：恢复后关机闹钟仍能挂上、关掉开关后关机不响。③ **验机 · 观感与遗留两项**：设置页「响铃」卡末尾那条说明在小屏是否压得住（v1.24.1 遗留观感项）；站内更新能否真的拉起安装器（v1.24.0 遗留，签名口径只在真机有意义）。这两项都要看屏幕，看不到就别改、也不催。④ **验机 · v1.27.4 已带的三处回归**（原写「下一版」，11-17 出包后成立）：修 8 处 bug 里 App 侧三处（提前通知 / 自动停止的降级对齐、远程放假否定内置补班、`queries` 包可见性声明）已随 v1.27.4 到手机，验机项见 `docs/验机清单.md` 的 v1.27.4 节；`queries` 那条与 ① 的 adb 同一趟看。⑤ **README 截图 3 张**（首页上班日 / 设置 / 本月小组件 4×4 或 4×3），用户给图后压到 235 宽、改文件名、更新 alt 与图注。等真机 / 等用户回复的项一律别替他判断。历史验收项集中在 `docs/验机清单.md`（按版本分节），用户明确「最后统一处理」，不催。**工具侧**：`check_refs.py` / `check_holiday_horizon.py` 接在 `release.sh` 与 CI 里，改完文档先跑前者；文档里的 `文件:行号#锚点` 指不准会直接红。**出包闸门会拦三件事**：方案节状态必须先是 `状态：**已批准**`、`> 目标版本：` 那行**只准出现版本号一个数字**、出完包脚本自己改成「已出包 · 批准已作废」。
- **验收**：待真机验的项按版本集中在 `docs/验机清单.md`（每组写「看到什么算过 / 没过」），当前该验哪几组见「下一步」②③；用户明确「最后统一处理」，不催。已通过的结论与 v1.23.33 逐像素证据搬去 `docs/方案存档.md` 的 v1.23.33 节存档，交接条不再复述。
- **欠账**：无。三笔已结清（GitHub 工单 `#4996458`、安全接口读权限、WebDAV 退场）——正文 2026-12-02 移到 `docs/方案存档.md` 的「欠账三笔结清」节，为给 PLAN 腾 20 KB 钩子空间。
- 2027 节假日那笔已由 v1.23.22 还清；`check_holiday_horizon.py` 会在 12 月起把 CI、`release.sh`、`handoff.sh` 一起变红，红的时候直接列「怎么办」四处。2028 年安排预计 2027-11 公布，届时照那四处做。
- **清单**：41 条正文在 `docs/待裁决清单.md`，**状态列只在那份文件改**。已做 24 条、部分已做 0 条、复核不成立 7 条、判定不改 10 条；剩 0 条待裁决，第二次清空。这行数字由 `tools/check_version.py` 校验，和清单对不上直接红。
- **分发链路已换（2026-11-09）**：包在本地出（`tools/fetch-keys.sh` 取密钥 → `tools/release.sh` → `tools/nas.sh put`），CI 只剩单测 + lint，`release:` 提交只是发布边界的标记。改 `.github/workflows/` 需要 `Workflows` 权限，fine-grained 那把已勾上 Read and write，别再为这件事新建 classic。详见 `AGENTS.md` 第七节。**2026-11-29 起 WebDAV 将退场，上面这条链路的取密钥与传包两段会断，按欠账 ③ 处理。**
- **历史已重写（11-13 ~ 11-14，共五次）**：全部 651 个提交的 SHA 都变了，邮箱归一、NAS 口令 / 账号 / 地址、调试密钥从历史移除；84 tag / Release 全保留，最终 tip `f878968`。**其他端拉取后要 `git fetch && git reset --hard origin/main`**。GitHub 侧的旧对象已于 2026-11-17 由 Support 清理（旧 SHA 现返 422，见「欠账」①）。五次的提交数 / tip / tag 清单与「rewrite 前先 `rev-list --count` 比对远端」那条教训，见 `docs/方案存档.md` 的「文档整理 · 2026-11-15」节。
- **源码灾备 bundle**：NAS `env/wd-source-<日期>.bundle`，`git bundle create … --all`，**只保留最新一份**，封版或动历史前刷新；最新 `wd-source-20261114.bundle` 9,443,103 字节 / MD5 `15b56186a6627ff5fe94b419bf1b05e5`（84 tag + 734 提交，已取回核过 MD5 并 `git clone --mirror` 验过）。三个静默坏包坑与规避见 `docs/方案存档.md` 的「文档整理 · 2026-11-15」节，**只在你说了「刷了吧」才刷**。
- **别碰**：密钥安全（用户已明确不重视，见 AGENTS.md「密钥只有一把」，别主动提）。**美丑不许凭代码猜**——看不到屏幕就等截图，改出来的东西用户没要求过就是白改（v1.13.3 有过一次）。**「还没保存」弹窗跳帧**是用户 2026-11-07 明确放弃的，别再主动重提。**引导收尾提示的跨页那一半**——v1.23.29 起由 `Hint.next` + 设置页 `showPending` 解决了（提示条会跟着 `finish()` 一起没，所以必须交给目标页说），别再重提「用系统 Toast 兜一下」。**文案里别再出现「通知没开就不会响」，也别再写「闹钟照响」这种没前提的结论**——v1.23.15 修了前半句，v1.23.16 又修了后半句。一句只说一项开关管什么（自启动＝响不响，其余＝怎么响 / 准不准 / 怎么关）。**别再给新装用户预置闹钟**——v1.23.17 起「稍后设置」就是真的没设，任何「为了开箱不空」的兜底都算回退（v0.45.0 删过一次，这次连预置也删了）。**别再为「查权限」另建页面**——v1.23.18 起第 3 页就是权限页，复制一份清单出来，以后加权限要改两处。**那页上「系统读不到」的两行不许改成假勾**：自启动没有 API 可读，写成已开启就是骗人。**别再提「引导页加一页日历」**——2026-11-09 已按 A 方案落地（首页一次性提示）；`AGENTS.md` 第六节两条判据（默认值准不准 / 错了代价大不大）日历都不满足，加页等于把引导页改成功能导览。**引导页的「看过」标记不能再退回「只有点按钮才写」**——v1.23.25 起返回键也写 `onboard_done`（用户实测：「都回到首页了，再打开又弹一遍」）；漏掉的设置由补课卡和设置页「新手引导 · 重看」兜。**补课卡那行的判据不许换回 `onboard_done`**——它区分不了「关掉了引导」和「看过了权限清单」，v1.23.25 就是因为这个，真正点「稍后设置」的人反而看不到那行。**别再让「保存第一条闹钟」直接弹系统通知框**——v1.23.23 那样做过一版，被 v1.23.24 替掉：按「这一项决定什么」排，自启动（响不响）在通知（响了从哪儿关）之前，只在用户走完权限页、回来仍未开时才问（2026-11-10 用户原话）。**别用 `JAVA_TOOL_OPTIONS` 全局掰 `user.home`**——会把 Gradle 守护进程和 debug keystore 一起挪走，只给测试 JVM 传。
- **11-15 ~ 11-17 的 8 笔（都已在 main、不占版本，细节全在 `docs/方案存档.md`，别再翻交接条找）**：文档整理三轮、外部摘要三条复核、docs-only 判据收敛成 `tools/docs-only-re.sh` 一处（`test.sh` 与 CI 都 source 它，别再写第二份）、隐私闸门入口由自动发现取代手工表且只看代码行（注释里提一句不算接了闸门）、死代码清理（删 `WeekGrid` 与 8 个 `Prefs` 死方法）、恢复 `get/setBedtimeLast` 真读真写（v1.27.4 已带，别再当死代码删）。
- **清死代码时别误删的两类**：`day_holiday_bg` / `day_holiday_stroke`（配置备份与老版本回滚要对上名字）、全部 `KEY_*` 常量（迁移要读 + `FrozenKeysTest` 冻结）——lint 的 `UnusedResources` 只剩前两条是预期，不是欠账。


## 当前方案 · 工具链全升最新稳定（待确认）

> 状态：**已批准**
> 目标版本：332（不升版本）
> 批准：2026-12-02 用户原话「改吧」（此前选定 JDK 走 A＝25）

**目标**：Gradle / AGP / JDK / Robolectric 全部升到各自最新稳定版。已实测确认版本与迁移点。

| 组件 | 当前 | 升到 | 依据 |
|---|---|---|---|
| Gradle wrapper | 8.14.3 | **9.9.3** | 9.x 最新稳定 |
| AGP | 8.13.2 | **9.5.3** | 9.x 最新稳定；Robolectric 兼容表要求 AGP 9.5.0+Gradle 9.8.2 |
| JDK | 20 | **25** | 用户选 A；Gradle 9.9.3 支持 17–27，本机可下 25（141MB），26/27 镜像无包 |
| Robolectric | 4.18 | **4.18.1** | 4.19 仅 beta；4.18 已支持 API37/AGP9 |
| appcompat/material/junit/json/androidx.test.core | 已最新 | 不变 | 均各自最新稳定 |
| compileSdk 36 / targetSdk 34 / minSdk 26 | — | 不变 | SDK37 源里没有；targetSdk 动它需真机验收，单列 |

**改哪些文件**：
1. `gradle/wrapper/gradle-wrapper.properties`：`distributionUrl` → `gradle-9.9.3-bin.zip`，`distributionSha256Sum` 换成 9.9.3 官方值（现值和注释里「8.14.3 / 137MB」一并改）。
2. `gradle/libs.versions.toml`：`agp = "9.5.3"`、`robolectric = "4.18.1"`。
3. `tools/jdk-range.sh`：`JDK_MIN=17 JDK_MAX=21` → **17/25**，并改注释（现注释「Gradle 8.14.3 支持 17–24、JDK25 会 OOM」已过时）。
4. `tools/setup-env.sh`：`mise install java@temurin-21` → `25`；候选清单加 `~/jdk`（25）优先。
5. `tools/release.sh`：JDK 闸门提示语「Gradle 8.14.3 支持 17~24」改 9.9.3/25。
6. `.github/workflows/android.yml`：`Set up JDK 17` → **21**（Robolectric 4.18 跑 API36 要 21；CI 与本地一致才验得到真机环境）。**改它需 Workflows 权限，已确认那把 PAT 有。**
7. 文档版本硬编码：`README.md:160-161`、`docs/恢复说明.md:164/210/237/241`、`docs/移交给NAS-Agent.md:216/243` 里的「Gradle 8.14.3 / AGP 8.13.2 / JDK 20 / JDK25 会炸」按新版本更新。
8. `AGENTS.md` 第三节若有版本口径，一并同步（待执行时 grep 确认）。

**迁移风险点（已逐条查本项目现状）**：
- 旧 variant API（`applicationVariants` 等）：**grep 为空，没用**，少一大块。
- Kotlin：**纯 Java，无 .kt**，AGP9 built-in Kotlin 变更不影响。
- 要实跑确认三处：① `test { manifest.srcFile }`（AGP 8.12+ 单测清单修复）升 9 后 `BootReceiverTest` 5 条是否仍绿；② `buildFeatures{buildConfig true}`；③ `android.newDsl` 默认转 true（本项目未用旧 DSL，理论兼容）。
- `gradle.properties` 新增开关：视 AGP9 报错再决定是否加 `android.newDsl` 等 opt-out，**先不加**。

**不做什么**：
- 不动 App 业务代码与测试断言（只用新工具链跑一遍，红了再按「先红再绿」单独修）。
- 不动 compileSdk 36 / targetSdk 34 / minSdk 26（升 targetSdk 是另一件事，要真机验收）。
- 不升 4.19-beta（预发布不算「稳定」）。
- 不升 versionCode / 不出包（纯工具链，不占版本；若全绿也只是工程提交）。

**怎么验**：`wda check` 三绿 → 全量 **1350/0/3** → lint 0 error → 推 main 看 CI 两 job 绿。

**结果（`9276e13`）**：全绿落地。全量 1350/0/3（JDK25 旧 OOM 未复现、BootReceiverTest 6 条全过）；lint 初报 2 条 AGP9 新 `ThreadConstraint`（BedtimeReceiver/PreNoticeReceiver 后台线程调 `Widgets.updateAll`），按「彻底」改成刷组件回主线程（重排留后台），反向验证去掉修复即红 1 条、还原绿；最终 lint 0。JDK 装工作区 `.toolchain/jdk25`（沙箱写不进共享 `~/jdk`），`wda-env` 优先、`.gitignore` 排除。CI 用 21（本地目标 25，21 是能跑全量的官方下界）。

## 越界表（执行中撞见、但不属于本轮的问题）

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
