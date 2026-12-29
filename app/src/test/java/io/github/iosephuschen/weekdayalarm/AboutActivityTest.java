package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;

/**
 * 关于页（v0.87.1）。
 *
 * <p>这一页存在的理由不是「开源项目该有个关于」，而是<b>免责声明必须有地方放</b>：
 * 闹钟能不能响，取决于系统后台策略、厂商省电设置、权限是否被撤销，这些都不由本应用控制。
 * 不写清楚，等于默认承诺「一定响」——而闹钟恰恰是「响不了会误事」的那类工具。
 *
 * <p>所以这里的断言重点不在「页面能打开」，而在<b>那几句最该被读到的话确实在</b>：
 * 「另设备用闹钟」「不收集个人信息」。改文案时如果把它们删掉，测试会红。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class AboutActivityTest {

    private Context ctx() {
        return ApplicationProvider.getApplicationContext();
    }

    @Before
    public void setUp() {
        ctx().getSharedPreferences("weekday_alarm", Context.MODE_PRIVATE)
                .edit().clear().commit();
        // 每个用例开始前清掉崩溃日志，免得上一个用例留下的文件影响判断
        File dir = ctx().getExternalFilesDir(null);
        if (dir != null) {
            File[] all = dir.listFiles((d, n) -> n.startsWith("crash-"));
            if (all != null) for (File f : all) f.delete();
        }
    }

    private AboutActivity open() {
        ActivityController<AboutActivity> ctl =
                Robolectric.buildActivity(AboutActivity.class).setup();
        ShadowLooper.idleMainLooper();
        return ctl.get();
    }

    private static String allText(View root) {
        StringBuilder sb = new StringBuilder();
        collect(root, sb);
        return sb.toString();
    }

    private static void collect(View v, StringBuilder sb) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null) sb.append(t).append('\n');
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), sb);
        }
    }

    /** 版本号要带 versionCode——反馈问题时靠它对齐 mapping。 */
    @Test
    public void versionIsShownWithCode() throws Exception {
        AboutActivity a = open();
        TextView v = a.findViewById(R.id.tv_version);
        assertNotNull(v);
        String expect = "v" + a.getPackageManager()
                .getPackageInfo(a.getPackageName(), 0).versionName
                + " (" + BuildConfig.VERSION_CODE + ")";
        assertEquals(expect, v.getText().toString());
    }

    /** 五行都在，且都点得动。 */
    @Test
    public void allRowsExist() {
        AboutActivity a = open();
        int[] ids = {R.id.row_source, R.id.row_license, R.id.row_disclaimer,
                R.id.row_privacy, R.id.row_export_crash};
        for (int id : ids) {
            View v = a.findViewById(id);
            assertNotNull("缺了这一行：" + id, v);
            assertTrue("这一行应可点", v.isClickable());
        }
    }

    /**
     * 免责声明必须说清两件事：能不能响不由本应用决定；重要场合要另设闹钟。
     *
     * <p>这两句是这一页存在的全部理由。改文案时删掉任何一句，这条就红。
     */
    @Test
    public void disclaimerSaysItIsNotGuaranteed() {
        AboutActivity a = open();
        a.findViewById(R.id.row_disclaimer).performClick();
        ShadowLooper.idleMainLooper();

        Dialog d = ShadowAlertDialog.getLatestDialog();
        assertNotNull("点「免责声明」应弹出内容", d);
        String text = allText(d.getWindow().getDecorView());
        assertTrue("要说清响铃取决于系统策略，实际：" + text,
                text.contains("后台管理策略") || text.contains("系统"));
        assertTrue("要建议重要场合另设备用闹钟，实际：" + text, text.contains("备用闹钟"));
        assertTrue("要说明数据只存本机", text.contains("只存在本机"));
    }

    /** 隐私说明：不收集、唯一的网络请求是拉节假日。 */
    @Test
    public void privacyStatesNoCollection() {
        AboutActivity a = open();
        a.findViewById(R.id.row_privacy).performClick();
        ShadowLooper.idleMainLooper();

        Dialog d = ShadowAlertDialog.getLatestDialog();
        assertNotNull(d);
        String text = allText(d.getWindow().getDecorView());
        assertTrue("应说明不收集个人信息", text.contains("不收集"));
        assertTrue("应说明唯一的网络请求", text.contains("节假日"));
    }

    /** 许可说明：MITNC-1.1 + 第三方依赖 AndroidX / Shizuku。 */
    @Test
    public void licenseMentionsMitncAndAndroidx() {
        AboutActivity a = open();
        a.findViewById(R.id.row_license).performClick();
        ShadowLooper.idleMainLooper();

        Dialog d = ShadowAlertDialog.getLatestDialog();
        assertNotNull(d);
        String text = allText(d.getWindow().getDecorView());
        assertTrue(text.contains("MITNC-1.1"));
        assertTrue("1.1 改名 No Capture，要写清不是非商业", text.contains("MIT + No Capture"));
        assertFalse("1.1 不再点名 Anthropic / NO CLAUDE", text.contains("NO CLAUDE") || text.contains("Anthropic"));
        assertTrue(text.contains("AndroidX"));
        assertTrue(text.contains("Shizuku API（MIT License"));
    }

    /**
     * 没有崩溃记录时，点导出给一句说明，不生成空文件。
     *
     * <p>空文件发到 issue 里只会让人困惑「这是什么」。
     */
    @Test
    public void exportCrash_withoutLogs_showsNotice() {
        AboutActivity a = open();
        a.findViewById(R.id.row_export_crash).performClick();
        ShadowLooper.idleMainLooper();

        Dialog d = ShadowAlertDialog.getLatestDialog();
        assertNotNull("没有崩溃记录时应给提示", d);
        String text = allText(d.getWindow().getDecorView());
        assertTrue("应说明这里没有记录，实际：" + text,
                text.contains("还没有") || text.contains("没有崩溃"));
        // 没有内容就不该弹文件选择器——上面那个对话框已经说明情况了
    }

    /**
     * 关于页不该再写自我介绍了（v0.92.1）。
     *
     * <p>v0.92.0 加过一段 about_intro，用户 2026-10-30 看过之后的原话是
     * 「不要介绍了，加了介绍反而不简洁」。这条测试把它钉死：将来谁再想
     * 「顺手给关于页加段说明」，先看这条，别再往回加。
     */
    @Test
    public void aboutPage_hasNoSelfIntroduction() {
        String page = allText(open().getWindow().getDecorView());
        assertFalse("关于页不该有简介段落，实际出现「按大小周」：" + page, page.contains("按大小周"));
        assertFalse("也不该有「卸载即清空」这类介绍句：" + page, page.contains("卸载即清空"));
    }

    /**
     * 崩溃日志的导出文件名（v0.92.0）：跟配置备份统一成中文前缀。
     *
     * <p>原来是 {@code weekday-alarm-crash-20261029-2210.txt}，和隔壁
     * {@code 打工人闹钟-配置-….json} 在同一个 Download 目录里各说各的语言。
     */
    @Test
    public void crashExportName_matchesBackupNaming() throws Exception {
        String src = readSource("AboutActivity.java");
        assertTrue("导出名要以「打工人闹钟-崩溃日志-」开头", src.contains("打工人闹钟-崩溃日志-"));
        assertFalse("旧的 weekday-alarm-crash- 前缀不该再出现",
                src.contains("\"weekday-alarm-crash-\""));
        assertTrue("日期格式要和配置备份一致（yyyy-MM-dd_HHmm）",
                src.contains("yyyy-MM-dd_HHmm"));
    }

    /** 从仓库根读源码（Robolectric 的工作目录可能是 app/）。 */
    private static String readSource(String name) throws Exception {
        java.io.File dir = new java.io.File("").getAbsoluteFile();
        while (dir != null && !new java.io.File(dir, "app/src/main").isDirectory()) {
            dir = dir.getParentFile();
        }
        assertNotNull("找不到仓库根目录", dir);
        java.io.File f = new java.io.File(dir,
                "app/src/main/java/io/github/iosephuschen/weekdayalarm/" + name);
        return new String(java.nio.file.Files.readAllBytes(f.toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
    }

    // ================= 检查更新：查完之后那一行不能停在「检查中…」（2026-12-05）=================

    /**
     * 查到新版本、弹框、用户点空白关掉——那一行必须是「vX 可更新」，不能停在「检查中…」。
     *
     * <p><b>这是用户 2026-12-05 报的现场</b>：点「检查更新」→ 有新版弹框（对）→ 点空白
     * 关掉 → 那行仍写「检查中…」，返回再进才正常（{@code onResume} 重刷）。
     *
     * <p><b>根因</b>：回调里 {@code AVAILABLE} 分支 {@code showUpdateDialog(); return;}
     * 直接返回，跳过了 {@code refreshUpdateLabel()}。对话框一关，界面上就只剩开查时
     * 写进去的「检查中…」——它已经没人会去改了。
     *
     * <p><b>为什么这条在旧代码上会红</b>：旧代码在 {@code AVAILABLE} 时提前 return，
     * 标签保持 {@code about_check_update_checking}；这里断言它等于「v9.9.9 可更新」。
     *
     * <p>用 {@link UpdateChecker#setFetchForTest} 换掉网络层，其余（解析、判新、写
     * Prefs、回调切主线程）全是真代码——要验的正是这一段。
     */
    @Test
    public void checkUpdate_available_clearsCheckingLabelAfterDialogDismissed() {
        Context ctx = ctx();
        Prefs.clearKnownUpdate(ctx);
        // 远程报一个比本地高的版本：AVAILABLE 必走
        final String body = "{\"versionCode\":" + (BuildConfig.VERSION_CODE + 1)
                + ",\"versionName\":\"9.9.9\"}";
        UpdateChecker.setFetchForTest(url -> body);
        try {
            AboutActivity a = open();
            TextView value = a.findViewById(R.id.tv_check_update_value);
            assertEquals("开查前不该有「可更新」", "", value.getText().toString());

            a.findViewById(R.id.row_check_update).performClick();
            ShadowLooper.idleMainLooper();
            // 检查跑在后台线程，回调再 post 回主线程；轮询到标签不再是「检查中…」
            long deadline = System.currentTimeMillis() + 5000;
            while (System.currentTimeMillis() < deadline
                    && ctx.getString(R.string.about_check_update_checking)
                            .contentEquals(value.getText())) {
                ShadowLooper.idleMainLooper();
                try {
                    Thread.sleep(20);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

            assertEquals("查到新版本后那一行应写「v9.9.9 可更新」，不能停在「检查中…」",
                    "v9.9.9 可更新", value.getText().toString());

            // 弹框确实出来了（不然这条测的就不是用户报的那个现场）
            Dialog d = ShadowAlertDialog.getLatestDialog();
            assertNotNull("查到新版本应弹更新框", d);
            // 用户点空白关掉
            d.dismiss();
            ShadowLooper.idleMainLooper();

            assertEquals("关掉弹框后那一行仍是「v9.9.9 可更新」",
                    "v9.9.9 可更新", value.getText().toString());
            assertTrue("关掉弹框后那行要能再点——它被 setEnabled(false) 关过一次",
                    a.findViewById(R.id.row_check_update).isEnabled());
        } finally {
            UpdateChecker.resetFetchForTest();
            Prefs.clearKnownUpdate(ctx);
        }
    }

    /**
     * 查到没更新 / 查失败时，同样不能停在「检查中…」。
     *
     * <p>这两条在旧代码上本来就是绿的（它们不走提前 return），留着是为了钉住
     * 「三种结果都必须自己把标签改掉」——只钉 AVAILABLE 那条，将来谁把刷新
     * 挪回分支里，另外两条也一起坏。
     */
    @Test
    public void checkUpdate_upToDate_clearsCheckingLabel() {
        Context ctx = ctx();
        Prefs.clearKnownUpdate(ctx);
        UpdateChecker.setFetchForTest(url -> "{\"versionCode\":1,\"versionName\":\"0.0.1\"}");
        try {
            AboutActivity a = open();
            TextView value = a.findViewById(R.id.tv_check_update_value);
            a.findViewById(R.id.row_check_update).performClick();
            awaitNotChecking(ctx, value);
            assertEquals("没更新时值留空", "", value.getText().toString());
            assertTrue(a.findViewById(R.id.row_check_update).isEnabled());
        } finally {
            UpdateChecker.resetFetchForTest();
        }
    }

    @Test
    public void checkUpdate_failed_clearsCheckingLabel() {
        Context ctx = ctx();
        Prefs.clearKnownUpdate(ctx);
        UpdateChecker.setFetchForTest(url -> null);
        try {
            AboutActivity a = open();
            TextView value = a.findViewById(R.id.tv_check_update_value);
            a.findViewById(R.id.row_check_update).performClick();
            awaitNotChecking(ctx, value);
            assertFalse("查失败不该停在「检查中…」",
                    ctx.getString(R.string.about_check_update_checking)
                            .contentEquals(value.getText()));
            assertTrue(a.findViewById(R.id.row_check_update).isEnabled());
        } finally {
            UpdateChecker.resetFetchForTest();
        }
    }

    /** 等到标签不再是「检查中…」（检查走后台线程 + post 回主线程）。 */
    private void awaitNotChecking(Context ctx, TextView value) {
        String checking = ctx.getString(R.string.about_check_update_checking);
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline
                && checking.contentEquals(value.getText())) {
            ShadowLooper.idleMainLooper();
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }
}
