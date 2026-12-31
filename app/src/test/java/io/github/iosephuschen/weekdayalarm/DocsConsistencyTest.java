package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 文档与代码的一致性（v0.58.6）。
 *
 * <p>为什么要有这个测试：发版最容易漏的不是代码，是「同一个版本号写着四个地方」——
 * `build.gradle`、`res/raw/changelog_*.txt`、`更新日志.md`、`使用说明.md` 头部，外加交接文档的现状表。
 * 这一天里就因为漏同步，被抓到过三次（使用说明头部、日志条数、技术债数字）。
 *
 * <p>与其在清单里写「记得改」，不如让漏改直接变红。所以这里把「人肉记得」换成机器检查：
 * 版本号、versionCode、日志条目数与顺序，全部对齐。
 *
 * <p>代价：改版本号时必须一次改全。这本来就是发版应该做的事，不是额外负担。
 *
 * <p>注：单测的工作目录是 `app/`，仓库根在上一级。
 */
public class DocsConsistencyTest {

    /**
     * 仓库根：Gradle 单测的工作目录是仓库根（不是 app/），但换个跑法就可能变。
     * 两种都认，认不出来直接报错——宁可红，也别悄悄跳过检查。
     */
    private static File findRoot() {
        // 必须用 canonical：`new File(".")` 的路径带尾部 `/.`，
        // 直接 getParentFile() 会停在 app 自己身上（踩过一次）
        File dir;
        try {
            dir = new File(".").getCanonicalFile();
        } catch (Exception e) {
            throw new IllegalStateException("拿不到工作目录", e);
        }
        for (int i = 0; i < 4 && dir != null; i++, dir = dir.getParentFile()) {
            if (new File(dir, "app/build.gradle").isFile()) return dir;
        }
        throw new IllegalStateException("找不到仓库根");
    }

    private static File root() {
        return findRoot();
    }

    private static File docs() {
        return new File(root(), "docs");
    }

    private static File buildGradle() {
        return new File(root(), "app/build.gradle");
    }

    private static String read(File f) throws Exception {
        assertTrue("找不到文件：" + f.getAbsolutePath(), f.isFile());
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    /** build.gradle 里的 versionName。 */
    private static String gradleVersionName() throws Exception {
        Matcher m = Pattern.compile("versionName\\s+\"([^\"]+)\"")
                .matcher(read(buildGradle()));
        assertTrue("build.gradle 里找不到 versionName", m.find());
        return m.group(1);
    }

    private static int gradleVersionCode() throws Exception {
        Matcher m = Pattern.compile("versionCode\\s+(\\d+)").matcher(read(buildGradle()));
        assertTrue("build.gradle 里找不到 versionCode", m.find());
        return Integer.parseInt(m.group(1));
    }

    /** 从 res/raw/changelog_*.txt 抽「版本名@code」列表，顺序即段号顺序（新到旧）。 */
    private static List<String> javaEntries() throws Exception {
        File dir = new File(root(), "app/src/main/res/raw");
        File[] parts = dir.listFiles((d, n) -> n.matches("changelog_\\d+\\.txt"));
        assertTrue("没找到 res/raw/changelog_*.txt", parts != null && parts.length > 0);
        Arrays.sort(parts, Comparator.comparingInt(f -> Integer.parseInt(f.getName().replaceAll("\\D", ""))));
        StringBuilder all = new StringBuilder();
        for (File f : parts) all.append(read(f)).append('\n');
        Matcher m = Pattern.compile("(?m)^(\\d+)\\|([\\d.]+)\\|").matcher(all);
        List<String> out = new ArrayList<>();
        while (m.find()) out.add(m.group(2) + "@" + m.group(1));
        return out;
    }

    /**
     * 从 更新日志.md 抽同样的列表。
     *
     * <p>2026-11-13 起 v1.22.2 及更早的条目整段归档到 `历史-版本记录.md` 末尾，
     * 所以两份按顺序拼起来才是完整的「新到旧」列表——只读前一份会少 292 条。
     */
    private static List<String> mdEntries() throws Exception {
        String md = read(new File(docs(), "更新日志.md"))
                + read(new File(docs(), "历史-版本记录.md"));
        Matcher m = Pattern.compile("(?m)^### v([\\d.]+)（versionCode (\\d+)）").matcher(md);
        List<String> out = new ArrayList<>();
        while (m.find()) out.add(m.group(1) + "@" + m.group(2));
        return out;
    }

    @Test
    public void changelogMd_hasSameVersionsAsCode() throws Exception {
        List<String> java = javaEntries();
        List<String> md = mdEntries();
        assertTrue("changelog 数据里没解析到任何条目", java.size() > 100);
        assertEquals("更新日志.md 与 changelog 数据的版本数不一致", java.size(), md.size());
        // 顺序也要一致：两边都是新到旧，错位说明有人插错了位置
        for (int i = 0; i < java.size(); i++) {
            assertEquals("第 " + (i + 1) + " 条版本对不上（新到旧）",
                    java.get(i), md.get(i));
        }
    }

    @Test
    public void changelogMd_latestMatchesBuildGradle() throws Exception {
        assertEquals("最新一条日志的版本名应与 build.gradle 一致",
                gradleVersionName() + "@" + gradleVersionCode(),
                mdEntries().get(0));
    }

    @Test
    public void userGuideHeaderMatchesBuildGradle() throws Exception {
        String doc = read(new File(docs(), "打工人闹钟-使用说明.md"));
        assertTrue("使用说明头部版本没跟上 build.gradle（v" + gradleVersionName() + "）",
                doc.contains("当前版本：**v" + gradleVersionName() + "**"));
        // v1.26.0：实际发布资产的文件名是 weekday-alarm-X.Y.Z.apk（2026-11-13 实测：
        // 中文名的资产在 gh release upload 时会被截成 "-X.Y.Z.apk"，链接直接 404）。
        // 这条断言原来钉的是「打工人闹钟-vX.Y.Z.apk」，已按真实文件名改。
        assertTrue("使用说明里的安装包名没跟上",
                doc.contains("weekday-alarm-" + gradleVersionName() + ".apk"));
        assertTrue("使用说明里的 versionCode 没跟上",
                doc.contains("versionCode " + gradleVersionCode() + "）"));
    }

    @Test
    public void projectStatusMatchesBuildGradle() throws Exception {
        String doc = read(new File(docs(), "项目状态.md"));
        assertTrue("交接文档的现状表没跟上：应为 v" + gradleVersionName()
                        + " / " + gradleVersionCode(),
                doc.contains("**v" + gradleVersionName() + " / versionCode "
                        + gradleVersionCode() + "**"));
    }

    private static List<File> mdFiles(File dir) {
        List<File> out = new ArrayList<>();
        File[] fs = dir.listFiles();
        if (fs == null) return out;
        for (File f : fs) {
            if (f.isDirectory()) out.addAll(mdFiles(f));
            else if (f.getName().endsWith(".md")) out.add(f);
        }
        return out;
    }

    /**
     * 文档里不许再把「备份与恢复」当设置页路径（v0.87.7）。
     *
     * <p>那一组 v0.82.0 就并入「数据与桌面」了。{@code SettingsLayoutTest} 用
     * {@code assertFalse(all.contains("备份与恢复"))} 守着 App 界面，但它守不到 md——
     * v0.87.3 的换证说明就写成了「设置 → 备份与恢复 → 导出配置」，还恰好落在
     * 「换签名必须卸载重装」那一次流程里：照做的人找不着入口，可能直接卸载，设置全丢。
     *
     * <p>只认两种「指引」写法：箭头指向它，或与「导出配置 / 导入配置」同行。
     * 历史叙述（如「v0.24.0 新增备份与恢复」）不含这两种形状，不会被误伤。
     */
    @Test
    public void docs_doNotUseRetiredMenuPath() throws Exception {
        List<File> files = mdFiles(docs());
        assertTrue("一个 md 都没扫到，路径判断可能出错（不能因此静默通过）", files.size() > 10);

        List<String> bad = new ArrayList<>();
        Pattern arrow = Pattern.compile("(→|->)\\s*备份与恢复");
        for (File f : files) {
            String[] lines = read(f).split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                boolean pointsHere = arrow.matcher(line).find();
                boolean usedAsAction = line.contains("备份与恢复")
                        && (line.contains("导出配置") || line.contains("导入配置"));
                if (pointsHere || usedAsAction) {
                    bad.add("  " + f.getName() + ":" + (i + 1) + "  " + line.trim());
                }
            }
        }
        assertTrue("文档仍把「备份与恢复」当设置页路径，实际分组名是「数据与桌面」：\n"
                        + String.join("\n", bad),
                bad.isEmpty());
    }

    /**
     * 开工文档都让人跑 {@code tools/setup-env.sh}，那就得真有这个文件。
     *
     * <p>这条挡的是「脚本被删了 / 改了名，文档还在指」。新会话照着文档敲第一条命令
     * 就报 No such file，而它没有上下文去猜发生了什么——2026-11-08 就是这么卡住的
     * （当时文档里写的是「缺 SDK 就停下来告诉我」，没有可执行的补救动作）。
     */
    @Test
    public void setupScript_exists_andDocsPointAtIt() throws Exception {
        File sh = new File(root(), "tools/setup-env.sh");
        assertTrue("缺少 tools/setup-env.sh：" + sh, sh.isFile());
        assertTrue("脚本要能直接跑（chmod +x）：" + sh, sh.canExecute());
        assertTrue("脚本开头要有 shebang", read(sh).startsWith("#!/usr/bin/env bash"));

        assertTrue("AGENTS.md 没提 tools/setup-env.sh，新会话不知道要跑它",
                read(new File(root(), "AGENTS.md")).contains("tools/setup-env.sh"));
        assertTrue("恢复说明没提 tools/setup-env.sh",
                read(new File(docs(), "恢复说明.md")).contains("tools/setup-env.sh"));
    }

    /**
     * 关机闹钟的 RTC 时刻是设备状态，不能随云备份/换机走（2026-11-14）。
     *
     * <p>它原来和班表存在同一个 SharedPreferences 里；v1.27.0 打开 allowBackup 后，
     * 换机恢复会带来一条「本地有记录、新机 RTC 里不存在」的时刻。把它挪进独立文件，
     * 再用两份备份规则排除。规则文件删了/路径写错，这条会红。
     */
    @Test
    public void powerOffArmedIsExcludedFromBackup() throws Exception {
        String manifest = read(new File(root(), "app/src/main/AndroidManifest.xml"));
        assertTrue("manifest 没接 backup_rules",
                manifest.contains("android:fullBackupContent=\"@xml/backup_rules\""));
        assertTrue("manifest 没接 data_extraction_rules",
                manifest.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""));
        String rules = read(new File(root(), "app/src/main/res/xml/backup_rules.xml"))
                + read(new File(root(), "app/src/main/res/xml/data_extraction_rules.xml"));
        assertTrue("备份规则没排除设备文件 weekday_alarm_device.xml",
                rules.contains("weekday_alarm_device.xml"));
    }

    /**
     * 交接快照脚本必须真的在，而且交接条里要有入口。
     *
     * <p>与上一条同一个理由：交接条让人跑一条命令，那条命令就得存在且能跑。
     * 2026-11-08 之前没有这条命令，新会话要靠翻 AGENTS + PLAN 自己拼状态，
     * 拼错了也没人拦——当天交接条里的清单数字就漂了 5 条。
     */
    @Test
    public void handoffScript_exists_andDocsPointAtIt() throws Exception {
        File sh = new File(root(), "tools/handoff.sh");
        assertTrue("缺少 tools/handoff.sh：" + sh, sh.isFile());
        assertTrue("脚本要能直接跑（chmod +x）：" + sh, sh.canExecute());
        assertTrue("脚本开头要有 shebang", read(sh).startsWith("#!/usr/bin/env bash"));

        assertTrue("AGENTS.md 没提 tools/handoff.sh，新会话不知道有这条命令",
                read(new File(root(), "AGENTS.md")).contains("tools/handoff.sh"));
        assertTrue("PLAN.md 交接条没提 tools/handoff.sh",
                read(new File(root(), "PLAN.md")).contains("tools/handoff.sh"));

        // 2026-11-08：只输出「在哪」不够。新会话看到 HEAD 与版本，仍不知道该读什么，
        // 而规矩全在 AGENTS.md 里——漏读就会把踩过的坑重踩一遍。指针写进脚本，
        // 不靠用户第一句话记不记得带。改这条时别删那一行，删了这里会红。
        String shText = read(sh);
        assertTrue("handoff.sh 没指路到 AGENTS.md：新会话只看到状态，不知道规矩在哪",
                shText.contains("AGENTS.md"));
        assertTrue("handoff.sh 没指路到 docs/项目状态.md",
                shText.contains("docs/项目状态.md"));
        assertTrue("handoff.sh 没有 --full 开关（交接条全文要按需展开）",
                shText.contains("--full"));
    }

    /**
     * 统一入口 tools/wda 必须存在、可执行，help 里列的每个子命令都要真的接上。
     *
     * <p>为什么守这条：入口是个转发器，最容易出的错是「help 里写了、case 里没接」
     * 或反过来——用户敲了没反应，看着像脚本坏了。这里只做静态检查，不跑命令。
     */
    @Test
    public void wdaCli_listsAndImplementsEveryCommand() throws Exception {
        File cli = new File(root(), "tools/wda");
        assertTrue("缺少 tools/wda：" + cli, cli.isFile());
        assertTrue("tools/wda 要能直接跑（chmod +x）：" + cli, cli.canExecute());
        String text = read(cli);
        for (String c : new String[]{"status", "check", "test", "keys", "release", "ship", "push",
                "pushapi", "postpush", "apk", "privacy", "changelog", "holiday",
                "doctor", "device", "measure", "setup", "verify"}) {
            assertTrue("tools/wda 的 help 没列 " + c, text.contains("  " + c + " "));
            assertTrue("tools/wda 没接 " + c + " 子命令", text.contains(c + ")"));
        }
        assertTrue("AGENTS.md 没把 tools/wda 当常用入口",
                read(new File(root(), "AGENTS.md")).contains("tools/wda"));

        // 2026-12-12：根目录短入口 ./wda 只许转发，不许长出第二份逻辑——
        // 两处各写一份 help / case，迟早一个改了一个没改。
        File shortEntry = new File(root(), "wda");
        assertTrue("缺少根目录 wda 短入口：" + shortEntry, shortEntry.isFile());
        assertTrue("根目录 wda 要能直接跑（chmod +x）：" + shortEntry, shortEntry.canExecute());
        String shortText = read(shortEntry);
        assertTrue("根目录 wda 必须是转发（exec bash …/tools/wda）",
                shortText.contains("tools/wda"));
        assertFalse("根目录 wda 里不许自己实现子命令（出现了 case 分支）",
                shortText.contains("case \""));
    }

    /**
     * 交接快照的「上次测试」必须报范围，不能只报条数。
     *
     * <p>2026-11-08 实测出来的坑：跑 `--tests "*DocsConsistencyTest*"`（9 条）之后，
     * Gradle 把 test-results 目录整个重写成那一个类的 XML，于是 handoff 报出
     * 「9 用例 / 0 失败」——一个 1137 条的仓库看着像只有 9 条。这种数比不报更危险：
     * 新会话会以为测试很薄，改起来就大胆。
     *
     * <p>现在必须同时报「跑了几个测试类 / 共几个」和「是不是在代码最后一次提交之前跑的」。
     * 下面三个词就是那两段判据的实现，删掉任一段这里都会红。
     *
     * <p>2026-11-15：三处 XML 汇总收敛到 tools/test_summary.py，这段实现从 handoff.sh
     * 搬了过去。守门跟着改落点：先确认 handoff.sh 确实委托给 test_summary.py --handoff，
     * 再在汇总脚本里找那三个判据——否则「实现搬走了、断言还盯着旧文件」会假红，
     * 或者反过来「脚本不再委托、旧断言却还在」会漏掉真的回归。
     */
    @Test
    public void handoff_reportsTestScopeNotJustCount() throws Exception {
        String sh = read(new File(root(), "tools/handoff.sh"));
        assertTrue("handoff.sh 没把「上次测试」委托给 tools/test_summary.py --handoff",
                sh.contains("test_summary.py --handoff"));
        String summary = read(new File(root(), "tools/test_summary.py"));
        assertTrue("test_summary.py 不再报「只跑了 N/M 个测试类」——跑单个类会把上次测试覆盖成那个类的条数",
                summary.contains("只跑了"));
        assertTrue("test_summary.py 不再报「结果可能过期」——测试早于代码提交时，那个数字没有意义",
                summary.contains("结果可能过期"));
        assertTrue("test_summary.py 没数全量测试类（app/src/test/**/*Test.java），无法判断是不是子集",
                summary.contains("app/src/test/**/*Test.java"));
    }

    /**
     * 推送后的核对脚本必须真的在，AGENTS 要指出来。
     *
     * <p>2026-11-08：`push.sh` 报成功后，还要确认远端 SHA 真的换了、CI 起来了。
     * 这一步原来靠手工 fetch，连超时三次，而超时后 `origin/main` 仍是旧值，
     * 拿它比对会误报「推送失败」——于是白重推一次。
     */
    @Test
    public void postPushScript_exists_andDocsPointAtIt() throws Exception {
        File sh = new File(root(), "tools/post-push.sh");
        assertTrue("缺少 tools/post-push.sh：" + sh, sh.isFile());
        assertTrue("脚本要能直接跑（chmod +x）：" + sh, sh.canExecute());
        assertTrue("脚本开头要有 shebang", read(sh).startsWith("#!/usr/bin/env bash"));
        assertTrue("AGENTS.md 没提 tools/post-push.sh，推完不知道要核对",
                read(new File(root(), "AGENTS.md")).contains("tools/post-push.sh"));
    }

    /**
     * 发版第 7 步的核对只有一份实现：tools/check_release.py，ship.sh 与 ./wda verify 都调它。
     *
     * <p>2026-12-31：这段原来内嵌在 ship.sh 的 heredoc 里，ship 被工具超时截断后只能整条
     * 重来或手工复制脚本（手工补跑时还容易漏加载 GITHUB_TOKEN）。抽成独立脚本后，守门
     * 防止哪天又抄回 ship.sh 一份：ship.sh 里出现 hashlib / 匿名下载逻辑就算红。
     */
    @Test
    public void releaseVerify_isOneImplementation() throws Exception {
        File py = new File(root(), "tools/check_release.py");
        assertTrue("缺少 tools/check_release.py：" + py, py.isFile());
        assertTrue("脚本要能直接跑（chmod +x）：" + py, py.canExecute());
        String ship = read(new File(root(), "tools/ship.sh"));
        assertTrue("ship.sh 第 7 步没调 tools/check_release.py",
                ship.contains("python3 tools/check_release.py"));
        assertFalse("ship.sh 里又抄了一份匿名下载 / MD5 核对逻辑，应只留 tools/check_release.py 一处",
                ship.contains("hashlib"));
        String wda = read(new File(root(), "tools/wda"));
        assertTrue("tools/wda 没接 tools/check_release.py（./wda verify 无法单跑）",
                wda.contains("tools/check_release.py"));
    }

    /**
     * 「推送成功」的最终判据必须是 GitHub 真实分支，不能拿 gh-proxy 镜像冒充（2026-12-05）。
     *
     * <p><b>为什么补这条</b>：`origin` 的 fetch 地址是 `gh-proxy.com` 只读镜像，
     * 镜像自己也要从 github.com 同步，可能滞后几分钟。原来 `post-push.sh` 只比对
     * `origin/main`，于是有两个盲区：① 镜像滞后时本地与镜像一致，看着像推成功了，
     * 其实 GitHub 侧根本没核过；② 镜像与 GitHub 分叉时，镜像说「一致」也不算数。
     *
     * <p>用户 2026-12-05 问「两个仓库内容不同了」时，正是因为「本地 / origin /
     * GitHub」三个 SHA 没有一处能同时说清。现在 post-push.sh 直查
     * `api.github.com/repos/…/commits/<branch>`，把 GitHub 的真实 SHA 打出来。
     *
     * <p>判据：脚本里必须有直查 API 的调用，且它失败时必须明说「未核对」，
     * 不能静默退回镜像结论。反向验证：把这段删掉、只留镜像比对，
     * 这条红并指出「镜像说一致不等于 GitHub 一致」。
     */
    @Test
    public void postPush_verifiesRealGitHubNotJustMirror() throws Exception {
        String sh = read(new File(root(), "tools/post-push.sh"));

        assertTrue("tools/post-push.sh 不再直查 api.github.com 的分支 SHA——"
                        + "只比 origin/main（gh-proxy 镜像）会把「镜像追上了」误当成「GitHub 收到了」",
                sh.contains("api.github.com/repos/") && sh.contains("/commits/"));

        assertTrue("post-push.sh 直查 API 时没绕代理——本机代理的 TLS 隧道不稳，"
                        + "不绕会稳定失败、然后每次都落到「未核对」",
                sh.contains("--noproxy"));

        assertTrue("post-push.sh 查不到 GitHub 时没有明说「未核对」，"
                        + "会静默把镜像结果当成最终结论",
                sh.contains("未核对"));

        assertTrue("post-push.sh 不一致时没指出「镜像说一致也不算数」——"
                        + "这句话是这条守门的价值所在，删了等于退回旧盲区",
                sh.contains("镜像") && sh.contains("不算数"));

        // handoff.sh：要盯「输出给用户的那一行」，不能只扫全文有没有「镜像」二字——
        // 注释里提到镜像不算数（第一版判据就栽在这：删掉输出里的说明，注释仍在，
        // 断言照样绿，等于没守）。这里找 `row "远端"` 那一行的实际文案。
        String handoff = read(new File(root(), "tools/handoff.sh"));
        // 用字符类避开 Java 字符串里的引号嵌套：匹配 row + 空格 + "远端" 开头那段文案
        Matcher rowMirror = Pattern.compile(
                "row [\"]远端[\"] [\"]领先 [$]ahead，落后 0[^\"]*[\"]")
                .matcher(handoff);
        assertTrue("handoff.sh 里找不到「远端 领先 N，落后 0」那一行的输出语句，"
                + "脚本可能改写法了，这条守门已失效", rowMirror.find());
        String rowText = rowMirror.group();
        assertTrue("handoff.sh 的「远端」行只说「已是最新」，没提这是镜像、GitHub 侧还要核——"
                        + "新会话会以为 GitHub 已经确认过。实际那行：" + rowText,
                rowText.contains("镜像") && rowText.contains("postpush"));
    }

    /**
     * 推送与发布脚本必须优先读长期 PAT，不能只认 connector。
     *
     * <p>2026-11-08 发 v1.23.13 时被这个卡住：包已出好、六处文档同步完、测试全绿，
     * 只剩推送，结果 connector 给的 `ghu_` 令牌已过期（GitHub 规定这类令牌最多活
     * 8 小时），API 一路 401。整条发版链因此停在最后一厘米，只能回头找用户点授权。
     *
     * <p>判据只能落在文件里：用户自建的 fine-grained PAT 不过期，存在仓库外
     * （`/root/.github_token`，600，不进 git），四个会碰远端的脚本都得先读它。
     * 少一个，那条路径就会在某个 8 小时之后突然断掉，而且报的是「401」，
     * 看起来像权限配错了，不像令牌过期。
     */
    @Test
    public void pushScripts_preferLongLivedTokenOverConnector() throws Exception {
        String[] scripts = {
                "tools/push.sh",
                "tools/push_via_api.py",
                "tools/post-push.sh",
                "tools/publish_release.py",
        };
        for (String rel : scripts) {
            String s = read(new File(root(), rel));
            assertTrue(rel + " 不再读 .github_token——connector 的令牌 8 小时就过期，"
                    + "这条路径会在某个下午突然 401", s.contains(".github_token"));
        }
        assertTrue("AGENTS.md 没写清 connector 令牌 8 小时过期这件事，"
                        + "下次又会去点一次授权撑着",
                read(new File(root(), "AGENTS.md")).contains("8 小时"));
    }

    /**
     * 「判据只能有一个实现」这条规矩必须写在 AGENTS 里。
     *
     * <p>代码层面拦不住「又在某处手写一遍」——这类判断看起来都非常合理，
     * 每一处单独读都能自圆其说。只能靠开工时读到这条硬规矩。
     */
    @Test
    public void agentsStatesSingleJudgeRule() throws Exception {
        String agents = read(new File(root(), "AGENTS.md"));
        assertTrue("AGENTS.md 缺「判据只能有一个实现」这条硬规矩",
                agents.contains("判据只能有一个实现"));
        assertTrue("规矩要指到 effectiveOverride，否则新人不知道调哪个",
                agents.contains("effectiveOverride"));
    }

    /**
     * Java 注释里写的文档路径引用，必须真有这个文件。
     *
     * <p>2026-11-15 整理文档时删掉了一份已落地的方案存档，两处 Java 注释还指着它；
     * 更早还有三处指向早已搬走的文档节号（编号方案节、施工图 D 节）。
     * 删文档的人不会想到翻 Java 注释，手工 grep 也容易漏——让漏改直接变红。
     *
     * <p>只查带目录前缀的文件名引用；「git show 取回全文」这类说明只写在 md 里，不受影响。
     */
    @Test
    public void javaDocRefs_pointToExistingFiles() throws Exception {
        List<File> java = new ArrayList<>();
        for (String dir : new String[]{"app/src/main/java", "app/src/test/java"}) {
            java.addAll(javaFiles(new File(root(), dir)));
        }
        assertTrue("一个 Java 文件都没扫到，路径判断可能出错（不能因此静默通过）", java.size() > 20);

        Pattern ref = Pattern.compile("docs/([^\\s`'\"()<>,;{}]+\\.md)");
        List<String> missing = new ArrayList<>();
        int hits = 0;
        for (File f : java) {
            Matcher m = ref.matcher(read(f));
            while (m.find()) {
                hits++;
                if (!new File(docs(), m.group(1)).isFile()) {
                    missing.add("  " + f.getName() + " -> docs/" + m.group(1));
                }
            }
        }
        assertTrue("一个文档引用都没扫到，正则可能失效（不能因此静默通过）", hits > 0);
        assertTrue("Java 注释指向了不存在的文档，删文档 / 搬章节时漏改了：\n"
                        + String.join("\n", missing),
                missing.isEmpty());
    }

    /**
     * 本地 tools/test.sh 与 CI 的 docs-only 判据必须只来自同一个共享源（2026-11-16）。
     *
     * <p>原来两处各写一遍正则，只改一边就「本地不用跑单测、CI 跑全量还变红」；
     * 2026-11-15 先加了「两边字面量相等」的守门兜着，2026-11-16 用户放开 CI 后，
     * 正则抽到 tools/docs-only-re.sh，两边都 source 它取 $DOCS_RE，物理上不再有
     * 第二份字面量可漂移。守门随之从「比相等」改成「防绕过」：
     * 共享文件必须在、正则必须合法、两边必须引用它且不许再写死任何一份。
     *
     * <p>锚点一律用字面量，不用抽出来的正则本身当尺子：否则改判据时尺子跟着变，
     * 守门会和修复一起静默失效（check_refs.py 的自检踩过同一个坑）。
     */
    @Test
    public void docsOnlyRegex_staysInSyncBetweenTestShAndCi() throws Exception {
        File shared = new File(root(), "tools/docs-only-re.sh");
        assertTrue("共享判据文件 tools/docs-only-re.sh 不见了——两边会各自退化", shared.isFile());
        Matcher def = Pattern.compile("(?m)^DOCS_RE='([^']+)'").matcher(read(shared));
        assertTrue("tools/docs-only-re.sh 里找不到 DOCS_RE='…' 定义，判据可能改了写法",
                def.find());
        // 正则改坏时这里直接抛 PatternSyntaxException，测试当场红（别等 CI 静默走全量）
        Pattern.compile(def.group(1));

        String sh = read(new File(root(), "tools/test.sh"));
        String yml = read(new File(root(), ".github/workflows/android.yml"));
        assertTrue("tools/test.sh 没有 source 共享判据（. tools/docs-only-re.sh）",
                sh.contains(". tools/docs-only-re.sh"));
        assertTrue(".github/workflows/android.yml 没有 source 共享判据（. tools/docs-only-re.sh）",
                yml.contains(". tools/docs-only-re.sh"));
        assertTrue("tools/test.sh 没用 $DOCS_RE 判定，可能绕过了共享源",
                sh.contains("=~ $DOCS_RE"));
        assertTrue("android.yml 没用 $DOCS_RE 判定，可能绕过了共享源",
                yml.contains("grep -qvE \"$DOCS_RE\""));
        assertTrue("tools/test.sh 又写死了 DOCS_RE 赋值——判据必须只来自共享文件",
                !Pattern.compile("(?m)^\\s*DOCS_RE\\s*=").matcher(sh).find());
        assertTrue("android.yml 又写死了 grep 的正则字面量——判据必须只来自共享文件",
                !Pattern.compile("grep -qvE\\s+'").matcher(yml).find());
    }

    /**
     * 纯文档改动时，本地 test.sh 至少要跑 DocsConsistencyTest（2026-12-05）。
     *
     * <p><b>为什么补这条</b>：2026-12-05 当天翻过车——`PLAN.md` 瘦身时把一个
     * `DocsConsistencyTest` 依赖的字串改没了，本地 `test.sh` 判「纯文档，不用跑单测」
     * 直接 exit 0，CI 跑全量才红。判据本身没错（那些文件确实是文档），错在
     * **「纯文档」不等于「没有测试读它」**：本类读 `PLAN.md` 与 `docs/`，
     * `ChangelogTest` / `WordingTest` 也读 `docs/`。
     *
     * <p>所以纯文档分支必须落到一次真实运行，而不是 exit 0。
     * 反向验证：把 test.sh 里那句 gradle 调用删掉、恢复 `exit 0`，这条红。
     */
    @Test
    public void docsOnlyBranch_runsDocsConsistencyTest() throws Exception {
        String sh = read(new File(root(), "tools/test.sh"));

        int at = sh.indexOf("$DOC_ONLY -eq 1");
        assertTrue("tools/test.sh 里找不到纯文档分支（$DOC_ONLY -eq 1）", at >= 0);
        int end = sh.indexOf("\nfi", at);
        assertTrue("纯文档分支没找到结尾 fi", end > at);
        String branch = sh.substring(at, end);

        assertTrue("纯文档分支必须跑 DocsConsistencyTest——"
                        + "这些文档有测试在读，一条不跑就是假绿。实际分支："
                        + branch,
                branch.contains("--tests '*DocsConsistencyTest*'")
                        || branch.contains("--tests \"*DocsConsistencyTest*\""));
        assertTrue("纯文档分支里的 gradle 调用必须带 --rerun-tasks——"
                        + "任务 UP-TO-DATE 时一条都不跑，结果还是绿的，等于没修。实际："
                        + branch,
                branch.contains("--rerun-tasks"));
        assertTrue("纯文档分支还必须跑 WordingTest——它读根 README 的权限表；"
                        + "2026-12-23 前只跑 DocsConsistencyTest，改 README 不会触发权限检查。实际："
                        + branch,
                branch.contains("--tests '*WordingTest*'")
                        || branch.contains("--tests \"*WordingTest*\""));
        assertTrue("纯文档分支不能直接 exit 0（那正是 2026-12-05 的 bug）",
                !Pattern.compile("(?m)^\\s*exit 0\\s*$").matcher(branch).find());
    }

    /**
     * 凡是「声称跑全量单测」的入口，都必须强制真跑，不许吃 UP-TO-DATE（2026-12-05）。
     *
     * <p><b>为什么补这条</b>：2026-12-05 实测 `bash tools/wda test` 不带参数，输出
     * 「BUILD SUCCESSFUL in 3s / 29 个任务全 UP-TO-DATE」——一条测试都没跑，界面是绿的。
     * 当时刚跑过一次全量，所以结果碰巧是对的；但同一个写法在「改完代码没重编」或
     * 「改的只是测试读的文档」时就是纯粹的假绿。`test_summary.py` 读 XML 汇总，
     * 拿到的还是上一轮的旧结果，于是「1366 条 0 失败」照旧成立。
     *
     * <p>四处入口同一类错：`tools/wda test`（全量唯一入口）、`tools/test.sh`（回退全量与
     * 定向两处）、`tools/release.sh`（出包闸门）、`tools/setup-env.sh`（新会话基线）。
     * 出包闸门那条最要命——闸门假绿等于没闸门。
     *
     * <p>判据：每处 `testDebugUnitTest` 调用所在的行，要么带 `--rerun-tasks`，
     * 要么命令里同时有 `cleanTestDebugUnitTest`。两者都是「强制真跑」，前者重编全部、
     * 后者只清测试结果，本项目取后者（实测 3m00s vs 3m16s）。
     *
     * <p>反向验证：把 tools/wda 里那行改回 `./gradlew testDebugUnitTest --console=plain`，
     * 这条红并指名 tools/wda。
     */
    @Test
    public void fullTestEntries_forceRerunInsteadOfUpToDate() throws Exception {
        String[][] entries = {
                {"tools/wda", "全量唯一入口"},
                {"tools/test.sh", "定向 / 回退全量"},
                {"tools/release.sh", "出包闸门"},
                {"tools/setup-env.sh", "新会话基线"},
                {".github/workflows/android.yml", "CI"},
        };
        for (String[] e : entries) {
            String path = e[0];
            String role = e[1];
            String text = read(new File(root(), path));
            String[] lines = text.split("\n", -1);
            boolean sawAny = false;
            for (String line : lines) {
                if (!line.contains("testDebugUnitTest")) continue;
                String t = line.trim();
                if (t.startsWith("#")) continue;  // 注释里提到不算
                // 只认真正的 gradle 调用：帮助文本 / 提示语里提到任务名不算。
                // setup-env.sh 就有一条 `echo "    ./gradlew testDebugUnitTest"` 的用法提示，
                // 不排掉它这条测试会永远红，而红的是提示语、不是调用。
                if (t.startsWith("echo") || t.startsWith("info")
                        || t.startsWith("warn") || t.startsWith("printf")) {
                    continue;
                }
                if (!t.contains("./gradlew")) continue;
                sawAny = true;
                boolean forced = line.contains("--rerun-tasks")
                        || line.contains("cleanTestDebugUnitTest");
                assertTrue(path + "（" + role + "）的这条 testDebugUnitTest 没强制真跑，"
                                + "UP-TO-DATE 时一条测试都不跑却报绿：\n    " + line.trim()
                                + "\n  修法：改成 ./gradlew cleanTestDebugUnitTest testDebugUnitTest …"
                                + "（或加 --rerun-tasks）",
                        forced);
            }
            assertTrue(path + "（" + role + "）里一条 testDebugUnitTest 调用都找不到——"
                            + "要么入口改名了，这条守门已经失效，要么脚本被改坏了",
                    sawAny);
        }
    }

    /**
     * 测试直接读的仓库文件必须声明成 Test 的输入，否则改了它们任务照样 UP-TO-DATE（2026-12-05）。
     *
     * <p><b>为什么补这条</b>：2026-12-05 实测——往 `AGENTS.md` 追加一个换行，
     * `./gradlew testDebugUnitTest` 输出 `UP-TO-DATE`、2 秒结束，而
     * {@link #setupScript_exists_andDocsPointAtIt()} 恰好断言了 AGENTS.md 里有 `tools/setup-env.sh`。
     * 也就是说那条断言根本没被复核，界面却报绿。
     *
     * <p>根因：这些文件是测试用 `new File(root(), …)` 在**运行时**直接读的，
     * 不经过任何 source set，Gradle 的任务输入模型看不见它们。
     * `app/build.gradle` 原来只声明了 `inputs.dir(docs)`，另外七八个文件漏在外面。
     *
     * <p>判据：`DocsConsistencyTest` 与 `UpdateCheckerTest` 里出现的每个
     * {@code new File(root(), …)} 这类读仓库文件的写法，其目标文件都必须在 build.gradle 的 Test 输入声明里被覆盖
     * （整目录声明 `inputs.dir` 也算覆盖）。
     *
     * <p>反向验证：从 build.gradle 删掉 `inputs.dir(rootProject.file("tools"))`，这条红并点名 tools/。
     */
    @Test
    public void repoFilesReadByTests_areDeclaredAsTestInputs() throws Exception {
        String gradle = read(buildGradle());

        // 1) build.gradle 声明了哪些输入（整目录 + 单文件）
        Set<String> declaredDirs = new HashSet<>();
        Set<String> declaredFiles = new HashSet<>();
        Matcher d = Pattern.compile("inputs\\.dir\\(rootProject\\.file\\(\"([^\"]+)\"\\)\\)")
                .matcher(gradle);
        while (d.find()) declaredDirs.add(d.group(1));
        Matcher f = Pattern.compile("inputs\\.file\\(rootProject\\.file\\(\"([^\"]+)\"\\)\\)")
                .matcher(gradle);
        while (f.find()) declaredFiles.add(f.group(1));

        assertTrue("app/build.gradle 里找不到任何 inputs.dir(rootProject.file(...))，"
                + "文档/脚本改动将不再触发重跑", !declaredDirs.isEmpty());

        // 2) 测试里读了哪些仓库文件
        Set<String> readPaths = new TreeSet<>();
        for (String name : new String[]{"DocsConsistencyTest.java", "UpdateCheckerTest.java"}) {
            File tf = new File(root(), "app/src/test/java/io/github/iosephuschen/weekdayalarm/" + name);
            Matcher m = Pattern.compile("new File\\(root\\(\\), \"([^\"]+)\"\\)").matcher(read(tf));
            while (m.find()) readPaths.add(m.group(1));
        }
        assertTrue("没扫到任何 new File(root(), …) —— 测试可能改写法了，这条守门已失效",
                !readPaths.isEmpty());

        // 3) 逐个核对。
        // 排除掉本来就在 Gradle 输入模型里的路径：构建脚本（改它 Gradle 自己会重配）、
        // app/src/**（source set 的源码与资源，改了会重编）。它们不需要额外声明，
        // 要求它们声明只会让这条测试永远红。
        List<String> missing = new ArrayList<>();
        for (String p : readPaths) {
            if (p.equals("app/build.gradle") || p.equals("build.gradle")
                    || p.equals("settings.gradle") || p.startsWith("app/src/")) {
                continue;
            }
            boolean covered = declaredFiles.contains(p)
                    || declaredDirs.contains(p)
                    || declaredDirs.stream().anyMatch(dir -> p.startsWith(dir + "/"));
            if (!covered) missing.add(p);
        }
        assertTrue("这些文件被测试直接读取，却没声明成 Test 的输入——改了它们，"
                        + "testDebugUnitTest 仍是 UP-TO-DATE，测试一条不跑却报绿：\n  "
                        + String.join("\n  ", missing)
                        + "\n修法：在 app/build.gradle 的 tasks.withType(Test) 里加"
                        + " inputs.file/inputs.dir（带 PathSensitivity.RELATIVE + optional）",
                missing.isEmpty());
    }

    /**
     * 推送前隐私闸门的入口清单必须是自动发现的，不能退回手工表（2026-11-16）。
     *
     * <p>PUSH_GATE_ENTRIES 只列了 push.sh / push_via_api.py 两个，新增第三条通道
     * 忘了登记就没人查。这里锁住自动发现的实现别被悄悄删掉；真正的红绿验证由
     * check_privacy.py 自己跑（造一个未登记的假入口，撤掉自动发现就不拦）。
     */
    @Test
    public void privacyGate_discoversPushEntriesNotJustHardcoded() throws Exception {
        String py = read(new File(root(), "tools/check_privacy.py"));
        assertTrue("check_privacy.py 缺自动发现入口的实现",
                py.contains("def discover_push_entries()"));
        assertTrue("scan_push_gates 没把自动发现结果并进检查清单",
                py.contains("entries = sorted(discovered | set(PUSH_GATE_ENTRIES))"));
        assertTrue("强特征失效时缺地板自检，会静默退化成只查手工表",
                py.contains("自动发现没命中这个已知入口"));
        assertTrue("闸门判定没排除注释行，注释里提一句 check_privacy.py 就能骗过",
                py.contains("def code_text("));
    }

    /**
     * `docs/README.md` 的文档索引表必须与实际 docs 目录下的 md 文件一一对应。
     *
     * <p>2026-12-05 起守这条；2026-12-10 把索引表从 `docs/项目状态.md` 第 1 节搬到
     * `docs/README.md`（单独成文，唯一出处），这条守门跟着改读新文件，"README.md" 本身
     * 是索引、不登记自己，所以要从「实际文件」里排除。
     *
     * <p><b>为什么补这条</b>：2026-12-05 清理 docs 时发现，索引表漏登记了 3 份文件
     * （`协作细节.md`、`方案存档.md`、`验机清单.md`）——它们早就在仓库里，
     * 但表里没有，接手的人翻索引会以为不存在。同时删掉 1 份文档后表里还留着它的行，
     * 指向一个不存在的文件。两个方向的错都只在「有人正好对着 ls 逐行核」时才会被发现。
     *
     * <p>索引表是「docs 里有什么、什么时候读」的唯一入口。它一旦漂了，
     * 后果不是报错，而是**有人找不到该读的文档**——比测试红更难发现。
     *
     * <p>判据两个方向都查：表里有而文件没有 = 失效行；文件有而表里没有 = 漏登记。
     * 新增或删除 docs 文件时必须同步改这张表，否则这里红并列出差集。
     *
     * <p>反向验证：删掉表里任一行 → 红并点名该文件；往 docs/ 放一个新 md 不入表 → 红。
     */
    @Test
    public void docsIndexTable_matchesActualFiles() throws Exception {
        String status = read(new File(docs(), "README.md"));

        // 索引表：连续的 `| \`xxx.md\` | 职责 | 谁看 |` 行。
        // 只认第一列是反引号包住的 .md 名的行，避免把正文里其它表格算进来。
        Set<String> indexed = new TreeSet<>();
        Matcher row = Pattern.compile("(?m)^\\|\\s*`([^`]+\\.md)`\\s*\\|").matcher(status);
        while (row.find()) indexed.add(row.group(1));

        assertTrue("docs/README.md 里一条 `| `xxx.md` | …` 形式的索引行都没扫到——"
                + "表格格式可能改了，这条守门已失效", !indexed.isEmpty());

        Set<String> actual = new TreeSet<>();
        File[] fs = docs().listFiles();
        assertTrue("读不到 docs/ 目录", fs != null);
        for (File f : fs) {
            if (f.isFile() && f.getName().endsWith(".md") && !f.getName().equals("README.md")) actual.add(f.getName());
        }
        assertTrue("docs/ 下一个 md 都没有，路径判断可能出错", !actual.isEmpty());

        Set<String> stale = new TreeSet<>(indexed);
        stale.removeAll(actual);
        Set<String> missing = new TreeSet<>(actual);
        missing.removeAll(indexed);

        List<String> problems = new ArrayList<>();
        for (String s : stale) {
            problems.add("  表里有、文件已不存在：" + s + "（删文档时漏删索引行）");
        }
        for (String s : missing) {
            problems.add("  文件存在、表里没登记：" + s + "（新增文档时漏加索引行）");
        }
        assertTrue("docs/README.md 的文档索引表与实际文件对不上：\n"
                        + String.join("\n", problems)
                        + "\n索引表是「docs 里有什么、什么时候读」的唯一入口，"
                        + "漂了不会报错，只会让人找不到该读的文档。"
                        + "\n修法：同步 docs/README.md 那张表（文件 / 职责 / 谁看 三列）",
                problems.isEmpty());
    }

    /**
     * `AGENTS.md` 指向的「五项判定」必须在 `docs/协作细节.md` §六 里真的有（2026-12-30）。
     *
     * <p>2026-12-02 把 AGENTS 原第六节搬进 `docs/协作细节.md` 时漏了表，只留下
     * 「上表五项判定是应然」这句话；`AGENTS.md` 至今仍写着「五项判定见 §六」，
     * 新会话按指针读过去找不到判定。`check_agents.py` 只查路径存在，拦不住这种丢失。
     */
    @Test
    public void guidePageFiveDeterminations_stayInDetailDoc() throws Exception {
        String agents = read(new File(root(), "AGENTS.md"));
        assertTrue("AGENTS.md 不再指向「引导页 = 默认值确认页」一节的「五项判定」",
                agents.contains("五项判定") && agents.contains("引导页 = 默认值确认页"));

        String detail = read(new File(docs(), "协作细节.md"));
        int start = detail.indexOf("## §六 ");
        assertTrue("docs/协作细节.md 缺少 §六 引导页定位一节", start >= 0);
        int next = detail.indexOf("\n## ", start + 1);
        String section = next > start ? detail.substring(start, next) : detail.substring(start);
        assertTrue("§六 丢了「两条判据」", section.contains("**两条判据**"));
        for (String item : new String[]{"班表（第 1 屏五卡）", "闹钟时间", "重复规则", "响铃细节", "自定义（自己排一周）"}) {
            assertTrue("§六 的五项判定表缺了「" + item + "」这一行",
                    section.contains("| " + item + " |"));
        }
    }

    private static List<File> javaFiles(File dir) {
        List<File> out = new ArrayList<>();
        File[] fs = dir.listFiles();
        if (fs == null) return out;
        for (File f : fs) {
            if (f.isDirectory()) out.addAll(javaFiles(f));
            else if (f.getName().endsWith(".java")) out.add(f);
        }
        return out;
    }
}
