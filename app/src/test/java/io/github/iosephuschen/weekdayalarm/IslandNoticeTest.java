package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.provider.Settings;

import androidx.test.core.app.ApplicationProvider;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSettings;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 小米超级岛（Android 16+ 实时活动）：2026-12-24 接入。
 *
 * <p>锁住朋友在 Android 17 真机验证过的那套组合：常驻通知 + setShortCriticalText /
 * setRequestPromotedOngoing ⇒ hasPromotableCharacteristics() 为真；系统模板（没有
 * customContentView）；再附 miui.focus.param 模板与 miui.focus.pics 图标。
 * 同时钉住「非超级岛环境继续走原来自绘卡片」这条降级路径。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 37, application = Application.class)
public class IslandNoticeTest {

    private Context ctx() {
        return ApplicationProvider.getApplicationContext();
    }

    private void reset() {
        ctx().getSharedPreferences("weekday_alarm", Context.MODE_PRIVATE).edit().clear().commit();
        Prefs.setGuideSeen(ctx(), true);
        Prefs.setOnboardDone(ctx(), true);
        Settings.System.putInt(ctx().getContentResolver(), "notification_focus_protocol", 3);
    }

    /** 30 分钟后响的一条「每天」闹钟，再把重排跑起来——它落在提前窗口内，会立刻补发预告。 */
    private LocalDateTime seedAlarm(int minutesFromNow) {
        LocalDateTime when = LocalDateTime.now().plusMinutes(minutesFromNow)
                .withSecond(0).withNano(0);
        ctx().getSharedPreferences("weekday_alarm", Context.MODE_PRIVATE).edit()
                .putBoolean(Prefs.KEY_ALARMS_MIGRATED, true).commit();
        Prefs.setAlarms(ctx(), Collections.singletonList(
                new Alarm(1, when.getHour(), when.getMinute(), "午休", Alarm.Mode.DAILY, true)));
        return when;
    }

    private Notification preNoticeNotification() {
        NotificationManager nm =
                (NotificationManager) ctx().getSystemService(Context.NOTIFICATION_SERVICE);
        return org.robolectric.Shadows.shadowOf(nm)
                .getNotification(PreNoticeReceiver.NOTIF_ID_BASE + 1);
    }

    private Notification islandNotification() {
        reset();
        Prefs.setPreNoticeMinutes(ctx(), 60);
        seedAlarm(30);
        ScheduleManager.rescheduleAll(ctx());
        return preNoticeNotification();
    }

    @Test
    public void eligible_needsAndroid17AndProtocol3() {
        reset();
        assertTrue("协议 3 + SDK 37 应走超级岛", IslandNotice.eligible(ctx()));
        Settings.System.putInt(ctx().getContentResolver(), "notification_focus_protocol", 2);
        assertFalse("OS2 的焦点通知不是超级岛", IslandNotice.eligible(ctx()));
        Settings.System.putInt(ctx().getContentResolver(), "notification_focus_protocol", 0);
        assertFalse("非小米设备不应走这条路", IslandNotice.eligible(ctx()));
    }

    @Test
    public void eligibleFor_needsAndroid17AndProtocol3() {
        assertTrue(IslandNotice.eligibleFor(37, 3));
        assertFalse("Android 16 上 setRequestPromotedOngoing 还不是公开 API，继续走旧路",
                IslandNotice.eligibleFor(36, 3));
        assertFalse("协议 2 的老焦点通知不算超级岛", IslandNotice.eligibleFor(37, 2));
        assertFalse("非小米设备（protocol=0）不走岛", IslandNotice.eligibleFor(37, 0));
    }

    @Test
    public void islandNotification_isPromotable_andDropsCustomView() {
        Notification n = islandNotification();
        assertNotNull("窗口内设的闹钟应立刻补发一条预告", n);
        assertTrue("系统应认为它满足实时活动的结构要求", n.hasPromotableCharacteristics());
        assertEquals("胶囊短文本应是「HH:mm响」",
                LocalDateTime.now().plusMinutes(30).format(DateTimeFormatter.ofPattern("HH:mm")) + "响",
                n.getShortCriticalText());
        assertNull("实时活动不能有 customContentView", n.contentView);
        assertEquals(Notification.CATEGORY_PROGRESS, n.category);
        assertNotNull("常驻标记在", n.flags & Notification.FLAG_ONGOING_EVENT);
        assertNotNull("超级岛路径也保留「这次不响」", n.actions);
        assertEquals("这次不响", n.actions[0].title.toString());
        assertNotNull("按钮必须带真实图标，否则 ROM 不显示", n.actions[0].getIcon());
    }

    @Test
    public void islandNotification_carriesFocusParam() throws Exception {
        Notification n = islandNotification();
        assertNotNull(n);
        String json = n.extras.getString("miui.focus.param");
        assertNotNull("必须带 miui.focus.param", json);
        assertTrue("模板不能超过 3072 字节", json.getBytes(StandardCharsets.UTF_8).length <= 3072);

        JSONObject param = new JSONObject(json).getJSONObject("param_v2");
        assertEquals(1, param.getInt("protocol"));
        assertEquals(true, param.getBoolean("updatable"));
        assertEquals(false, param.getBoolean("enableFloat"));
        assertFalse("响铃前提醒只出胶囊，不自动展开", param.has("islandFirstFloat"));
        assertTrue("ticker 应带短文本", param.getString("ticker").contains("响"));
        assertFalse("不给右侧图标", param.has("imageTextInfoRight"));
        assertFalse("不附 miui.focus.actions", json.contains("miui.focus.actions"));

        JSONObject island = param.getJSONObject("param_island");
        assertEquals(1, island.getInt("islandProperty"));
        JSONObject left = island.getJSONObject("bigIslandArea").getJSONObject("imageTextInfoLeft");
        assertEquals(1, left.getInt("type"));
        assertEquals(1, left.getJSONObject("picInfo").getInt("type"));
        assertEquals("miui.focus.pic_icon", left.getJSONObject("picInfo").getString("pic"));
        assertNotNull(left.getJSONObject("textInfo").getString("title"));
        assertEquals("miui.focus.pic_icon",
                island.getJSONObject("smallIslandArea").getJSONObject("picInfo").getString("pic"));

        JSONObject base = param.getJSONObject("baseInfo");
        assertEquals(2, base.getInt("type"));
        assertTrue(base.getString("title").contains("即将响铃"));
        assertTrue(base.getString("content").contains("响铃"));
    }

    @Test
    public void islandNotification_hasFocusIconBitmap() {
        Notification n = islandNotification();
        assertNotNull(n);
        Bundle pics = n.extras.getBundle("miui.focus.pics");
        assertNotNull("必须带 miui.focus.pics", pics);
        Object icon = pics.getParcelable("miui.focus.pic_icon");
        assertTrue("图标应是 192px 的位图", icon instanceof Bitmap);
        assertEquals(192, ((Bitmap) icon).getWidth());
        assertEquals(192, ((Bitmap) icon).getHeight());
    }

    @Test
    public void focusParamJson_truncatesToByteLimit() throws Exception {
        StringBuilder content = new StringBuilder();
        for (int i = 0; i < 2000; i++) content.append('长');
        StringBuilder title = new StringBuilder();
        for (int i = 0; i < 200; i++) title.append('标');

        String json = IslandNotice.focusParamJson("07:30响", title.toString(), content.toString());
        assertTrue("超长也要压到 3072 字节以内",
                json.getBytes(StandardCharsets.UTF_8).length <= IslandNotice.MAX_PARAM_BYTES);
        // 仍然得是合法 JSON，结构没被截坏
        new JSONObject(json).getJSONObject("param_v2");
    }

    @Test
    public void shortText_isAtMostSixChars() {
        assertEquals("07:30响", PreNoticeReceiver.shortText("07:30"));
        assertEquals("即将响铃", PreNoticeReceiver.shortText(""));
        assertEquals("即将响铃", PreNoticeReceiver.shortText(null));
        assertTrue("胶囊短文本不超过 6 个字才整段显示",
                PreNoticeReceiver.shortText("23:59").length() <= 6);
    }

    // ================= 响铃也上岛（2026-12-24：替代旧悬浮横幅） =================

    @Test
    public void focusParamJson_withActions_listsKeys() throws Exception {
        String json = IslandNotice.focusParamJson("闹钟响铃", "闹钟时间到了",
                "点此停止，或稍后提醒", 2);
        JSONArray arr = new JSONObject(json).getJSONObject("param_v2").getJSONArray("actions");
        assertEquals(2, arr.length());
        assertEquals("miui.focus.action_0", arr.getJSONObject(0).getString("action"));
        assertEquals("miui.focus.action_1", arr.getJSONObject(1).getString("action"));
    }

    /**
     * 解锁响铃（popup=false）在 Android 17 超级岛上必须：可提升、无自绘布局、
     * 带停止/稍后两个 action（同时进通知和 miui.focus.actions 模板）。
     */
    @Test
    public void ring_onIsland_isPromotable_withStopAndSnooze() throws Exception {
        reset();
        Prefs.setSnoozeMinutes(ctx(), 5);
        ShadowSettings.setCanDrawOverlays(true);
        List<Alarm> list = new ArrayList<>();
        list.add(new Alarm(1, 7, 0, "起床", Alarm.Mode.DAILY, true));
        ctx().getSharedPreferences("weekday_alarm", Context.MODE_PRIVATE).edit()
                .putString(Prefs.KEY_ALARMS, Alarm.toJson(list))
                .putBoolean(Prefs.KEY_ALARMS_MIGRATED, true).commit();

        Intent i = new Intent(ctx(), AlarmService.class)
                .putExtra(AlarmService.EXTRA_ALARM_ID, 1)
                .putExtra(AlarmService.EXTRA_LABEL, "起床")
                .putExtra(AlarmService.EXTRA_DATE, LocalDate.now().toString())
                .putExtra(AlarmService.EXTRA_POPUP, false);
        AlarmService svc = Robolectric.buildService(AlarmService.class, i)
                .startCommand(0, 0).get();
        Notification n = org.robolectric.Shadows.shadowOf(svc).getLastForegroundNotification();
        assertNotNull("响铃必须发前台通知", n);
        assertTrue("响铃通知应可提升为实时活动", n.hasPromotableCharacteristics());
        assertNull("走岛时不能有 customContentView", n.contentView);
        assertEquals(Notification.CATEGORY_PROGRESS, n.category);
        assertEquals(Notification.FLAG_ONGOING_EVENT,
                n.flags & Notification.FLAG_ONGOING_EVENT);
        assertNull("走岛时不挂 FSI（自动弹出的是悬浮横幅，不是系统通知卡）", n.fullScreenIntent);
        assertTrue("解锁响铃仍自动弹 FloatingAlarm 悬浮横幅（照系统闹钟样式）",
                FloatingAlarm.isShowing());
        assertEquals("07:00", ((android.widget.TextView) FloatingAlarm.viewForTest()
                .findViewById(R.id.fa_time)).getText().toString());
        assertNotNull("必须有停止 / 稍后两个 action", n.actions);
        assertEquals(2, n.actions.length);
        assertEquals("停止", n.actions[0].title.toString());
        assertEquals("5分钟后再响", n.actions[1].title.toString());
        assertEquals("闹钟响铃", n.getShortCriticalText());
        // 2026-12-24：正文不再复读按钮；「点此停止」既不准确（点正文开响铃页）也犯了
        // 「可点性不写进文案」的忌。标题 + 两个按钮就够了。
        CharSequence ringText = n.extras.getCharSequence(Notification.EXTRA_TEXT);
        assertEquals("响铃通知正文应为空", "", ringText == null ? "" : ringText.toString());

        JSONObject param = new JSONObject(n.extras.getString("miui.focus.param"))
                .getJSONObject("param_v2");
        JSONArray arr = param.getJSONArray("actions");
        assertEquals(2, arr.length());
        assertEquals("miui.focus.action_0", arr.getJSONObject(0).getString("action"));
        assertTrue("响铃通知要自动展开成大岛，像系统闹钟那样", param.getBoolean("enableFloat"));
        assertTrue("首次出现就自动展开", param.getBoolean("islandFirstFloat"));
        Bundle acts = n.extras.getBundle("miui.focus.actions");
        assertNotNull("miui.focus.actions 必须和 param_v2.actions 对上", acts);
        assertNotNull(acts.getParcelable("miui.focus.action_0"));
        assertNotNull(acts.getParcelable("miui.focus.action_1"));
        svc.onDestroy();
    }

    @Test
    public void nonIslandDevice_keepsCustomBrandCard() {
        reset();
        Settings.System.putInt(ctx().getContentResolver(), "notification_focus_protocol", 2);
        Prefs.setPreNoticeMinutes(ctx(), 60);
        seedAlarm(30);
        ScheduleManager.rescheduleAll(ctx());
        Notification n = preNoticeNotification();
        assertNotNull(n);
        assertNotNull("协议 2 的老设备仍用自绘卡片", n.contentView);
        assertNotNull("常规路径保留「这次不响」按钮", n.actions);
        assertEquals(Notification.CATEGORY_ALARM, n.category);
        assertNull("常规路径不附岛模板", n.extras.getString("miui.focus.param"));
    }
}
