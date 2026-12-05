package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 文案与实现的一致性（v0.91.5）。
 *
 * <p>起因是 0.91.4 之后把 App 内全部字符串、README 和七份文档过了一遍，挑出十几处
 * 「说的和做的不是一回事」。这些错误有个共同点：**不会崩、不会报错、测试全绿**，
 * 只有用户读到了才会发现。所以修完必须钉住，否则下次改代码时顺手就把错话写回去了。
 *
 * <p>这里只钉三类最适合机器检查的：
 * <ul>
 *   <li>README 的权限表与 Manifest 对不上——0.91.0 加了 MODIFY_AUDIO_SETTINGS，
 *       README 还写「全部 11 条」。以后再加权限，漏写 README 会直接红；</li>
 *   <li>响铃前提醒的提示说「会弹窗」——实际锁屏上只是一张通知卡；</li>
 *   <li>导入说明说会覆盖「音量」——0.91.0 起音量根本不进备份。</li>
 * </ul>
 *
 * <p>判断「该写什么」的不是代码，是用户在那一刻看到的东西。这三条都是后者被前者带偏。
 *
 * <p>注：单测的工作目录是 `app/`，仓库根在上一级，定位方式与 {@link DocsConsistencyTest} 相同。
 */
public class WordingTest {

    private static File findRoot() {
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

    private static String read(String relative) {
        try {
            return new String(Files.readAllBytes(new File(findRoot(), relative).toPath()),
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("读不到 " + relative, e);
        }
    }

    /**
     * v1.27.0 反转：`allowBackup` 必须开着。
     *
     * <p>v1.23.36 曾把它关掉，理由是「别让作息留在云备份里」。2026-11-13 用户决定
     * 「全部允许」——换手机时闹钟、班表、请假/加班要能跟着搬家，而不是只能靠导出配置。
     * 这条断言因此从钉 `false` 改成钉 `true`，并保留那条防止写回 false 的反向断言。
     */
    @Test
    public void manifest_allowBackupOn() {
        String manifest = read("app/src/main/AndroidManifest.xml");
        assertTrue("allowBackup 必须显式写成 true，否则换机不迁移",
                manifest.contains("android:allowBackup=\"true\""));
        assertFalse("不能再写回 android:allowBackup=\"false\"",
                manifest.contains("android:allowBackup=\"false\""));
    }

    /**
     * README 的权限表必须和 Manifest 完全一致。
     *
     * <p>只比「名字集合」，不比顺序和描述文字——那两条改了没有对错，写死反而挡住正常修改。
     * 但多一条少一条是硬错误：README 那节的开头写着「全部 N 条，逐条对得上用途」，
     * 少一条就等于向读的人隐瞒了一个权限。
     */
    @Test
    public void readmePermissionTable_coversEveryPermissionInManifest() {
        String manifest = read("app/src/main/AndroidManifest.xml");
        Set<String> declared = new LinkedHashSet<>();
        // 2026-12-05 修正：原来只匹配 android.permission. 前缀，导致
        // moe.shizuku.manager.permission.API_V23（v1.27.7 引入）从没被检查过——
        // 测试永远绿，README 表格却漏了它。用户截图发现关于页写「没有第三方依赖」时
        // 顺带查出来的。
        //
        // 现在取「所有 uses-permission 的 android:name」，不限定前缀；比对时只比最后一段
        // （README 表格里写的是短名，如 `POST_NOTIFICATIONS`；长名如
        // `org.codeaurora.permission.POWER_OFF_ALARM` 则整串写在表里）。
        Matcher m = Pattern.compile(
                "uses-permission[^>]*android:name=\"([A-Za-z0-9_.]+)\"").matcher(manifest);
        while (m.find()) {
            // 只取最后一段（短名）参与比对。
            // README 表格里的写法是短名（`POST_NOTIFICATIONS`），只有少数写全名
            // （`org.codeaurora.permission.POWER_OFF_ALARM`）——所以比对时也按短名看，
            // 全名那条在下面单独用 contains 兜一次。
            String full = m.group(1);
            int dot = full.lastIndexOf('.');
            declared.add(dot > 0 ? full.substring(dot + 1) : full);
        }

        String readme = read("README.md");
        // 权限表在「## 权限说明」这一节内，截到下一个二级标题为止
        int from = readme.indexOf("## 权限说明");
        assertTrue("README 里找不到「## 权限说明」这一节", from >= 0);
        int to = readme.indexOf("\n## ", from + 5);
        String section = to > 0 ? readme.substring(from, to) : readme.substring(from);
        Set<String> documented = new LinkedHashSet<>();
        // 2026-12-05：原来只认 `[A-Z_]{4,}`（纯大写短名），带点的全名如
        // `org.codeaurora.permission.POWER_OFF_ALARM` 与
        // `moe.shizuku.manager.permission.API_V23` 一个都认不出。
        // 现在允许字母数字点下划线，且必须含大写字母（排除普通代码词）。
        Matcher d = Pattern.compile("`([A-Za-z0-9_.]*[A-Z][A-Za-z0-9_.]*)`").matcher(section);
        while (d.find()) documented.add(d.group(1));

        // 2026-12-05：改成「逐条确认 README 里出现过」，不再做双向集合比对。
        //
        // 为什么改：一个权限在 Manifest 里是全名、在 README 里可能写短名，两边写法不一致，
        // 集合比对必然误报。判据其实只有一条——**每条声明的权限都得在 README 里露过面**，
        // 露面的形式（短名或全名）不重要。
        // documented 里同时收短名与全名（README 两种写法都有），比对时按短名看
        Set<String> missing = new LinkedHashSet<>();
        for (String p : declared) {
            boolean hit = documented.contains(p);
            if (!hit) {
                for (String d0 : documented) {
                    if (d0.endsWith("." + p)) { hit = true; break; }
                }
            }
            if (!hit) missing.add(p);
        }

        assertEquals("README 权限表漏了：" + missing, new LinkedHashSet<String>(), missing);
        assertFalse("一条权限都没解析出来，检查正则", declared.isEmpty());
    }

    /**
     * 响铃前提醒不许再写「弹窗」。
     *
     * <p>它发的是通知：解锁使用中先滑下一条横幅，锁屏上是一张普通通知卡片，
     * 不弹整屏也不点亮屏幕。写成「主动弹窗（锁屏也能看到）」会让用户以为锁屏会亮，
     * 没亮就以为是 App 坏了——而真正的响铃页才会亮屏。
     */
    @Test
    public void preNoticeTip_doesNotClaimItPopsUp() {
        String src = read("app/src/main/java/io/github/iosephuschen/weekdayalarm/PrefDialogs.java");
        int at = src.indexOf("PRE_NOTICE_TIP");
        assertTrue("找不到 PRE_NOTICE_TIP", at >= 0);
        String block = src.substring(at, Math.min(src.length(), at + 700));
        assertFalse("响铃前提醒的提示又在说「弹窗」了——它不是弹窗，是通知",
                block.contains("主动弹窗"));
        assertTrue("这句提示必须说清锁屏上的样子", block.contains("通知卡片"));
    }

    /**
     * 导入说明不许再说会覆盖「音量」。
     *
     * <p>0.91.0 起音量直接读写系统 STREAM_ALARM，不再属于 App 的配置，
     * {@code ConfigBackup} 里连 KEY_VOLUME 都删了。文案说会覆盖，用户导入后
     * 发现音量没变，会以为导入没成功——这比不写更糟。
     */
    @Test
    public void importConfirm_noLongerClaimsToOverwriteVolume() {
        String strings = read("app/src/main/res/values/strings.xml");
        Matcher m = Pattern.compile(
                "<string name=\"import_confirm_body\">(.*?)</string>", Pattern.DOTALL).matcher(strings);
        assertTrue("找不到 import_confirm_body", m.find());
        String body = m.group(1);
        assertFalse("导入说明又写上「音量」了——它不在备份里",
                body.contains("音量铃声") || body.contains("音量、"));
        assertTrue("既然不在备份里，就该明说一句，别让用户自己发现",
                body.contains("音量不在备份里"));
    }

    /**
     * 试听诊断行里那句话不许退回「渐响中 N%」。
     *
     * <p>这一行前面已经有「系统音量 60%」，后面再跟一个「渐响中 24%」，
     * 24% 会被读成「音量掉到 24%」，正好和想表达的意思相反。
     */
    @Test
    public void diagnosticSeparatesFadeProgressFromVolume() {
        String src = read("app/src/main/java/io/github/iosephuschen/weekdayalarm/AlarmService.java");
        assertFalse("诊断行又用「渐响中」了，两个百分比并排会被读成音量",
                src.contains("\" · 渐响中 \""));
        assertTrue("诊断行必须把「渐响进度」写全", src.contains("渐响进度"));
    }

    /**
     * 列表弹窗末尾那条提示不许再长回去（v1.0.5）。
     *
     * <p>「响铃前提醒」这个弹窗有六个选项、每张卡 68dp 上下，标题 + 副标题 + 六张卡
     * 已经用掉大半屏。v0.91.5 那条提示写了 137 字：到点前怎样、锁屏什么样、
     * 顺不顺手关、占不占系统闹钟名额、上限减半到多少……用户 2026-11-01 的截图里，
     * 最后一行被裁在弹窗外面——看得见半句，读不到结论。
     *
     * <p>60 字是量出来的：12sp、360dp 宽、弹窗内边距 20dp，一行约 22 字，两行半封顶。
     * 超过就得想想是不是又在讲实现细节（「上限减半到 200」那段就是），
     * 那种话属于使用说明，不属于「选哪个」这一刻。
     */
    @Test
    public void preNoticeTip_fitsInsideTheDialog() {
        String src = read("app/src/main/java/io/github/iosephuschen/weekdayalarm/PrefDialogs.java");
        int at = src.indexOf("PRE_NOTICE_TIP =");
        assertTrue("找不到 PRE_NOTICE_TIP", at >= 0);
        String body = src.substring(at, src.indexOf(";", at));

        Matcher m = Pattern.compile("\"([^\"]*)\"").matcher(body);
        StringBuilder sb = new StringBuilder();
        while (m.find()) sb.append(m.group(1));
        String text = sb.toString();
        assertTrue("提示 " + text.length() + " 字，六个选项的弹窗放不下：" + text,
                text.length() <= 60);
        // 砍长度不能把「不响铃」这条砍掉——用户最容易被吓到的是「它自己会叫」
        assertTrue("得说清它本身不响铃", text.contains("不响铃"));
    }

    /**
     * 铃声对话框的副标题不许再长回三行（v0.91.6）。
     *
     * <p>v0.91.5 写的是「厂商的「智慧铃声」（如小爱）读不到，下面显示的是底层那条」，
     * 真机 360dp 屏上折成三行，把列表首项往下压了整整一行。12sp 下每行约 23 字，
     * 两行的量给到 38 字上限（现状 34 字，旧文案 41 字）——改文案时如果又往回加修饰词，这条会红。
     */
    @Test
    public void ringtoneSubtitle_fitsInTwoLines() {
        String src = read("app/src/main/java/io/github/iosephuschen/weekdayalarm/RingtoneDialog.java");
        int at = src.indexOf("tvSub.setText(\"点一下试听");
        assertTrue("找不到铃声对话框的副标题", at >= 0);
        int end = src.indexOf(");", at);
        assertTrue("副标题那句没有收尾", end > at);

        Matcher m = Pattern.compile("\"([^\"]*)\"").matcher(src.substring(at, end));
        StringBuilder sb = new StringBuilder();
        while (m.find()) sb.append(m.group(1));
        // 源码里的 \n 是两个字符，换成真正的换行再统计
        String text = sb.toString().replace("\\n", "\n").replace("\n", "");
        assertTrue("副标题 " + text.length() + " 字，360dp 屏上会折成三行：" + text,
                text.length() <= 38);
        assertTrue("得说清小爱那类智慧铃声读不到", text.contains("小爱"));
        assertTrue("得说清列表里是底层那条", text.contains("底层"));
    }

    /**
     * 首页标题下那行，列的是「这个闹钟认得哪些班表」（v1.11.4）。
     *
     * <p>轮班 v1.9 就做出来了，这行一直写「大小周 / 双休 / 单休」。首页 hero 卡里
     * 正显示着「12 天一轮 · 上 10 休 2」，两处对不上——列不全等于告诉轮班用户
     * 「你的排班不归它管」。这行只有一行宽，四个模式并列后放不下「系统级」，
     * 那三个字是实现口径（走 setAlarmClock），挪到使用说明里讲。
     */
    @Test
    public void homeSubtitle_listsEveryScheduleMode() {
        String xml = read("app/src/main/res/layout/activity_main.xml");
        int from = xml.indexOf("大小周 / 双休");
        assertTrue("找不到首页副标题（应从「大小周 / 双休」写起）", from >= 0);
        String line = xml.substring(from, xml.indexOf('"', from));
        for (String mode : new String[]{"双休", "单休", "大小周", "轮班"}) {
            assertTrue("首页副标题漏了「" + mode + "」：" + line, line.contains(mode));
        }
        assertTrue("这行还得说清「只在上班日响」：" + line, line.contains("上班日"));
    }

    /**
     * 常驻文案里不写「点这里」「点一下」（v1.12.0）。
     *
     * <p>可点性由视觉承担：这两页的入口是淡靛蓝强调卡 + 箭头，格子是方格本身，
     * 都已经在说「这里能点」。写进文案有两个代价：一是副标题被占满，说不清
     * 「这是给谁用的」；二是同一个入口在引导页和班表页各写一遍，很容易只改一处
     * （v1.11.4 → v1.11.5 就是这么漂开的）。
     *
     * <p>只守这两页。别处的「点这里」是另一回事——崩溃提示「点这里导出日志」、
     * 闹钟页「还没设班表，点这里填」，那里确实只有一个可点对象，提示有用。
     */
    @Test
    public void guidancePages_doNotSayClickHere() {
        for (String f : new String[]{"activity_guide.xml", "activity_week_schedule.xml"}) {
            String xml = read("app/src/main/res/layout/" + f);
            assertFalse(f + " 又写回了「点这里」", xml.contains("点这里"));
            assertFalse(f + " 又写回了「点一下」", xml.contains("点一下"));
        }
    }
}
