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
import android.graphics.Bitmap;
import android.os.Bundle;
import android.provider.Settings;

import androidx.test.core.app.ApplicationProvider;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;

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
    @Config(sdk = 36)
    public void android16_staysOnOldPath() {
        reset();
        assertFalse("Android 16 上 setRequestPromotedOngoing 还不是公开 API，继续走旧路",
                IslandNotice.eligible(ctx()));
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
        assertNull("超级岛路径暂不挂 action（朋友验证过的组合）", n.actions);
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
