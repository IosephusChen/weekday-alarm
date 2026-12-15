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
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.widget.SwitchCompat;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/**
 * 2026-12-16：HyperOS 不接收第三方关机闹钟（三轮真机实测不醒）——界面上的「诚实标注」。
 *
 * <p>从 {@code SettingsPowerOffTest} 拆出来（那份超 20 KB 提交钩子要求按功能拆文件）：
 * 那边测的是开关/授权/取消的常规行为，这里只测「系统挡住」分支。
 *
 * <p>判定用静态覆盖 {@link PowerOffAlarm#setBlockedForTest}：{@code Build.VERSION.INCREMENTAL}
 * 是 static final，Robolectric 的 {@code setStaticField} 拒绝改 final。每个用例前后都清干净。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class PowerOffRomBlockedTest {

    private Application app;

    @Before
    public void setUp() {
        app = ApplicationProvider.getApplicationContext();
        SharedPreferences sp = app.getSharedPreferences("weekday_alarm", Context.MODE_PRIVATE);
        sp.edit().clear().commit();
        shadowOf(app).denyPermissions(PowerOffAlarm.PERMISSION);
        Prefs.setGuideSeen(app, true);
        Prefs.setOnboardDone(app, true);
        Prefs.setPowerOffArmed(app, 0L);
        Prefs.setPowerOffEnabled(app, false);
        PowerOffAlarm.setBlockedForTest(null);
    }

    @After
    public void tearDown() {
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

    /** 构建号以 OS 开头（HyperOS）→ 判定为「系统不接收」；其它构建号不受影响。 */
    @Test
    public void hyperosRom_blocksThirdParty() {
        assertTrue(PowerOffAlarm.romBlocksThirdParty("OS3.0.5.0.VMRCNXM"));
        assertFalse("MIUI 的 V 开头构建号不在这条判据里",
                PowerOffAlarm.romBlocksThirdParty("V14.0.5.0.TKQCNXM"));
        assertFalse(PowerOffAlarm.romBlocksThirdParty("eng.build.123"));
        assertFalse(PowerOffAlarm.romBlocksThirdParty(null));
    }

    /** 系统不接收时：关机闹钟页显示提示、开关置灰、两行状态换成「系统不支持 / 不适用」。 */
    @Test
    public void blockedLabPage_showsNoteAndDisablesSwitch() {
        installVendor();
        grantPermission();
        Prefs.setPowerOffEnabled(app, true);
        PowerOffAlarm.setBlockedForTest(true);

        LabActivity a = openLab();

        TextView note = a.findViewById(R.id.tv_lab_blocked_note);
        assertEquals(View.VISIBLE, note.getVisibility());
        String text = note.getText().toString();
        assertTrue("提示要写明 HyperOS：" + text, text.contains("HyperOS"));
        assertTrue("要引导到系统时钟：" + text, text.contains("系统「时钟」"));

        assertFalse("系统不接收时开关不该可点",
                ((SwitchCompat) a.findViewById(R.id.sw_lab_power_off)).isEnabled());
        assertEquals(app.getString(R.string.power_off_rom_blocked),
                ((TextView) a.findViewById(R.id.tv_lab_support)).getText().toString());
        assertEquals(app.getString(R.string.lab_armed_not_applicable),
                ((TextView) a.findViewById(R.id.tv_lab_armed)).getText().toString());

        a.findViewById(R.id.row_lab_power_off).performClick();
        assertTrue("系统不接收时点行不该改开关偏好", Prefs.powerOffEnabled(app));
    }

    /**
     * 系统不接收时：设置页那一行写「系统不支持」，但仍能点进关机闹钟页。
     *
     * <p>2026-12-16 真机验收发现：行不可点之后，HyperOS 上 {LabActivity} 没有任何入口
     * （它只从这里进），页顶那段「用系统时钟 / 定时开机」的引导普通用户根本看不到。
     * 修复是让这一行恢复可点；未支持的机型仍然不可点（见
     * {@code SettingsPowerOffTest.unsupported_saysSoAndIsNotClickable}）。
     */
    @Test
    public void blockedSettingsRow_saysUnsupportedAndOpensExplanation() {
        installVendor();
        grantPermission();
        PowerOffAlarm.setBlockedForTest(true);

        SettingsActivity a = open();

        assertEquals(app.getString(R.string.power_off_rom_blocked),
                ((TextView) a.findViewById(R.id.tv_power_off)).getText().toString());
        View row = a.findViewById(R.id.row_power_off);
        assertTrue("HyperOS 上这一行必须还能点——红字与系统时钟引导只在关机闹钟页里",
                row.isClickable());
        row.performClick();
        Intent next = shadowOf(a).getNextStartedActivity();
        assertNotNull("点行应打开关机闹钟页", next);
        assertEquals(LabActivity.class.getName(), next.getComponent().getClassName());
    }

    /** 普通系统（不是 HyperOS）不显示那条提示，开关照常可用。 */
    @Test
    public void normalRom_showsNoBlockedNote() {
        installVendor();
        grantPermission();
        LabActivity a = openLab();

        TextView note = a.findViewById(R.id.tv_lab_blocked_note);
        assertEquals(View.GONE, note.getVisibility());
        assertTrue("普通系统上开关照常可用",
                ((SwitchCompat) a.findViewById(R.id.sw_lab_power_off)).isEnabled());
    }
}
