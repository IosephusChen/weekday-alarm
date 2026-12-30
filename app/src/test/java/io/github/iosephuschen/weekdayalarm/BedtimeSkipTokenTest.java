package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.time.LocalDate;

/**
 * ⑤ 守门：睡前提醒通知上的「明天请假」只能由这一条通知自己触发。
 *
 * <p>持有通知使用权的应用能读到通知按钮的 PendingIntent 并直接 send()；
 * 旧实现只按 action 分发，别的应用可以替用户把明天标成请假、静默取消闹钟。
 * 修法与响铃按钮（M-1）一致：通知发出时生成一次性令牌，点按钮带回来比对，
 * 用一次即废、重发通知就换新。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class BedtimeSkipTokenTest {

    private Context ctx() {
        return ApplicationProvider.getApplicationContext();
    }

    @Before
    public void setUp() {
        SharedPreferences sp = ctx().getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
        sp.edit().clear().commit();
        Prefs.setBedtimeMinutes(ctx(), 22 * 60);
    }

    private LocalDate tomorrow() {
        return LocalDate.now().plusDays(1);
    }

    private void showSkipNotice(LocalDate target) {
        BedtimeReminder.Model m = new BedtimeReminder.Model(target, false, true, true,
                "起床", 7, 30, true, "明天要上班", "明早 07:30 起床 会响，早点睡");
        BedtimeReceiver.repost(ctx(), m);
    }

    private Notification shown() {
        NotificationManager nm =
                (NotificationManager) ctx().getSystemService(Context.NOTIFICATION_SERVICE);
        Notification n = shadowOf(nm).getNotification(BedtimeReminder.NOTIF_ID);
        assertNotNull("睡前提醒应已发出", n);
        return n;
    }

    private Intent skipIntent() {
        Notification n = shown();
        assertTrue("通知上应有请假按钮", n.actions != null && n.actions.length > 0);
        return shadowOf(n.actions[0].actionIntent).getSavedIntent();
    }

    @Test
    public void forgedSkip_withoutToken_doesNotMarkVacation() {
        LocalDate target = tomorrow();
        showSkipNotice(target);
        Intent forged = new Intent(ctx(), BedtimeReceiver.class)
                .setAction(BedtimeReceiver.ACTION_SKIP_TOMORROW)
                .setData(Uri.parse("weekdayalarm://bedtime/skip/" + target));
        new BedtimeReceiver().onReceive(ctx(), forged);
        assertFalse("没有令牌的伪造请求不能把明天标为请假", Prefs.isVacation(ctx(), target));
    }

    @Test
    public void forgedSkip_withWrongToken_doesNotMarkVacation() {
        LocalDate target = tomorrow();
        showSkipNotice(target);
        Intent forged = new Intent(ctx(), BedtimeReceiver.class)
                .setAction(BedtimeReceiver.ACTION_SKIP_TOMORROW)
                .setData(Uri.parse("weekdayalarm://bedtime/skip/" + target))
                .putExtra("bedtime_skip_token", "wrong-token");
        new BedtimeReceiver().onReceive(ctx(), forged);
        assertFalse("令牌不对的伪造请求不能把明天标为请假", Prefs.isVacation(ctx(), target));
    }

    @Test
    public void notificationSkip_marksVacation() {
        LocalDate target = tomorrow();
        showSkipNotice(target);
        new BedtimeReceiver().onReceive(ctx(), skipIntent());
        assertTrue("通知自带按钮应照常把明天标为请假", Prefs.isVacation(ctx(), target));
    }

    @Test
    public void usedToken_cannotBeReplayedForAnotherDay() {
        LocalDate target = tomorrow();
        LocalDate other = target.plusDays(1);
        showSkipNotice(target);
        Intent used = skipIntent();
        new BedtimeReceiver().onReceive(ctx(), used);
        assertTrue("第一次点击应生效", Prefs.isVacation(ctx(), target));

        Intent replay = new Intent(used)
                .setData(Uri.parse("weekdayalarm://bedtime/skip/" + other));
        new BedtimeReceiver().onReceive(ctx(), replay);
        assertFalse("用过的令牌不能改标别的日期", Prefs.isVacation(ctx(), other));
    }

    @Test
    public void repost_invalidatesOldNotificationToken() {
        LocalDate target = tomorrow();
        showSkipNotice(target);
        String oldToken = skipIntent().getStringExtra(BedtimeReceiver.EXTRA_SKIP_TOKEN);

        showSkipNotice(target);
        Intent newClick = skipIntent();
        String newToken = newClick.getStringExtra(BedtimeReceiver.EXTRA_SKIP_TOKEN);

        assertNotEquals("重发通知必须换新令牌", oldToken, newToken);
        Intent forgedOld = new Intent(ctx(), BedtimeReceiver.class)
                .setAction(BedtimeReceiver.ACTION_SKIP_TOMORROW)
                .setData(Uri.parse("weekdayalarm://bedtime/skip/" + target))
                .putExtra(BedtimeReceiver.EXTRA_SKIP_TOKEN, oldToken);
        new BedtimeReceiver().onReceive(ctx(), forgedOld);
        assertFalse("重发通知后旧令牌应失效", Prefs.isVacation(ctx(), target));

        new BedtimeReceiver().onReceive(ctx(), newClick);
        assertTrue("新通知上的按钮应生效", Prefs.isVacation(ctx(), target));
    }
}
