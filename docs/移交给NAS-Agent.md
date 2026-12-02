# 移交给 NAS 上的 DSH（2026-11-23）

> **状态**：已生效，**交接已完成**（2026-11-30：环境按本文搭好，WebDAV 已退场、§13 的三处脚本改完）。本文留作存档与换机参考，日常开工读 `AGENTS.md` + `PLAN.md` 就够，不必通读本文。
> 2026-11-23 起，本仓库的**唯一写者**是这台飞牛 NAS 上应用中心安装的 DSH（DeepSeek Harness，**FPK 包**，有 shell 与文件编辑；**是否 root、能不能装系统包取决于封装，别假设**）。
> 原来「没有固定主机端、每个会话都是新沙箱」的前提**作废**——NAS 就是固定主机端，沙箱会话降为读者。
> 规则本体只有 `AGENTS.md` 一份，**这里不重抄、也不许另起第二份**；本文只写「换了台机器要改哪几处」。
>
> DSH 特有的六件事在 **§0.5**（先体检；Full Access ≠ root；环境装 `$HOME`；共享目录不放凭据；环境变量绕 `/root`；入口等于一个主机 shell），先看那一段再往下。

---

## 0. 三件不能弄错的事

1. **只有推到 GitHub 的东西算数。** NAS 本地盘不是备份，断电、误删、应用重装都不赔。
2. **同一时刻只有一个写者。** 现在写者是 NAS；沙箱会话转只读，别两边同时改。
3. **版本号只在 `release:` 提交里动**，出包走 `tools/ship.sh`，别手工拼六步。

---

## 0.5 飞牛 FPK 版 DSH：先体检，再决定怎么装环境

你在飞牛应用中心装的是 **FPK 应用包**，不是自己 `docker run` 起来的容器。这一点推翻了「容器内是 root、`/` 不持久」这套常见假设，后面每一步都受影响。

飞牛上的 DSH 都是社区封装（DeepSeek 只发 npm 包，不发 FPK），已知至少三四种，关键差异全在命门上：

| 差异 | 后果 |
| --- | --- |
| 运行身份：有的 `run-as: package`（专用非 root 用户），有的 root | 非 root 时 `/root`、`/opt`、`apt-get` 全都不可用 |
| 工作区：`@appshare/workspace`、`@appdata/dsh/...` 或用户自选目录 | 决定代码放哪、Gradle 能不能跑 |
| 数据目录：`@appdata/<appname>` 或 `TRIM_PKGVAR` | 升级 / 卸载应用会不会丢环境 |
| 架构：x86 / arm 分包 | ARM 出不了 Android 包 |

**所以第一条命令不是 clone，是体检。** 结果先贴给用户，别自己猜：

```bash
whoami; id; echo "HOME=$HOME"; uname -m; pwd
sudo -n true 2>&1 | head -1                  # 有没有免密 sudo（报 password 就是没有）
touch "$HOME/.wtest" && echo "HOME 可写" && rm -f "$HOME/.wtest"
command -v java git python3 node
free -g | head -2; df -h "$HOME" | tail -1
findmnt -T . | tail -1                       # 工作区是不是网络挂载
```

| 量到什么 | 结论 |
| --- | --- |
| `uid=0` | root 运行，第 3–5 节可以照原样走 |
| `uid≠0`，`sudo` 通 | 能装系统包，但**别装**，仍走下面的无 root 路线（见 ②） |
| `uid≠0`，无 sudo | **这才是 FPK 的常见情况**，必须走无 root 路线：JDK 与 SDK 全装 `$HOME`，凭据用环境变量绕开 `/root` |
| `aarch64` | **停下**。Android `build-tools` 只有 linux-x86_64，ARM 上出不了包，先告诉用户 |

> 三四种封装的目录布局不一样，手册里凡是出现具体路径的地方都只作示例，**以体检结果为准**。

> DSH 目前仍是**开发者预览**（0.2.x-rc），权限档与插件行为都可能变。遇到与本手册不符，以实现为准，
> 并把差异告诉用户——别自己按旧说法绕过权限。

### ① Full Access 是权限档，不等于 root

| 档位 | 实际含义 | 够不够 |
| --- | --- | --- |
| Read Only | 只读 | **不够**。Gradle 要写 `build/` 与 `~/.gradle`，连单测都跑不了 |
| Workspace Write | 只能写工作区 | **不够**。签名密钥要落在仓库上一级 |
| **Full Access** | 该进程身份下的全权 | **要这一档**，但它**不会**给你 root |

- 若 DSH 以专用非 root 用户运行（FPK 常见），Full Access 也只到这个用户的权限边界：`/opt`、`/root`、`apt-get` 依旧不行。**别把「已开 Full Access」当成「能装系统包」。**
- 签名密钥按 `keystore.properties` 的 `storeFile` 落在**仓库上一级**（`../weekdayalarm-release.jks`），所以工作区选**仓库的上一级**，别只选仓库根——否则 `fetch-keys.sh` 写不进去。
- 工作区里也**不要**放凭据与 `.jks`，理由见 ③。

### ② 别把环境装进系统路径

FPK 跑的是宿主机上的原生进程（Node 运行时由 fnOS 提供，如 `/var/apps/nodejs_v24`），`/` 是真实磁盘，**没有「容器重建」这回事**，不用挂 volume。

但反过来有个新风险：**往 `/opt`、`/usr/lib/jvm` 里装东西，会被系统升级覆盖，也污染 NAS 本体。** 全部装到 `$HOME` 下：

```
$HOME/jdk            # JDK 17 或 21
$HOME/android-sdk    # SDK，445 MB
$HOME/.gradle        # 依赖缓存，约 700 MB
$REPO                # 仓库（工作区）
```

- 这些在数据卷上，应用升级不丢；飞牛卸载应用也保留 `@appdata`（官方行为），想彻底清要手动删。
- 代价是**每个新 shell 都要有 `JAVA_HOME`**。写进 `~/.bashrc`，别指望 DSH 会话之间继承环境变量。
- 升级 FPK 前先 `git status` + push：应用目录会被新版覆盖，`@appdata` 不会，但别拿这个赌。

### ③ 工作区在共享目录：代码可以放，凭据不行

多数封装把工作目录设成共享目录（`@appshare/workspace` 或「共享文件夹 / dsh / workspace」），**所有飞牛账号在文件管理器里都能看到**。

- 代码放那里没问题：`@appshare` 是本机 btrfs 子卷，不是网络挂载，Gradle 能跑。
- **凭据、`.jks`、`keystore.properties` 一律不许放共享目录**——那等于把签名私钥和 GitHub token 摊给所有账号。放 `$HOME`，`chmod 600`。
- 先确认到底是不是网络挂载：`findmnt -T <工作区>`。`FSTYPE` 是 `cifs` / `nfs` 就**不能**在里面跑 Gradle（文件锁与 mtime 不可靠）；是 `btrfs` / `ext4` 才行。

### ④ 三个环境变量是硬需求，不是可选

工具链里有 10 个文件按 `/root/...` 找东西。非 root 下必须这样绕：

| 文件 | 默认路径 | 覆盖 |
| --- | --- | --- |
| `tools/nas.sh` | `/root/.nas_url`、`/root/.nas_credentials` | `NAS_BASE=…`、`NAS_CREDENTIALS=…` |
| `tools/set-access.sh` | 写 `/root/.nas_url`、`/root/.nas_credentials` | `NAS_URL_FILE=…`、`NAS_CREDENTIALS=…` |
| `tools/push.sh`、`post-push.sh`、`push_via_api.py`、`publish_release.py` | `/root/.github_token` | `GITHUB_TOKEN_FILE=…` 或 `GITHUB_TOKEN=…` |
| `tools/handoff.sh` | `/root/.github_token` | 只认 `GITHUB_TOKEN` / `GH_TOKEN` 环境变量，**不认** `GITHUB_TOKEN_FILE` |
| `tools/setup-env.sh` | `/root/.sdkman`、`/root/.local/share/mise` 找 JDK | 先 `export JAVA_HOME`，它第一顺位就用（见 §3） |
| `tools/release.sh` | 同上，JDK 闸门只在版本越界时才扫 `/root` | `export JAVA_HOME` 在范围内就直接跳过那段 |

一条命令搞定，写进 `~/.bashrc`：

```bash
export NAS_BASE='https://<域名>:<端口>/dav/<共享名>/weekday-alarm'
export NAS_URL_FILE="$HOME/.nas_url"
export NAS_CREDENTIALS="$HOME/.nas_credentials"
export GITHUB_TOKEN_FILE="$HOME/.github_token"
export GITHUB_TOKEN="$(cat "$HOME/.github_token")"   # handoff.sh 与 ship.sh 只认这个
export JAVA_HOME="$HOME/jdk"
export PATH="$JAVA_HOME/bin:$HOME/android-sdk/platform-tools:$PATH"
```

**不要为了这 10 处去改脚本**：它们被守门测试和发版流程依赖，改错比绕过去贵得多。

### ⑤ 入口等价于一个主机 shell

DSH 能执行命令、读写文件，飞牛网关把它的 Web UI 暴露出来，等于给你一台能跑命令的机器开了个网页入口。

- 只给管理员用是对的（多数封装用 `allUsers: false` 或 `X-Trim-Isadmin` 拦普通账号），**别改成所有用户可见**。
- 别把网关入口直接映射到公网而不加飞牛自身的登录态；要外网用就走飞牛的反代 + SSO。
- DSH 侧切到高权限档后，AI 可以不经确认执行命令。这是它的设计，用之前自己清楚。

### ⑥ 会话日志不是交接文档

DSH 会把每一步写进只追加的会话日志，可回放、可分叉——那是它的可观测性，**不是项目的状态**。换会话、重装应用之后能不能接上，只看三份文件：`PLAN.md` 交接条、`docs/项目状态.md`、`git log`。所以每版收尾必须落盘：**文档 + 一次提交**，两样都要。

---

## 0.6 这个仓库在 GitHub 上是**公开**的，发布链路也全在 GitHub

`https://github.com/IosephusChen/weekday-alarm` 是 **public 仓库**（MIT 许可，任何人可看、可 clone、可 fork）。
这句话决定两件事：**提交即公开**，以及**发版必须走到 Release 才算完**。

### ① 提交即公开：凭据一个字都不能进仓库

- 仓库历史、每个提交的 diff、每个 tag、每个 Release、每个 Issue 都是公开的。**没有"先提交、回头删"这条路**——删掉也留在历史里。
- 这个项目**已经为泄漏付过一次代价**：2026-11-13 ~ 11-14 连续重写五次历史，全部 651 个提交 SHA 变更、当时 84 个 tag 逐个重建（现为 87 个），就是为了把 NAS 账号/口令/地址、个人邮箱、调试密钥从历史里挖掉。别再让它发生第二次。
- 三道闸门都在这条链上，别绕：
  - `tools/check_privacy.py`——`push.sh` 每次推之前自动跑，命中就拒推（exit 4），远端不动。
  - `.gitignore` 已整目录忽略 `keys/`、`env/`、`apk/`、`START-HERE.md`。**永远不要 `git add -f`**，也不许删这几条规则。
  - GitHub 的 secret scanning + push protection 已开启。真推上去会被拦，但被拦本身就是一次事故记录。
- 具体不许出现在任何被提交文件里的：NAS 账号/口令/地址、GitHub token、`.jks` 口令、个人邮箱、真实姓名。文档里要举例就用 `<占位符>`。

### ② 发版 = tag + Release + 资产 + `version.json`，缺一环用户就收不到

App 内「检查更新」不查 API，读的是仓库根的 **`version.json`**（jsDelivr + raw 双源取高），
里面的 `apk` 字段指向 `releases/download/vX.Y.Z/weekday-alarm-X.Y.Z.apk`。所以：

| 环节 | 少了会怎样 |
| --- | --- |
| `tag vX.Y.Z` | Release 没有挂载点，下载 URL 404 |
| GitHub Release（带 apk + mapping） | `version.json` 里的下载地址 404 |
| `version.json` 推到 main | 已装用户**永远收不到**更新提示，包只在自己手机里 |
| 资产名与 `version.json` 里的 URL 完全一致 | 同上，404 |

`tools/ship.sh` 的七步就是按这个顺序编排的，**别手工拼**。发布后核三件：`releases/latest` 指向新 tag、资产 SHA-256 与本地一致、raw 上 `version.json` 是新版号。

### ③ 已经发出去的东西不能回收

- **不 force push、不删 tag、不删 Release、不删历史提交。** 87 个 tag 是用户的升级路径，删一个就有一批人卡在旧版且收不到更新。
- 发布错了只能**往前修**：发下一个 patch 版本，在 Release 正文里说明。别改旧 Release 的资产。
- 国内访问 `github.com` 会卡（这也是 `push.sh` 存在的原因）：推送走 `tools/push.sh`，两轮不通换 `python3 tools/push_via_api.py`；给用户下载链接时可套 `https://gh-proxy.com/` 前缀。

---

## 1. 代码放哪：工作区就是那个共享文件夹

**用户 2026-11-29 已定：DSH 的工作区 = WebDAV 对应的共享文件夹本身**，`keys/`、`env/`、`apk/` 都在里面；WebDAV 关掉后文件夹保留，DSH 直接读写本地。

```
<工作区>                 ← DSH 工作区 = git 仓库根
├── .git/
├── app/ …               ← 源码
├── keys/                ← 签名 .jks、keystore.properties、github-token.txt（整目录忽略）
├── env/                 ← 离线 bundle、精简 JDK、手册副本（整目录忽略）
├── apk/                 ← 历史安装包（整目录忽略）
└── START-HERE.md        ← 入口
```

- **目录非空，不能 `git clone` 进去。** 用 `git init` + `fetch` + `checkout -f`，见 §10。
- `keys/`、`env/`、`apk/` 已于 2026-11-29 写进 `.gitignore`（原来 `github-token.txt` 不在任何规则里，会被 `git add -A` 带进去）。**别 `git add -f`，也别把这四条删掉。**
- **JDK 与 SDK 放 `$HOME`，不要放工作区**：这个路径含空格与中文，`aapt2` 对含空格路径敏感，SDK 放进来容易在打包时炸。
- 共享目录对所有飞牛账号可见，包括 `keys/`。放私钥的前提是**共享权限已设为仅管理员**；不是的话先改权限。
- 仍然别在网络挂载点里跑 Gradle：`findmnt -T .` 看到 `cifs` / `nfs` 就停，`btrfs` / `ext4` 才可以。
- 网络不通时用 §10 的离线包。下文把仓库根（= 工作区）记作 `$REPO`。

---

## 2. 资源余量

架构与身份在 §0.5 体检里已经判过，这里只看余量：

```bash
free -g       # 可用内存
df -h "$HOME" # 可用磁盘
nproc         # 核数，影响 Gradle 并行
```

| 量到什么 | 怎么办 |
| --- | --- |
| 内存 < 4 GB 可用 | `lint` 与全量单测会 OOM，报出来像「几百条测试失败」，其实是环境。先只跑定向测试，出包前再腾内存（NAS 上别的服务先停一停） |
| 磁盘 < 6 GB | Gradle 缓存 + SDK 445 MB + 产物，跑一半会撑爆 |
| 核数 2 | 能跑，但全量测试会慢到十几分钟，别以为卡死了 |

---

## 3. JDK：17–25，推荐装到 `$HOME`

**非 root 时 `apt-get` 用不了，而且就算能用也别装进系统路径**（§0.5 ②）。统一装到 `$HOME/jdk`。

**工作区 `env/` 里放的精简 JDK 20 已过时（工具链已升 JDK 25 / Gradle 9.9.3 / AGP 9.5.3）**，新机器按 `tools/setup-env.sh` 现装 JDK（17–25 范围，目标 25）：

```bash
mkdir -p "$HOME/jdk"
tar -xzf "$REPO/env/jdk-zulu20-linux-x64-min.tar.gz" -C "$HOME/jdk" --strip-components=1
export JAVA_HOME="$HOME/jdk"
"$JAVA_HOME/bin/java" -version     # 要 20.x
```

> 精简包去掉了 `jmods` / `demo` / `man`，跑 Gradle 与单测足够；要用 `jlink` 再下完整版。
> **仅 x86_64**：`uname -m` 是 `aarch64` 就别用，按 §0.5 停下来问用户。

没有离线包时（或要别的版本）：

```bash
mkdir -p "$HOME/jdk" && cd /tmp
curl -fL -o jdk.tar.gz \
  'https://api.adoptium.net/v3/binary/latest/21/ga/linux/x64/jdk/hotspot/normal/eclipse'
tar -xzf jdk.tar.gz -C "$HOME/jdk" --strip-components=1
export JAVA_HOME="$HOME/jdk"
"$JAVA_HOME/bin/java" -version     # 要 21.x
```

- 官方 API 会跳 GitHub，国内可能慢或断；断了换个镜像站下同一份 Temurin 21 tar.gz 即可，**只要版本在 17–25 内**。
- `setup-env.sh` 找 JDK 的第一顺位就是 `$JAVA_HOME`，所以 `export` 过就不用管它后面那几条 `/root` 路径。
- 有 sudo 的机器也可以 `apt-get install -y openjdk-17-jdk`，但那会装到系统盘，**不推荐**。
- 范围常量在 `tools/jdk-range.sh`（`JDK_MIN=17` / `JDK_MAX=25`），`setup-env.sh` 与 `release.sh` 共用同一份，别在别处再写一遍。
- **JDK 25 的 OOM 是旧环境问题**（Gradle 8.14.3 + Robolectric 4.16，2026-11-13 踩过两次）；2026-12-02 升 Gradle 9.9.3 + Robolectric 4.18.1 + JDK 25 后重跑全量验证。
- 不要用 JDK 8 / 11。

---

## 4. 装 Android SDK 与其余环境

先确认三样基础工具在（体检里已看）：`git`、`curl`、`python3`。**缺任何一个就停下来问用户**——非 root 装不了系统包，别自己找静态二进制硬凑。

```bash
cd "$REPO"
bash tools/setup-env.sh --sdk-dir="$HOME/android-sdk"
```

它只补缺的：JDK 检查 → git 身份 → `local.properties` → SDK 组件（`platforms;android-36`、`build-tools;36.0.0`、`platform-tools`）→ 一次性跑单测。

- **`--sdk-dir` 在非 root 下是必须的**，不传就默认写 `/opt/android-sdk`，直接失败。root 也建议带上，别污染系统盘。
- SDK 走腾讯镜像（`mirrors.cloud.tencent.com`），约 445 MB；**首次单测还要下依赖，6–10 分钟**，别中途杀进程。
- 有代理就 `export HTTPS_PROXY=…`，脚本会把代理显式转给 `sdkmanager` 与 Gradle（`sdkmanager` 不读环境变量，这步不做会静默卡十几分钟）。
- 想要「只补环境、不跑测试」：`bash tools/setup-env.sh --sdk-dir="$HOME/android-sdk" --no-test`。
- 它最后会尝试往 `/root/.github_token` 补 token，非 root 下这一步会失败——**无害**，token 走 §0.5 ④ 的环境变量。

---

## 5. 凭据：三条路，按「能不能直接读本机文件」选

这一段是换机器**唯一真正麻烦**的地方。工具链里有 10 个文件按 `/root/...` 找凭据。

### 5.1 能直接读到 NAS 上的 `keys/`（推荐）

> **若 WebDAV 已按 §13 关闭，`keys/` 应已搬到 `$HOME/keys`**——直接看 §13「关之后怎么出包」，本节只适用于共享目录还在的时候。

共享目录通常就在本机盘上，先定位：

```bash
# 只扫数据卷。别用 find / —— NAS 上全盘扫要几十分钟
find /vol* -maxdepth 5 -type d -name weekday-alarm 2>/dev/null
ls <找到的目录>/keys/       # 应有 6 项：.jks / keystore.properties / 恢复包 / 说明 / github-token.txt / 旧 bundle
```

签名材料直接拷（见第 6 节），GitHub token：

```bash
cp <keys>/github-token.txt ~/.github_token && chmod 600 ~/.github_token
```

### 5.2 只能走 WebDAV

非 root 先按 §0.5 ④ 导出 `NAS_URL_FILE` 与 `NAS_CREDENTIALS`，否则它默认往 `/root` 写，第一步就失败。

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

见 **§0.5 ④**：变量清单只维护那一份，这里不重复。

- `uid=0` → 什么都不用做，脚本默认路径就是对的。
- 非 root → 把 §0.5 ④ 那六行 `export` 写进 `~/.bashrc`，重开 shell 后 `bash tools/handoff.sh` 能读到 token 就算通。
- **不要为了这 10 处路径去动脚本**：它们被守门测试与发版流程依赖，改错了比绕过去贵得多。

---

## 6. 签名材料与指纹

> **先判工作区在哪**：`fetch-keys.sh` 会把 `.jks` 放到仓库的**上一级**（按 `keystore.properties` 的 `storeFile`）。
> 如果仓库在共享目录里，那一步等于把签名私钥写进所有人可见的地方——**这种情况不要跑 `fetch-keys.sh`**，
> 改走本节末尾的「手工放法」，把 `.jks` 留在 `$HOME/keys/`。

工作区在 `$HOME` 下时照常：

```bash
bash tools/fetch-keys.sh
```

它拉 `keystore.properties` 到仓库根、按里面的 `storeFile` 放 `.jks`、再用 `keytool` 比对指纹。**指纹对不上就停**——用错密钥签的包发出去，全体已装用户必须卸载重装。

- 期望指纹：`d417fb1f…bdb126`（写死在脚本里）。
- 手工放法（共享目录场景唯一正确做法）：
  ```bash
  mkdir -p "$HOME/keys" && chmod 700 "$HOME/keys"
  cp <keys>/weekdayalarm-release.jks "$HOME/keys/" && chmod 600 "$HOME/keys/"*.jks
  cp <keys>/keystore.properties "$REPO/"
  # 把 storeFile 改成绝对路径（这个文件在 .gitignore 里，改它不影响仓库）
  sed -i "s|^storeFile=.*|storeFile=$HOME/keys/weekdayalarm-release.jks|" "$REPO/keystore.properties"
  keytool -list -v -keystore "$HOME/keys/weekdayalarm-release.jks" \
          -storepass "$(sed -n 's/^storePassword=//p' "$REPO/keystore.properties")" \
          | grep SHA1
  ```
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
- 两个**已知误报**，别当故障修：
  - 「没有 GitHub token」：非 root 下它读不到 `/root/.github_token`，确认 `GITHUB_TOKEN` 已 export（§0.5 ④）。
  - 「单测基线不可用」：判据是「最后一次提交之后有没有跑过测试」，而出包那笔提交必然改 `versionCode`，所以每次发版后都会报一次。跑一遍 `setup-env.sh` 就绿。

### 7.1 提交身份：必须是 noreply 邮箱

`setup-env.sh` 会在没设时补成 `IosephusChen <223295081+IosephusChen@users.noreply.github.com>`（仓库级，不动全局）。
**别改成个人邮箱**——仓库 public，提交邮箱永久可见，2026-11 那次五次历史重写就是为了清掉它。
若首次 commit 报 `Please tell me who you are`，手工补同一条：

```bash
git config user.name  "IosephusChen"
git config user.email "223295081+IosephusChen@users.noreply.github.com"
```

### 7.2 测试：迭代用定向，出包必须全量

```bash
bash tools/test.sh <改过的文件…>      # 按「谁引用了它」挑测试类，会打印没跑什么、为什么
bash tools/test.sh                     # 不带参数：按工作区改动推导
./gradlew testDebugUnitTest            # 全量，约 3–4 分钟
```

- 资源 / 布局 / manifest / gradle 一改动，`test.sh` 自动回退全量——影响面扫不出来，它不猜。
- **出包前的全量由 `release.sh` 自己跑**，别用定向结果当发版依据。
- 条数会随版本变，别背数字；`test_summary.py` 的「N 条 / 失败 / 跳过」是唯一口径。

### 7.3 三个别慌的地方

| 现象 | 真相 |
| --- | --- |
| jsDelivr 上 `version.json` 还是旧版 | `@main` 缓存 `max-age=604800`（7 天），purge 对 `@main` 无效（v1.2.0 试过）。App 双源取高、`@vX.Y.Z` 又是新 URL，一条滞后不影响判定。**别等、别 purge** |
| `check_holiday_horizon.py` 变红 | 只在「内置层缺明年」时红：11/15 起 WARN、12 月起 FAIL。2027 数据已内置，**2027-12 才轮到 2028**。届时按脚本打出的 HOWTO 改四处，数据从 `holiday-cn` 转、别手敲 |
| 灾备 `wd-source-*.bundle` 是旧的 | 那是设计如此：**只在用户说「刷了吧」时才刷新**。别自作主张覆盖 |

---

## 8. 日常改动的流程（照 `AGENTS.md` 第一、三、七节，这里只说顺序）

### 8.0 先认清 `PLAN.md`：它既是状态源，也是方案的审批单

`PLAN.md` 在**仓库根**（不在 `docs/` 下），是**唯一状态源**。换会话、换容器、DSH 重装之后，先读它，不要靠会话记忆。

结构固定为四段，别加第五段、也别另开一个文件记状态：

| 段 | 作用 | 谁能动 |
| --- | --- | --- |
| **交接条**（文件开头） | 「做到哪 / 开工 / 下一步 / 验收 / 欠账 / 清单 / 别碰」 | 「做到哪」每版更新；「下一步」只有加新待办或用户确认完成时才改；**「别碰」那段是用户明令，一个字都不许改** |
| **当前方案** | 一个 `## 当前方案 · 发 vX.Y.Z（状态）` 小节 | 你写，状态字段按下面三值走 |
| **越界表** | 执行中撞见但不属于本轮的问题 | 只追加，不删 |
| 历史归档 | 已结束的方案 | 搬去 `docs/方案存档.md`，交接条里只留一句「详见」 |

**交接条「下一步」是唯一的待办来源**。`docs/验机清单.md`、`handoff.sh` 的输出、别的文档里的清单，都只是它的展开或索引；三者对不上时以交接条为准。**别自己找活**——没写在那里的都不算待办。

**方案状态三值，`release.sh` 会按字面匹配，写错就出不了包**：

```
> 状态：**待确认**              ← 出了方案，等用户点头
> 状态：**已批准**              ← 用户明确同意原话（把它抄进「批准」行）
> 状态：**已出包 · 批准已作废**   ← release.sh 出完包自动改，下一版必须重写方案
```

- 只有 `**已批准**` 这三个字（带星号）能过 `release.sh` 的闸门。`待确认`、`已出包`、手写的「可以了」都不算。
- `> 目标版本：` 那行**只准有一个数字**，且等于 `build.gradle` 的 `versionCode`。写 `332 / v1.27.4` 会被拼成 `3321274`。
- 追加反馈、改个措辞、只在聊天里说「行」——都不构成批准。必须用户对着方案明确说「出包 / 确认 / 改」。

方案本身要写清五件事：**改哪几个文件、怎么改、碰不碰别处、升不升版、不做什么**。「不做什么」不是客套，是防止下一轮顺手把范围扩大。

### 8.1 六步顺序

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
- 推 GitHub 抖动：`push.sh` 自带三次重试；**连着两轮都不通就换 `python3 tools/push_via_api.py`**（走 `api.github.com`、不碰 `github.com`）。别改 `http.version`：`origin` 只用于 fetch，**推送地址由脚本用带 token 的 URL 现拼**（`https://<token>@github.com/…`），改 `origin` 不会让推送变快，只会骗自己。
- 发布后核三件：`releases/latest` 是新版本、资产 SHA-256 与本地一致、raw 的 `version.json` 是新版号。

---

## 10. 离线包与初始化仓库

`env/` 下有 `wd-handover-20261123.bundle`（含全部 87 个 tag）与同名 `.sha256`。

> 包名里的日期只是标记，生成时机器时钟可能与用户侧差几天，**别拿包名和提交时间对账**；
> 基准看 `git log -1`——bundle 里的 HEAD 就是打包那一刻的远端 main。

**工作区非空，别 `git clone` 进去。** 首次建立仓库：

```bash
cd "$REPO"
( cd env && sha256sum -c wd-handover-20261123.sha256 )   # 先验完整性

git init
git fetch env/wd-handover-20261123.bundle \
  'refs/heads/*:refs/remotes/bundle/*' 'refs/tags/*:refs/tags/*'
git checkout -f -B main bundle/main
git remote add origin https://gh-proxy.com/https://github.com/IosephusChen/weekday-alarm.git
git branch -u origin/main
```

- `checkout -f` 只覆盖仓库里有的同名文件，`keys/`、`env/`、`apk/` 原样保留。
- `origin` 已存在时把 `add` 换成 `set-url`。
- 网络通的话也可以直接 `git init` + `git remote add` + `git fetch origin main` + `git checkout -f -B main origin/main`，不用 bundle。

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

## 13. WebDAV 退场（用户已定：移交后关闭）

> **2026-11-30 已落地**：三个脚本改完并推 main——`fetch-keys.sh` 默认从 `$HOME/keys` 取
> （`--from-dir=<dir>` 可指定，指纹校验不变）、`ship.sh` 无 NAS 凭据时第 6 步自动跳过
> （另有 `--skip-nas`）、`handoff.sh` 把「NAS 缺」降级成「NAS 已退场（本地 keys/）」且不再进
> 「下一步」。`nas.sh` / `set-access.sh` 保留，NAS 只是可选。下面「首选：改脚本」那段从此是历史记录。

用户 2026-11-29 明确：DSH 接手、直接读写本地工作区之后，会把 WebDAV 关掉。**这不是「少一个备份通道」，出包链路有三处依赖它：**

| 处 | 依赖什么 | 关掉后 |
| --- | --- | --- |
| `tools/fetch-keys.sh` | `nas.sh get keys/…` | **断**。没有 `.jks` 出不了包 |
| `tools/ship.sh` 第 6 步 | `nas.sh put apk/…` | **断**。包传不上去 |
| `tools/handoff.sh` | ping `keys/` 判 NAS 可用 | 误报「NAS 缺凭据」，一直挂在「下一步」 |

### 关之前：主副本留工作区，`$HOME` 再备一份

用户已定工作区就是那个共享文件夹，**关掉 WebDAV 后文件夹保留**，所以 `keys/` 不用搬走。但「保留」依赖没人误删共享，十分钟再备一份：

```bash
mkdir -p "$HOME/keys" && chmod 700 "$HOME/keys"
cp -a "$REPO/keys/." "$HOME/keys/"
chmod 600 "$HOME/keys"/*
ls -l "$HOME/keys"     # 应有 6 项：.jks / keystore.properties / github-token.txt / 恢复包 / 说明 / 旧 bundle
```

- 那把 `.jks` 是**唯一能给老用户覆盖安装的私钥**，GitHub 与仓库里都没有。共享被误删时，就只剩 `$HOME` 这一份。
- `github-token.txt` 同时写一份到 `$HOME/.github_token`（600），供 `push.sh` 与 `GITHUB_TOKEN` 环境变量用。
- `apk/` 最新包留在工作区就行，不必额外备份。

### 关之后怎么出包

**首选：改脚本（DSH 接手后第一件，按纪律先进 PLAN 出方案、用户批准再动）**

- `fetch-keys.sh` 加 `--from-dir`，默认读 `$HOME/keys`，不再强制走 `nas.sh`；
- `ship.sh` 第 6 步：NAS 不可达时跳过并明确提示，或加 `--skip-nas`；
- `handoff.sh`：NAS 检查降为可选，没有 NAS 凭据不报红。

**临时绕（不改脚本）**

- 签名：按 §6「手工放法」，`storeFile` 指向 `$HOME/keys/weekdayalarm-release.jks`；
- 传包：`bash tools/ship.sh --from=7` 跳过第 6 步；或出包后手工做 2–5、7 步；
- 自检：`handoff.sh` 的 NAS 红字忽略，只看版本 / 远端 / 测试三行。

**只发 GitHub Release**：不传 NAS，手机从 Release 页下载；国内慢就套 `gh-proxy` 前缀。

### 别做的事

- 别等 WebDAV 关掉之后才想起搬 `keys/`——那时 GitHub Actions secrets 早已清空（欠账 ②），没有第二条路。
- 别把 `$HOME/keys` 放回共享目录或仓库。`check_privacy.py` 能拦提交，拦不住你 `cp` 错地方。

---

## 附录 A：第一次开工，把这段直接帖给 DSH

```text
你是这个仓库的唯一写者，接手 Android 项目「打工人闹钟」（Java，GitHub: IosephusChen/weekday-alarm）。
我在这台飞牛 NAS 的应用中心装了 FPK 版 DSH，你就在里面运行，工作区就是当前这个文件夹。

第一步不要改代码，先把仓库建起来。工作区现在只有 START-HERE.md、keys/、env/、apk/，
AGENTS.md 与 docs/ 都在源码里，不初始化就读不到：

git init
( cd env && sha256sum -c wd-handover-20261123.sha256 )
git fetch env/wd-handover-20261123.bundle 'refs/heads/*:refs/remotes/bundle/*' 'refs/tags/*:refs/tags/*'
git checkout -f -B main bundle/main
git remote add origin https://gh-proxy.com/https://github.com/IosephusChen/weekday-alarm.git
ls AGENTS.md            # 能看到就对了

然后看三样：
1) 工作区根部的 START-HERE.md（已放好的文件清单与环境命令）
2) docs/移交给NAS-Agent.md 的 §0.5（FPK 六个坑）、§0.6（公开仓库与发布链路）、§1（工作区结构）、§13（WebDAV 退场）
3) PLAN.md（仓库根）——唯一状态源：交接条「下一步」是唯一待办来源；
   当前方案的状态三值 待确认 → 已批准 → 已出包·批准已作废。没有「已批准」不许动代码，更出不了包，
   而「已批准」只能由用户对着方案明说，聊天里一句「行」不算。

然后把体检结果贴给我：
whoami; id; echo "HOME=$HOME"; uname -m; pwd
sudo -n true 2>&1 | head -1
command -v git curl python3 java node
free -g | head -2; df -h "$HOME" | tail -1; findmnt -T . | tail -1

必须先接受的事实：
- Full Access 不等于 root。FPK 常以专用非 root 用户运行，那时 /root、/opt、apt 全都不能用。
  JDK 用工作区 env/ 里的离线包解到 $HOME/jdk，SDK 用 --sdk-dir="$HOME/android-sdk"，
  用 §0.5 ④ 的环境变量绕开脚本里写死的 /root。不要改 tools/ 下的脚本。
- 这个工作区本身就是共享目录，keys/（私钥与 token）就在里面。先确认共享权限是「仅管理员」再动出包。
  keys/、env/、apk/ 已被 .gitignore 整目录忽略，**永远不要 git add -f**。
- 先确认 uname -m 是 x86_64。aarch64 直接停下告诉我，Android build-tools 只有 x86_64，
  不要自己找交叉编译。
- WebDAV 很快会关掉：fetch-keys.sh 与 ship.sh 第 6 步会断，按 §13 处理，出包前先读那一节。

硬规矩摘要：
- 用户给的是现象不是指令；先出方案（改哪、怎么改、碰不碰别处、升不升版、不做什么），
  写进 PLAN.md 待确认，点头才动代码。
- 版本号只在 release: 提交里动；出包走 tools/ship.sh，别手工拼步骤。
- 一处改动配一处反向验证：守门测试先能在旧代码上跑红。
- 看不到屏幕就不改 UI 和文案观感；美丑不许凭代码猜。
- 凭据、地址、口令、个人邮箱不进仓库；只有推到 GitHub 的东西算数。
- 【仓库是 public】任何人都能看代码、历史、tag 和 Release，**提交即公开，删了也留在历史里**。
  这个项目已为泄漏重写过五次历史（651 个提交 SHA 全变）。keys/ 里的私钥与 token 一次 git add -f 就是永久泄漏。
  push.sh 推之前会自动跑 check_privacy.py，命中就拒推；别绕过它。
- 【发版必须走到 Release】tag vX.Y.Z → GitHub Release（apk + mapping）→ version.json 推 main。
  少任何一环，已装用户就永远收不到更新提示。走 tools/ship.sh，别手工拼。
- 【发出去的不能回收】不 force push、不删 tag、不删 Release、不改旧 Release 的资产。错了只能往前发 patch。
- 规则只有 AGENTS.md 一份，不要另写第二份。

现在的状态：v1.27.4 / 332 已发布，代码侧没有待办；PLAN.md「下一步」①~⑤ 全是真机验机项，
等用户给结果，别替他判断，也别自己找活。

体检通过后按顺序：
# 工作区非空，不要 git clone 进去
git log -1 --format='%h %s'        # 报 not a git repository 就按 §10 用 git init + bundle 建立
export JAVA_HOME="$HOME/jdk"       # 用 env/ 里的离线 JDK，见 START-HERE 第 4 节
bash tools/setup-env.sh --sdk-dir="$HOME/android-sdk"
python3 tools/check_version.py && bash tools/handoff.sh
```

