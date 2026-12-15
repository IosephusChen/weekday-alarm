package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.widget.SwitchCompat;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.List;

/**
 * 关机闹钟的两个界面（v1.27.0 起）。
 *
 * <p><b>v1.27.8 重构</b>：设置页那一行从「带开关」改成「纯入口」，开关和授权全部收进
 * 实验功能页（{@link LabActivity}）。原因是 v1.27.7 把开关同时放进了两处，
 * 同一件事两个出处、状态可能不同步。
 *
 * <p>所以这个类现在测两件事：
 * <ul>
 *   <li>设置页那行只报状态、点了跳转，不再有开关；</li>
 *   <li>实验功能页那行能开关、能授权，关掉时会把已交给 RTC 的那条撤回。</li>
 * </ul>
 *
 * <p>用 Robolectric 起真实 Activity，不用假 Activity，因为这里要验的正是
 * 「点了之后走的是哪条路」。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class SettingsPowerOffTest {

    private Application app;

    @Before
    public void setUp() {
        app = ApplicationProvider.getApplicationContext();
        SharedPreferences sp = app.getSharedPreferences("weekday_alarm", Context.MODE_PRIVATE);
        sp.edit().clear().commit();
        // 2026-12-09：显式收回关机闹钟权限，别依赖「上一条用例碰巧没授过」。
        // 同类里 grantedAndOn / grantedAndOff / labClickRow_turnsOn 等都会 grantPermission()，
        // 而 Robolectric 的权限状态是跨用例的静态状态——setUp 只清 SharedPreferences 时，
        // 「未授权应显示需授权」那条能否通过取决于用例执行顺序。
        // CI 上 2026-12-08 就红过一次（ShadowContextImpl:463 的 NPE），本地全量却绿；
        // 同一条 flake 在 2026-12-05 的 05635d6 上也出现过一次，与任何一次改动都无关。
        shadowOf(app).denyPermissions(PowerOffAlarm.PERMISSION);
        Prefs.setGuideSeen(app, true);
        Prefs.setOnboardDone(app, true);
        Prefs.setPowerOffArmed(app, 0L);
        Prefs.setPowerOffEnabled(app, false);
        // 2026-12-16：判定「系统不接收」（HyperOS）是静态覆盖，用例之间要清掉
        PowerOffAlarm.setBlockedForTest(null);
    }

    private SettingsActivity open() {
        ActivityController<SettingsActivity> ctl =
                Robolectric.buildActivity(SettingsActivity.class).setup();
        ShadowLooper.idleMainLooper();
        return ctl.get();
    }

    private LabActivity openLab() {
        ActivityController<LabActivity> ctl =
                Robolectric.buildActivity(LabActivity.class).setup();
        ShadowLooper.idleMainLooper();
        return ctl.get();
    }

    private void installVendor() {
        PackageInfo info = new PackageInfo();
        info.packageName = PowerOffAlarm.VENDOR_PACKAGE;
        shadowOf(app.getPackageManager()).installPackage(info);
    }

    private void grantPermission() {
        shadowOf(app).grantPermissions(PowerOffAlarm.PERMISSION);
    }

    // ================= 设置页：只报状态，不再有开关 =================

    /**
     * v1.27.8：设置页那行不该再有开关，只剩状态文字 + 箭头。
     *
     * <p>为什么用「数行里的子 View」而不是按 id 找：{@code switch_power_off} 这个 id
     * 已经从布局里删了，{@code R.id} 里根本没有它，按 id 找编译都过不了。
     * 这里改成数那一行的子节点：状态文字 + 箭头 = 2 个，多一个就说明开关回来了。
     *
     * <p>反向验证：把开关加回布局，这条会红（子节点变 3 个）。
     */
    @Test
    public void settingsRow_hasNoSwitch() {
        installVendor();
        SettingsActivity a = open();

        android.view.ViewGroup row =
                a.findViewById(R.id.row_power_off);
        assertEquals("设置页那行应当只有「标题 + 状态 + 箭头」三个子节点，"
                        + "多出来的是开关（v1.27.8 已把它收进实验功能页）",
                3, row.getChildCount());
    }

    /** 没有 vendor 应用时，右边写「这款机型不支持」，行点不动。 */
    @Test
    public void unsupported_saysSoAndIsNotClickable() {
        SettingsActivity a = open();

        TextView tv = a.findViewById(R.id.tv_power_off);
        assertEquals(View.VISIBLE, tv.getVisibility());
        assertEquals(app.getString(R.string.settings_power_off_unsupported), tv.getText().toString());
        assertFalse("不支持的机型点它没有意义",
                a.findViewById(R.id.row_power_off).isClickable());
    }

    /** 支持但没授权：写「需授权」。 */
    @Test
    public void supportedWithoutPermission_showsUngranted() {
        installVendor();
        SettingsActivity a = open();

        TextView tv = a.findViewById(R.id.tv_power_off);
        assertEquals(app.getString(R.string.settings_power_off_ungranted), tv.getText().toString());
    }

    /** 已授权且开关开着：写「已开启」。 */
    @Test
    public void grantedAndOn_showsOn() {
        installVendor();
        grantPermission();
        Prefs.setPowerOffEnabled(app, true);

        SettingsActivity a = open();

        TextView tv = a.findViewById(R.id.tv_power_off);
        assertEquals(app.getString(R.string.settings_power_off_on), tv.getText().toString());
    }

    /** 已授权但开关关着：写「已关闭」。 */
    @Test
    public void grantedAndOff_showsOff() {
        installVendor();
        grantPermission();
        Prefs.setPowerOffEnabled(app, false);

        SettingsActivity a = open();

        TextView tv = a.findViewById(R.id.tv_power_off);
        assertEquals(app.getString(R.string.settings_power_off_off), tv.getText().toString());
    }

    /**
     * v1.27.1 P2：权限在系统设置里被关掉时，偏好必须跟着写回 false。
     *
     * <p>不写回的话：界面显示「关」、偏好是「开」，之后任何一次重新授权都会把它自己
     * 打开。写回之后重新授权走的是 cancelArmed——那条才真的撤得掉。
     */
    @Test
    public void revokedPermission_writesPrefBackToOff() {
        installVendor();
        Prefs.setPowerOffEnabled(app, true);

        SettingsActivity a = open();

        assertFalse("显示是关的，偏好就不能留着开", Prefs.powerOffEnabled(app));
        assertEquals(app.getString(R.string.settings_power_off_ungranted),
                ((TextView) a.findViewById(R.id.tv_power_off)).getText().toString());
    }

    // ================= 实验功能页：开关与授权都在这儿 =================

    /** 实验页有开关，且能反映偏好。 */
    @Test
    public void labRow_hasSwitchReflectingPref() {
        installVendor();
        grantPermission();
        Prefs.setPowerOffEnabled(app, true);

        LabActivity a = openLab();

        SwitchCompat sw = a.findViewById(R.id.sw_lab_power_off);
        assertNotNull("实验页必须有开关——它是唯一的开关入口", sw);
        assertTrue(sw.isChecked());
    }

    /** 没授权时实验页的开关不可操作——点了也发不出广播。 */
    @Test
    public void labSwitch_disabledWithoutPermission() {
        installVendor();

        LabActivity a = openLab();

        SwitchCompat sw = a.findViewById(R.id.sw_lab_power_off);
        assertFalse("没授权就不该让人点开关", sw.isEnabled());
    }

    /** 点实验页那行：关 → 开，并且落盘。 */
    @Test
    public void labClickRow_turnsOn() {
        installVendor();
        grantPermission();
        LabActivity a = openLab();
        assertFalse(Prefs.powerOffEnabled(app));

        a.findViewById(R.id.row_lab_power_off).performClick();

        assertTrue("点一下应当把开关打开", Prefs.powerOffEnabled(app));
        assertTrue(((SwitchCompat) a.findViewById(R.id.sw_lab_power_off)).isChecked());
    }

    /**
     * 关掉开关时，已经交给 vendor 的那条必须当场撤回。
     *
     * <p>这是 v1.27.0 的核心承诺：开关不只是「以后不再下发」，而是「现在就把那条撤了」。
     * 只改 Pref 不发 CANCEL 的话，用户点了关闭、界面也确实关了，但关机的那个早上照样响。
     * 2026-11-14 起 CANCEL 后保留时刻，下一次重排还会再撤一次（广播可能丢）。
     */
    @Test
    public void labTurningOff_cancelsArmedVendorAlarm() {
        installVendor();
        grantPermission();
        Prefs.setPowerOffEnabled(app, true);
        PowerOffAlarm.sync(app, 1_700_000_000_000L);
        assertEquals(1_700_000_000_000L, Prefs.getPowerOffArmed(app));
        int before = vendorBroadcasts().size();

        LabActivity a = openLab();
        a.findViewById(R.id.row_lab_power_off).performClick();

        assertFalse(Prefs.powerOffEnabled(app));
        List<Intent> after = awaitVendorBroadcasts(before + 1);
        assertEquals("关掉开关必须发出一条 CANCEL", before + 1, after.size());
        assertEquals(PowerOffAlarm.ACTION_CANCEL, after.get(after.size() - 1).getAction());
        assertEquals(1_700_000_000_000L,
                after.get(after.size() - 1).getLongExtra(PowerOffAlarm.EXTRA_TIME, -1L));
        assertEquals("CANCEL 后保留时刻，下一次重排再撤一次",
                1_700_000_000_000L, Prefs.getPowerOffArmed(app));
    }

    /**
     * 没授权时点实验页那行，不能静默——要么弹授权说明框，要么去申请。
     *
     * <p>v1.27.7 的核心承诺：这条权限在系统里是 ungrouped，运行时授权框不出现它。
     * 旧代码在未授权分支什么都不做，用户连点十次界面一个字都不变。
     */
    @Test
    public void labUnGrantedClick_isNotSilent() {
        installVendor();
        LabActivity a = openLab();
        ShadowDialog.reset();

        a.findViewById(R.id.row_lab_power_off).performClick();
        ShadowLooper.idleMainLooper();

        assertFalse("未授权时点那行必须给出反馈，不能静默",
                ShadowDialog.getShownDialogs().isEmpty());
    }

    /**
     * 已授权时点实验页那行不该弹说明框——它该直接切开关。
     *
     * <p>反向验证：把 {@code togglePowerOff} 里 granted 的提前 return 去掉，这条会红。
     */
    @Test
    public void labGrantedClick_doesNotShowDialog() {
        installVendor();
        grantPermission();
        LabActivity a = openLab();
        ShadowDialog.reset();

        a.findViewById(R.id.row_lab_power_off).performClick();
        ShadowLooper.idleMainLooper();

        assertTrue("已授权时点行只该切开关，不该弹说明",
                ShadowDialog.getShownDialogs().isEmpty());
        assertTrue("开关应当被打开", Prefs.powerOffEnabled(app));
    }

    // ================= 工具 =================

    /** 一个视图树里所有文字（弹框或页面都适用），拼成一串便于断言。 */
    private static String viewText(View root) {
        StringBuilder sb = new StringBuilder();
        collectText(root, sb);
        return sb.toString();
    }

    private static void collectText(View v, StringBuilder sb) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null) sb.append(t).append('\n');
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectText(g.getChildAt(i), sb);
        }
    }

    /**
     * 授权说明框必须说清「照抄命令之前要先开 USB 调试」（2026-12-05 文案返工）。
     *
     * <p>原来的正文直接甩一条 {@code adb shell pm grant …}，没说前提。没开 USB 调试的人
     * 照抄会得到「error: no devices/emulators found」，看起来像命令给错了——而真正要做
     * 的是先去开发者选项里打开调试。这一步是 ADB 那条路唯一的前置条件，必须写在
     * 命令前面。
     *
     * <p>同时钉住「授完不用再管、覆盖升级也不会丢」这句：它是实测结论（2026-12-05
     * 覆盖升级权限仍在、卸载重装才丢），不写的话用户会以为每次升级都要来一遍。
     */
    @Test
    public void grantGuide_explainsUsbDebuggingBeforeCommand() {
        installVendor();
        LabActivity a = openLab();
        ShadowDialog.reset();

        a.findViewById(R.id.btn_lab_grant).performClick();
        ShadowLooper.idleMainLooper();

        List<android.app.Dialog> dialogs = ShadowDialog.getShownDialogs();
        assertFalse("点授权必须给说明框", dialogs.isEmpty());
        String text = viewText(dialogs.get(dialogs.size() - 1).getWindow().getDecorView());

        assertTrue("要说明这条权限不会自己弹授权框，实际：" + text,
                text.contains("授权框"));
        assertTrue("要给出 ADB 命令，实际：" + text,
                text.contains("adb shell pm grant"));
        int usb = text.indexOf("USB 调试");
        int cmd = text.indexOf("adb shell pm grant");
        assertTrue("USB 调试这个前提必须写在命令前面，实际：" + text,
                usb >= 0 && usb < cmd);
        assertTrue("要说明授权一次就够、升级不用重来，实际：" + text,
                text.contains("覆盖升级也不会丢"));
        assertTrue("三条路都要列出来，实际：" + text,
                text.contains("Shizuku") && text.contains("ROOT") && text.contains("ADB"));
    }

    /**
     * 关机闹钟页末尾那段说明不能说「关机也会响」这种没前提的结论。
     *
     * <p>2026-12-05 文案返工：原文末尾是「可以开飞行模式与勿扰，闹钟照响」——「闹钟照响」
     * 只在「这个开关已授权且开着」时才成立；关机闹钟没开的时候关机就是不响。
     * AGENTS 第三节明令不许写没有前提的「闹钟照响」，这条把它钉住。
     *
     * <p>反向验证：把 {@code lab_tip} 改回「闹钟照响」，这条会红。
     */
    @Test
    public void labTip_doesNotPromiseRingingWithoutPrecondition() {
        installVendor();
        LabActivity a = openLab();

        String tip = ((TextView) a.findViewById(R.id.tv_lab_armed))
                .getText().toString();  // 先确认这一页起得来
        assertNotNull(tip);
        String page = viewText(a.getWindow().getDecorView());
        // 这段文案在布局里以 @string/lab_tip 引用，页面上就能读到
        String labTip = app.getString(R.string.lab_tip);
        assertTrue("页面上应出现那段说明，实际：" + page, page.contains(labTip));

        assertFalse("不许出现没有前提的「闹钟照响」，实际：" + labTip,
                labTip.contains("闹钟照响"));
        assertTrue("要说清关机期间什么时候不会响，实际：" + labTip,
                labTip.contains("不会响"));
        assertTrue("飞行模式那句要限定在普通闹钟上，实际：" + labTip,
                labTip.contains("普通闹钟"));
        assertTrue("要写明关机时间距响铃不少于 10 分钟（系统时钟的说明），实际：" + labTip,
                labTip.contains("10 分钟"));
    }

    /** 只挑发给 vendor 的广播——系统里还有别的。 */
    private List<Intent> vendorBroadcasts() {
        List<Intent> mine = new ArrayList<>();
        for (Intent i : shadowOf(app).getBroadcastIntents()) {
            if (PowerOffAlarm.VENDOR_PACKAGE.equals(i.getPackage())
                    || (i.getAction() != null && i.getAction().contains("poweroffalarm"))) {
                mine.add(i);
            }
        }
        return mine;
    }

    /**
     * 等重排线程把广播发出来。
     *
     * <p>{@code Reschedule.run} 走后台单线程池——点完立刻读广播只会读到点之前那一条。
     * 这里轮询到够了为止（最多 5 秒）。
     */
    private List<Intent> awaitVendorBroadcasts(int atLeast) {
        long deadline = System.currentTimeMillis() + 5000;
        List<Intent> got = vendorBroadcasts();
        while (got.size() < atLeast && System.currentTimeMillis() < deadline) {
            ShadowLooper.idleMainLooper();
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            got = vendorBroadcasts();
        }
        return got;
    }
}
