# 移交给 NAS 上的 DSH（2026-11-23）

> **状态**：已生效。2026-11-23 起，本仓库的**唯一写者**是 NAS 上的 DSH（DeepSeek Harness，有 shell、能装包、负责出包与发布）。
> 原来「没有固定主机端、每个会话都是新沙箱」的前提**作废**——NAS 就是固定主机端，沙箱会话降为读者。
> 规则本体只有 `AGENTS.md` 一份，**这里不重抄、也不许另起第二份**；本文只写「换了台机器要改哪几处」。
>
> DSH 特有的三件事在 **§0.5**（权限档要 Full Access、容器重建会清环境、会话日志不算交接文档），先看那一段再往下。

---

## 0. 三件不能弄错的事

1. **只有推到 GitHub 的东西算数。** NAS 本地盘不是备份，断电、误删、容器重建都不赔。
2. **同一时刻只有一个写者。** 现在写者是 NAS；沙箱会话转只读，别两边同时改。
3. **版本号只在 `release:` 提交里动**，出包走 `tools/ship.sh`，别手工拼六步。

---

## 0.5 DSH 专属：先确认这三件事

DSH（DeepSeek Harness）标准模式自带 shell、文件编辑与检索，所以后面各节全部适用。它自己带来的差异只有三条，但每条都能直接卡住出包。

> DSH 目前仍是**开发者预览**（0.2.x-rc），权限档与插件行为都可能变。遇到与本手册不符，以实现为准，
> 并把差异告诉用户——别自己按旧说法绕过权限。

### ① 权限档要 **Full Access**

| 档位 | 能干什么 | 够不够 |
| --- | --- | --- |
| Read Only | 只能看 | **不够**。Gradle 要写 `build/` 和 `~/.gradle`，连单测都跑不了 |
| Workspace Write | 工作区内随便改 | **不够**。`apt-get install`、`/opt/android-sdk`、`/root/.nas_*`、仓库上一级的 `.jks` 全在工作区外 |
| **Full Access** | 容器里全权 | **本项目要这一档**（装包 + 写 `/opt` + 写签名密钥） |

- 签名密钥按 `keystore.properties` 的 `storeFile` 落在**仓库上一级**（`../weekdayalarm-release.jks`），所以「工作区 = 仓库根 + Workspace Write」必然写不进去，`fetch-keys.sh` 会失败。
- 如果坚持只给 Workspace Write：工作区选**仓库的上一级**，并且提前在宿主机装好 JDK 与 SDK，用 `bash tools/setup-env.sh --sdk-dir=<工作区内的路径>`。这条路要多手工几步，非必要不走。

### ② 容器重建 = 环境清零

DSH 多以 Docker 跑，容器内 `/` 不持久：`apt` 装的 JDK、`/opt/android-sdk`（445 MB）、`~/.gradle`（依赖约 700 MB）都会随容器重建消失。

把这四个目录挂到宿主机（`docker-compose` 里加 volume）：

```
/opt/android-sdk      # Android SDK
/root/.gradle         # Gradle 缓存与依赖
/root/.dsh            # DSH 自己的数据
<仓库上一级>          # 仓库 + .jks（宿主目录直接挂，别用 WebDAV 挂载点）
```

- 没挂也死不了：`tools/setup-env.sh` 是幂等的，重建后重跑就把缺的补回来。代价是**首次单测那 6–10 分钟每次都要重付**，SDK 445 MB 也要重下。
- 判断有没有白装：`bash tools/handoff.sh` 的「环境自检」段会列出 JDK / SDK / 凭据 / token 四行。

### ③ 会话日志不是交接文档

DSH 会把每一步写进只追加的会话日志，可回放、可分叉——那是它的可观测性，**不是项目的状态**。换会话、换容器之后能不能接上，只看三份文件：`PLAN.md` 交接条、`docs/项目状态.md`、`git log`。所以每版收尾必须落盘：**文档 + 一次提交**，两样都要。

---

## 1. 代码放哪：先复制到本机盘

**不要在 WebDAV 挂载点或网络共享里直接跑 Gradle。** 文件锁、mtime 精度、权限位三样在这类文件系统上都不可靠，`assembleRelease` 中途失败会留下半截产物，而且慢一个量级。

```bash
git clone https://github.com/IosephusChen/weekday-alarm.git ~/weekday-alarm
cd ~/weekday-alarm && git log -1 --format='%h %s'
```

- 网络不通时用第 9 节的离线包。
- 下文把仓库根记作 `$REPO`，不假定固定路径。

---

## 2. 机器前提：先量，别猜

```bash
uname -m     # 必须 x86_64
free -g      # 建议可用 ≥ 4 GB
df -h ~      # 预留 ≥ 6 GB
id -u        # 0 = root
```

| 量到什么 | 怎么办 |
| --- | --- |
| `aarch64` | **停下**。Android 官方 `build-tools` 只有 linux-x86_64，ARM 上出不了包。可以在 x86_64 容器里跑，或把出包留在别的机器——先告诉用户，别自己找交叉编译 |
| 内存 < 4 GB | `lint` 与全量单测会 OOM。先只跑定向测试，出包前再腾内存 |
| 磁盘 < 6 GB | Gradle 缓存 + SDK 445 MB + 产物，跑一半会撑爆 |

---

## 3. JDK：17–21，推荐 17

```bash
apt-get update && apt-get install -y openjdk-17-jdk unzip curl git python3
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64   # 按实际路径改
java -version                                          # 要 17.x
```

- 范围常量在 `tools/jdk-range.sh`（`JDK_MIN=17` / `JDK_MAX=21`），`setup-env.sh` 与 `release.sh` 共用同一份，别在别处再写一遍。
- **JDK 25 会炸**：全量测试约 500 多条处 `OutOfMemoryError`，报出来像「511 条失败」，其实是环境。2026-11-13 连踩两次。
- 不要用 JDK 8 / 11。

---

## 4. 装 Android SDK 与其余环境

```bash
cd ~/weekday-alarm
bash tools/setup-env.sh
```

它只补缺的：JDK 检查 → git 身份 → `local.properties` → SDK 组件（`platforms;android-36`、`build-tools;36.0.0`、`platform-tools`）→ 一次性跑单测。

- 默认装 `/opt/android-sdk`；**非 root** 要加 `--sdk-dir="$HOME/android-sdk"`，否则写不进去。
- SDK 走腾讯镜像（`mirrors.cloud.tencent.com`），约 445 MB；**首次单测还要下依赖，6–10 分钟**，别中途杀进程。
- 有代理就 `export HTTPS_PROXY=…`，脚本会把代理显式转给 `sdkmanager` 与 Gradle（`sdkmanager` 不读环境变量，这步不做会静默卡十几分钟）。
- 想要「只补环境、不跑测试」：`bash tools/setup-env.sh --no-test`。

---

## 5. 凭据：三条路，按「能不能直接读本机文件」选

这一段是换机器**唯一真正麻烦**的地方。工具链里有 10 个文件按 `/root/...` 找凭据。

### 5.1 能直接读到 NAS 上的 `keys/`（推荐）

共享目录通常就在本机盘上，先定位：

```bash
find / -maxdepth 6 -type d -name weekday-alarm 2>/dev/null | grep -v -e /proc -e /sys
ls <找到的目录>/keys/       # 应有 6 项：.jks / keystore.properties / 恢复包 / 说明 / github-token.txt / 旧 bundle
```

签名材料直接拷（见第 6 节），GitHub token：

```bash
cp <keys>/github-token.txt ~/.github_token && chmod 600 ~/.github_token
```

### 5.2 只能走 WebDAV

```bash
bash tools/set-access.sh \
  --base='https://<域名>:<端口>/dav/<共享名>/weekday-alarm' \
  --user=<账号> --pass='<口令>'
```

两个坑，都踩过：

- **地址要写到 `…/weekday-alarm` 这一层**（下面就是 `keys/`），不是 WebDAV 根。只给根时 `ping` 回 207 是**假成功**、`keys/` 才 404；脚本现在会当场拦下并回滚。
- **在 NAS 自己身上访问公网域名常撞 NAT 回环**：包出不去也回不来。撞了就换局域网 IP，或者干脆走 5.1 直接读文件。
- 共享名含空格 / 中文要百分号编码。

### 5.3 脚本写死 `/root` 怎么办

| 文件 | 认的路径 | 覆盖方式 |
| --- | --- | --- |
| `tools/nas.sh` | `/root/.nas_credentials`、`/root/.nas_url` | `NAS_CREDENTIALS=…`、`NAS_BASE=…` |
| `tools/push.sh` / `push_via_api.py` / `post-push.sh` | `/root/.github_token` | `GITHUB_TOKEN_FILE=…` 或 `GITHUB_TOKEN=…` |
| `tools/handoff.sh` | 直接判 `/root/.github_token` | 无覆盖参数，会误报「token 缺」，知道就行 |

- 容器里默认 root → 什么都不用做。
- 非 root → 三个变量 + 软链最省事：
  ```bash
  export NAS_BASE='…'
  export NAS_CREDENTIALS="$HOME/.nas_credentials"
  export GITHUB_TOKEN_FILE="$HOME/.github_token"
  ```
  也可以把 `$HOME/.nas_credentials` 等软链到 `/root/`（有权限时）。
- **不要为了改这 10 处路径去动脚本**：它们被测试与发版流程依赖，改错了比绕过去贵得多。

---

## 6. 签名材料与指纹

```bash
bash tools/fetch-keys.sh
```

它拉 `keystore.properties` 到仓库根、按里面的 `storeFile` 放 `.jks`、再用 `keytool` 比对指纹。**指纹对不上就停**——用错密钥签的包发出去，全体已装用户必须卸载重装。

- 期望指纹：`d417fb1f…bdb126`（写死在脚本里）。
- 只能读本机文件时，手工等价做法：把 `keystore.properties` 拷到 `$REPO/`，把 `.jks` 拷到 `storeFile` 指的路径（相对仓库根），再 `keytool -list -v -keystore <jks> -storepass <口令> -alias <别名>` 比对。
- `keystore.properties` 与 `*.jks` 都在 `.gitignore` 里，**别用 `git add -f`**。

---

## 7. 自检：三条都要过

```bash
python3 tools/check_version.py    # 十秒确认这棵树自洽（版本、文档、清单、交接条）
bash tools/handoff.sh             # 版本 / 凭据 / 远端差 / 清单 / 下一步，一次看全
./gradlew testDebugUnitTest       # 全绿；条数现算，别背数字
```

- `handoff.sh` 末尾两行最有用：「下一步」是按当前缺什么排好序的。
- 三条都过了再动第一行代码。地基坏了改出来的东西没法判断对错。

---

## 8. 日常改动的流程（照 `AGENTS.md` 第一、三、七节，这里只说顺序）

1. 用户给的是**现象**，不是指令 → 先出方案：改哪个文件、怎么改、碰不碰别处、升不升版、**不做什么**。同步写进 `PLAN.md`，状态 `待确认`。
2. 用户点头 → 状态改 `已批准`，**把他原话抄进批准行**。追加反馈不算批准。
3. 先写守门测试，**在旧代码上跑红**，再改到绿；改完做反向验证（把修复点改回旧写法，必须再红）。
4. `git pull --rebase` → 改 → commit → `bash tools/push.sh`。
5. 收尾落盘：`PLAN.md` + `docs/项目状态.md`，文档 + 提交两样都要。
6. 不顺手的活记进 `PLAN.md` 的越界表，**别顺手改**。

---

## 9. 出包与发布（NAS 端全权负责）

```bash
bash tools/fetch-keys.sh                          # 签名材料 + 验指纹
bash tools/release.sh --check                     # 五处文档 + 全量测试 + lint
bash tools/ship.sh -m "release: vX.Y.Z 一句话"    # 七步：出包→提交→推 main→tag→Release→NAS→核对
bash tools/ship.sh --from=6                       # 断在第 6 步就从那儿续
```

硬门槛，卡住是设计如此：

- `PLAN.md` 必须有 `> 状态：**已批准**`；`> 目标版本：` 那行**只准出现一个数字**，且等于 `build.gradle` 的 `versionCode`。写成 `目标版本：332 / v1.27.4` 会被解析成 `3321274`，白跑一遍。
- `release.sh` 出完包会自己把方案状态改成「已出包 · 批准已作废」，下一版要重写方案。
- 包落在仓库**上一级**目录；`ship.sh` 会传 NAS `apk/` 并核对 MD5。
- tag **逐个传**：`python3 tools/push_via_api.py --tag vX.Y.Z`。别用 `--tags`——本地有个 `archive/v1.47.0-dropped` 指向已不存在的提交，`--tags` 会撞停。
- 推 GitHub 抖动：`push.sh` 自带三次重试；**连着两轮都不通就换 `python3 tools/push_via_api.py`**（走 `api.github.com`、不碰 `github.com`）。别改 `http.version`、别改 `origin`——`origin` 指向 gh-proxy，是只读镜像，推送要用带 token 的 URL（脚本已处理）。
- 发布后核三件：`releases/latest` 是新版本、资产 SHA-256 与本地一致、raw 的 `version.json` 是新版号。

---

## 10. 离线包（GitHub 连不上时）

NAS `env/wd-handover-20261123.bundle`，含全部 87 个 tag：

> 包名里的日期只是标记。生成时的机器时钟可能与用户侧差几天，**别拿包名和提交时间对账**；
> 需要基准就看 `git log -1`——bundle 里的 HEAD 就是打包那一刻的远端 main。

```bash
sha256sum -c wd-handover-20261123.sha256      # 先验完整性
git clone wd-handover-20261123.bundle weekday-alarm
cd weekday-alarm
git remote set-url origin https://github.com/IosephusChen/weekday-alarm.git
git fetch origin && git branch -f main origin/main
```

> 从 bundle clone 出来的 `origin` 指本地文件，不改指 GitHub 的话 `push.sh` 第一步就报「看不懂 remote 地址」。

---

## 11. 交接时的状态（2026-11-23）

- **v1.27.4 / 332 已出包、已发布**（Release #447327163，2,439,335 字节 / MD5 `1327c5774b06cd8eeb172885c4de45ea`），全量 1349 条 / 0 失败 / 3 跳过，lint 0 error。
- 「欠账」段已清零（GitHub 工单 `#4996458` 已解决：旧 SHA 现返 422）。
- **待办只认 `PLAN.md` 交接条「下一步」那一行**：①~⑤ 全部是真机验机项，等用户给结果。代码侧没有待办。
- 别自己找活，也别替用户判断「等真机」的项。

---

## 12. 禁区

- 看不到屏幕就不改 UI / 文案观感；美丑不许凭代码猜。
- 凭据、地址、口令、个人邮箱一个字不进仓库——`tools/check_privacy.py` 在每次 push 前会拦。
- 规则只有 `AGENTS.md` 一份，别复制第二份、别造 `.cursorrules` 之类空壳。
- 不 force push、不删 tag / Release、不在功能提交里顺手升 `versionCode`。
- `docs/新会话提示词.md` 是给临时沙箱会话的，NAS 端不用它。
- 灾备 bundle **只在用户说「刷了吧」时才刷新**。

---

## 附录 A：第一次开工，把这段直接帖给 DSH

```text
你是这个仓库的唯一写者，接手 Android 项目「打工人闹钟」（Java，GitHub: IosephusChen/weekday-alarm）。
先读仓库根的 docs/移交给NAS-Agent.md——尤其 §0.5（DSH 的权限档、容器持久化）和第 1–7 节，再读
AGENTS.md（纪律）和 PLAN.md 交接条「下一步」。这三份之外的待办一律不算。

DSH 侧先确认：
- 权限档给 Full Access（要 apt 装包、写 /opt/android-sdk、写仓库上一级的 .jks）；Workspace Write 会卡在装环境。
- 工作区选仓库根；Gradle 不要在网络共享/WebDAV 挂载点上跑。
- 容器若重建，重跑 bash tools/setup-env.sh 补齐（幂等），别手工装。

硬规矩摘要：
- 用户给的是现象不是指令；先出方案（改哪、怎么改、碰不碰别处、升不升版、不做什么），写进 PLAN.md 待确认，点头才动代码。
- 版本号只在 release: 提交里动；出包走 tools/ship.sh，别手工拼步骤。
- 一处改动配一处反向验证：守门测试先能在旧代码上跑红。
- 看不到屏幕就不改 UI 和文案观感；美丑不许凭代码猜。
- 凭据、地址、口令、个人邮箱不进仓库；只有推到 GitHub 的东西算数。
- 规则只有 AGENTS.md 一份，不要另写第二份。

现在的状态：v1.27.4 / 332 已发布，代码侧没有待办；交接条「下一步」①~⑤ 全是真机验机项，等用户给结果，
别替他判断，也别自己找活。

开工第一条命令：
git clone https://github.com/IosephusChen/weekday-alarm.git && cd weekday-alarm
bash tools/setup-env.sh          # 补 JDK 检查 / git 身份 / local.properties / Android SDK，最后跑一遍单测
bash tools/fetch-keys.sh         # 取签名材料并核指纹（出包才需要，但先验通）
python3 tools/check_version.py && bash tools/handoff.sh
```

