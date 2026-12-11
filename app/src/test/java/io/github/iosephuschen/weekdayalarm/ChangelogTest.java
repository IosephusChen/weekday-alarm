package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 更新日志：数据自检 + 「升级后不再弹窗」的钉子。
 *
 * <p>v0.29.0 起，升级后首启会弹一次本次更新；v1.0.2 把它撤了——同一份内容在关于页
 * 「检查更新」已经看过一遍，更新后再弹一次，用户唯一能做的就是点「知道了」。
 * 下面三条钉住现状：升级、全新安装、同版本重开，主页都不出现日志弹窗。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class ChangelogTest {

    private Context ctx() {
        return ApplicationProvider.getApplicationContext();
    }

    /** 清空数据并把「上次运行版本」设成指定值（0 = 全新安装）。 */
    private void seed(int lastRunVersion) {
        ctx().getSharedPreferences("weekday_alarm", Context.MODE_PRIVATE)
                .edit().clear().commit();
        Prefs.setLastRunVersion(ctx(), lastRunVersion);
        // 关掉引导与新手页，避免干扰「有没有弹窗」的判断
        Prefs.setGuideSeen(ctx(), true);
        Prefs.setOnboardDone(ctx(), true);
    }

    private static boolean containsText(View root, String needle) {
        if (root instanceof TextView) {
            CharSequence t = ((TextView) root).getText();
            if (t != null && t.toString().contains(needle)) return true;
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsText(g.getChildAt(i), needle)) return true;
            }
        }
        return false;
    }

    /**
     * 等升级弹窗出现 / 确认它不出现（v0.82.0 补）。
     *
     * <p>弹窗不是 onCreate 里同步建的：v0.73.3 把重排挪到后台线程后，弹窗也由那条线程
     * 建好后 {@code runOnUiThread} 过来。单次 {@code idleMainLooper()} 不保证赶在它 post
     * 之前——机器慢一点，「应弹出」的用例会红，「不该弹」的用例反而会假绿。
     * 所以两边都等：要弹的等它出现，不该弹的等一小会儿确认它没来。
     */
    private static Dialog awaitDialog(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        do {
            ShadowLooper.idleMainLooper();
            Dialog d = ShadowAlertDialog.getLatestDialog();
            if (d != null) return d;
            try {
                Thread.sleep(20);
            } catch (InterruptedException ignore) {
                Thread.currentThread().interrupt();
            }
        } while (System.currentTimeMillis() < deadline);
        return null;
    }

    /** 深度优先找第一个文案含 {@code needle} 的 TextView；找不到返回 null。 */
    private static TextView findText(View root, String needle) {
        if (root instanceof TextView) {
            CharSequence t = ((TextView) root).getText();
            if (t != null && t.toString().contains(needle)) return (TextView) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView hit = findText(g.getChildAt(i), needle);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    @Test
    public void entries_areNewestFirstWithUniqueCodes() {
        List<Changelog.Entry> all = Changelog.all(ctx());
        assertTrue("至少要收录一版", all.size() > 1);
        Set<Integer> codes = new HashSet<>();
        int prev = Integer.MAX_VALUE;
        for (Changelog.Entry e : all) {
            assertTrue("版本应从新到旧排列：" + e.version, e.code < prev);
            prev = e.code;
            assertTrue("versionCode 不能重复：" + e.code, codes.add(e.code));
        }
    }

    @Test
    public void everyEntry_hasTitleAndAtLeastOnePoint() {
        for (Changelog.Entry e : Changelog.all(ctx())) {
            assertFalse("版本标题不能为空：" + e.version, e.title.trim().isEmpty());
            assertTrue("每版至少一条要点：" + e.version, e.points.length >= 1);
            for (String p : e.points) {
                assertFalse("要点不能为空：" + e.version, p.trim().isEmpty());
            }
        }
    }

    /**
     * 最近 20 版：每条要点不超过 45 字，一版最多四条（v0.80.4）。
     *
     * <p>类注释里从 v0.40.0 就写着「每条要点一行说完，一版最多三四条」，但没有测试守，
     * 于是慢慢长回去了——2026-10-26 一查，最近 20 版里有 15 版最长那条超过 80 字，
     * 0.80.1 那版五条加起来 520 字，一屏放不下两版。用户原话：「更新日志里的文案太长了」。
     *
     * <p>为什么是 45：手机上一行放得下约 22 个汉字，45 字正好两行；超过就要三行，
     * 一版四条加起来顶满一屏。标题单独限 18 字——卡片标题是 15sp 粗体，可用宽约 296dp，
     * 19 个字就开始折行，标题一折整张卡的高度就乱了。
     *
     * <p>为什么只守最近 20 版：老版本没人往回翻，而且它们的详细取舍都在
     * {@code docs/更新日志.md} 里，压掉反而丢线索。
     */
    @Test
    public void latestEntries_stayShort() {
        List<Changelog.Entry> all = Changelog.all(ctx());
        for (Changelog.Entry e : all.subList(0, Math.min(20, all.size()))) {
            assertTrue("标题不超过 18 字（一行放得下），v" + e.version + " 有 "
                            + e.title.length() + " 字：" + e.title,
                    e.title.length() <= 18);
            assertTrue("一版最多 4 条要点，v" + e.version + " 有 " + e.points.length + " 条",
                    e.points.length <= 4);
            for (String p : e.points) {
                assertTrue("每条要点不超过 45 字，v" + e.version + " 这条 " + p.length()
                                + " 字：" + p,
                        p.length() <= 45);
            }
        }
    }

    /** 当前安装包的 versionCode，从 PackageManager 读，避免每发一版就来改测试。 */
    private int installedCode() {
        try {
            return (int) ctx().getPackageManager()
                    .getPackageInfo(ctx().getPackageName(), 0).getLongVersionCode();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** 发版时最容易忘的一步：把新版本写进日志。这条断言就是提醒。 */
    @Test
    public void newestEntry_matchesInstalledVersionCode() throws Exception {
        assertEquals("最新一条更新日志的 code 应与 build.gradle 的 versionCode 一致",
                installedCode(), Changelog.all(ctx()).get(0).code);
    }

    /** 每版都标日期，格式统一 yyyy/MM/dd，方便一眼看出新旧。 */
    @Test
    public void everyEntry_hasIsoLikeDate() {
        for (Changelog.Entry e : Changelog.all(ctx())) {
            assertTrue("日期格式应为 yyyy/MM/dd：" + e.version + " → " + e.date,
                    e.date.matches("\\d{4}/\\d{2}/\\d{2}"));
        }
    }

    /**
     * v1.0.2：升级后不再弹更新日志。
     *
     * <p>这条钉的是「撤掉」本身——把 MainActivity 里那段 show 加回去，它立刻变红。
     * 同时确认升级检测还在：last_run_version 必须写成当前版本，否则每次启动都会
     * 当成一次升级，把重排和清通知再跑一遍。
     */
    @Test
    public void upgrade_doesNotShowChangelog() {
        seed(installedCode() - 1);   // 上一版，模拟升级
        ActivityController<MainActivity> ctl =
                Robolectric.buildActivity(MainActivity.class).setup();
        ShadowLooper.idleMainLooper();

        assertNull("升级后不该再弹更新日志", awaitDialog(2000));
        assertEquals("升级检测本身要留着：上次运行版本应更新为当前",
                installedCode(), Prefs.getLastRunVersion(ctx()));
        ctl.pause().stop().destroy();
    }

    @Test
    public void freshInstall_doesNotShowDialog() {
        seed(0);    // 全新安装：上次运行版本为 0
        ActivityController<MainActivity> ctl =
                Robolectric.buildActivity(MainActivity.class).setup();
        ShadowLooper.idleMainLooper();

        assertNull("首次安装不该弹更新日志", awaitDialog(400));
        ctl.pause().stop().destroy();
    }

    @Test
    public void sameVersion_doesNotShowAgain() {
        seed(installedCode());   // 已经是这一版，且弹过
        ActivityController<MainActivity> ctl =
                Robolectric.buildActivity(MainActivity.class).setup();
        ShadowLooper.idleMainLooper();

        assertNull("同一版本再次打开不该重复弹", awaitDialog(400));
        ctl.pause().stop().destroy();
    }

    /**
     * v0.30.0：v0.22.0 起的十几版其实是同一天赶出来的，日期统一成 2026/10/20；
     * 列表里第二张起的同日卡片只写「同日」，不把同一个日期印十几遍。
     */
    @Test
    public void sameDayEntries_collapseToTongRi() {
        for (Changelog.Entry e : Changelog.all(ctx())) {
            // code 42~73（v0.22.0 ~ v0.39.0）都是 2026/10/20 那一天赶出来的；
            // 之后的版本按实际日期写，这条断言不该把未来也钉死在那天。
            // 2026-10-26 versionCode 重排后区间跟着变（旧号 42~78 → 新号 42~73）
            if (e.code >= 42 && e.code <= 73) {
                assertEquals("v0.22.0 起都是同一天开发的：" + e.version,
                        "2026/10/20", e.date);
            }
        }
        LinearLayout box = new LinearLayout(ctx());
        Changelog.renderInto(ctx(), box, Changelog.all(ctx()), installedCode());
        assertEquals(Changelog.all(ctx()).size(), box.getChildCount());
        // 按「与上一张卡是否同日」来判断，不写死具体日期，也不写死第几张——
        // 同一天赶出来的版本会连着好几张（v0.39.1 / .3 / .4 都是 10/21），
        // 断言「第 N 张换日」这种写法，下次再加一版同日的就红了
        Changelog.Entry newest = Changelog.all(ctx()).get(0);
        // v1.23.6：界面写「2026年11月7日」，数据仍是 yyyy/MM/dd
        assertTrue("最新一版应印完整日期",
                containsText(box.getChildAt(0), Changelog.displayDate(newest.date)));
        String prevDate = newest.date;
        for (int i = 1; i < Changelog.all(ctx()).size(); i++) {
            Changelog.Entry e = Changelog.all(ctx()).get(i);
            // meta 行按内容找（含 versionCode 的那个 TextView），不按下标——
            // v0.76.5 起卡片头部是「版本徽章 + 标题」两列、条目是悬挂缩进行，
            // 子视图不再全是 TextView，写死下标一改结构就红
            TextView meta = findText((View) box.getChildAt(i), "versionCode");
            assertNotNull("卡片里应有一行 meta（日期 · versionCode）：v" + e.version, meta);
            String text = meta.getText().toString();
            if (e.date.equals(prevDate)) {
                assertTrue("与上一张同日应写「同日」：v" + e.version + " 实际：" + text,
                        text.startsWith("同日"));
                assertFalse("同日不该重复印日期：v" + e.version + " 实际：" + text,
                        text.contains(Changelog.displayDate(e.date)));
            } else {
                assertTrue("换了一天就该重新印日期：v" + e.version + " 实际：" + text,
                        text.contains(Changelog.displayDate(e.date)));
            }
            prevDate = e.date;
        }
    }

    /**
     * v0.56.5：更新日志页改成首帧只画一批。
     *
     * <p>背景：114 版一次性 inflate 约 570 个 View，进页面会卡一下。
     */
    @Test
    public void page_rendersOnlyFirstChunkOnOpen() {
        List<Changelog.Entry> all = Changelog.all(ctx());
        assertTrue("条目数应多于一页，否则这条断言没有意义", all.size() > Changelog.PAGE_SIZE);

        ActivityController<ChangelogActivity> ctl =
                Robolectric.buildActivity(ChangelogActivity.class).setup();
        LinearLayout box = ctl.get().findViewById(R.id.ll_changelog);
        assertEquals("首帧只该画一批", Changelog.PAGE_SIZE, box.getChildCount());
        ctl.pause().stop().destroy();
    }

    /**
     * v0.76.5：版本号做成徽章，当前版本卡带「当前版本」徽章。
     *
     * <p>原来「v0.76.4  标题」是一行整TextView，扫一页找「现在看到第几版」
     * 得逐行读前几个字符；「当前版本」也只是 meta 行里的一段文字，容易扫过去。
     * 徽章化之后这两件事都该在——逐卡钉，别只钉第一张。
     */
    @Test
    public void cards_carryVersionPill_andOnlyCurrentHasBadge() {
        List<Changelog.Entry> all = Changelog.all(ctx());
        int code = installedCode();
        LinearLayout box = new LinearLayout(ctx());
        Changelog.renderInto(ctx(), box, all, code);

        for (int i = 0; i < all.size(); i++) {
            View card = box.getChildAt(i);
            Changelog.Entry e = all.get(i);
            // 按整段文案钉：要点里可能提到别的版本号或「当前版本」四个字
            // （v0.76.6 的要点就写着「『当前版本』徽章都不画」），
            // 子串匹配会把正文当成徽章，v0.77.0 发版时真红过一次
            List<String> leaves = textLeaves(card);
            assertTrue("每张卡都应有版本徽章：v" + e.version,
                    leaves.contains("v" + e.version));
            assertEquals("只有当前版本卡带「当前版本」徽章：v" + e.version,
                    e.code == code, leaves.contains("当前版本"));
        }
    }

    /**
     * 分批画与一次性画必须完全等价——包括跨批次边界的「同日」判断。
     *
     * <p>这条是分页改造的安全网：如果哪次改了分页大小或「同日」的取值方式，
     * 导致某一批的第一张卡把日期写错，这里就会红。
     */
    @Test
    public void pagedAppend_equalsFullRender() {
        List<Changelog.Entry> all = Changelog.all(ctx());
        int code = installedCode();

        LinearLayout full = new LinearLayout(ctx());
        Changelog.renderInto(ctx(), full, all, code);

        LinearLayout paged = new LinearLayout(ctx());
        int guard = 0;
        int next = 0;
        while (next < all.size() && guard++ < 1000) {
            next = Changelog.appendInto(ctx(), paged, all, next, Changelog.PAGE_SIZE, code);
        }

        assertEquals("分批画完的卡数应与一次性画一致",
                full.getChildCount(), paged.getChildCount());
        for (int i = 0; i < full.getChildCount(); i++) {
            // v0.76.5 起卡片里有 LinearLayout 子行（徽章 + 标题两列、悬挂缩进条目），
            // 不再逐子 cast TextView，改成按「文本叶」顺序对比——结构怎么调都不红，
            // 但文案差一个字符就红
            assertEquals("第 " + i + " 张卡的文案应一致",
                    textLeaves((View) full.getChildAt(i)),
                    textLeaves((View) paged.getChildAt(i)));
        }
    }

    /** 深度优先收集视图树里所有 TextView 的文案，按出现顺序。 */
    private static List<String> textLeaves(View root) {
        List<String> out = new ArrayList<>();
        collectText(root, out);
        return out;
    }

    private static void collectText(View root, List<String> out) {
        if (root instanceof TextView) {
            CharSequence t = ((TextView) root).getText();
            out.add(t == null ? "" : t.toString());
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectText(g.getChildAt(i), out);
            }
        }
    }

    /**
     * 接线测试：滚动到底部附近必须真的追加下一批，而不只是 appendInto 本身正确。
     */
    @Test
    public void scrollingNearBottom_appendsNextChunk() {
        ActivityController<ChangelogActivity> ctl =
                Robolectric.buildActivity(ChangelogActivity.class).setup();
        ChangelogActivity a = ctl.get();
        LinearLayout box = a.findViewById(R.id.ll_changelog);
        android.widget.ScrollView sv = a.findViewById(R.id.sv_changelog);
        assertEquals(Changelog.PAGE_SIZE, box.getChildCount());

        sv.scrollTo(0, Math.max(0, box.getHeight()));
        ShadowLooper.idleMainLooper();

        assertEquals("滚到底部应再追加一批", Changelog.PAGE_SIZE * 2, box.getChildCount());
        ctl.pause().stop().destroy();
    }

    @Test
    public void appendInto_returnsEndIndexAndStopsAtTail() {
        List<Changelog.Entry> all = Changelog.all(ctx());
        LinearLayout box = new LinearLayout(ctx());

        int next = Changelog.appendInto(ctx(), box, all, 0, 3, installedCode());
        assertEquals("应返回已画到第几条", 3, next);
        assertEquals(3, box.getChildCount());

        // 越过末尾的 count 会被夹到列表长度
        next = Changelog.appendInto(ctx(), box, all, next, 9999, installedCode());
        assertEquals(all.size(), next);
        assertEquals(all.size(), box.getChildCount());

        // 画完之后再调：返回值不变，也不再产生卡片
        assertEquals(all.size(),
                Changelog.appendInto(ctx(), box, all, next, Changelog.PAGE_SIZE, installedCode()));
        assertEquals(all.size(), box.getChildCount());
    }

    /**
     * 日志页不许把 {@code yyyy/MM/dd} 直接印给用户（v1.23.6）。
     *
     * <p>数据里存这个格式是为了排序和「同日」比对（{@code everyEntry_hasIsoLikeDate} 钉着），
     * 但屏幕上 App 其它日期都是「2026年11月」/「11月7日 周五」这一套，只有这一页写着
     * 斜杠日期，读起来像日志文件。2026-11-08 清单 A15 收到只剩这一处。
     */
    @Test
    public void changelog_rendersChineseDates() {
        assertEquals("2026年11月7日", Changelog.displayDate("2026/11/07"));
        assertEquals("2026年1月5日", Changelog.displayDate("2026/01/05"));

        LinearLayout box = new LinearLayout(ctx());
        Changelog.renderInto(ctx(), box, Changelog.all(ctx()), installedCode());
        assertFalse("整页不许出现 yyyy/MM/dd", hasSlashDate(box));
    }

    /** 递归找「四位年/两位月/两位日」的文本，用来守上面那条。 */
    private static boolean hasSlashDate(View root) {
        if (root instanceof TextView) {
            CharSequence t = ((TextView) root).getText();
            if (t != null && t.toString().matches(".*\\d{4}/\\d{2}/\\d{2}.*")) return true;
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasSlashDate(g.getChildAt(i))) return true;
            }
        }
        return false;
    }
}
