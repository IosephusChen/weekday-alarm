package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.List;

/**
 * 「通知权限问过一次就别再问」（2026-12-09 真机查出）。
 *
 * <p>真机现场：Redmi Note 12 Turbo（HyperOS 3.0 / Android 15）上建了一条闹钟后点「拒绝」，
 * <b>每次冷启动都会再弹一次系统通知框</b>——第二次起选项变成「拒绝且不再询问」。
 * 用户要安静只能点那个，等于被逼着把这条路彻底封掉；而系统这个框每装一次只给一次机会，
 * 反复弹也不会多出机会。
 *
 * <p>根因：{@code MainActivity.onCreate} 那条分支只判了「有没有闹钟」（{@code !alarms.isEmpty()}），
 * 没判「问过没有」。{@code onResume} 里同类的判断早在 v1.23.24 就带了
 * {@code !Prefs.isNotifyAsked(this)}，两处口径不一致。
 *
 * <p>判据用 {@link ShadowActivity#getLastRequestedPermission()}——它记的是「代码真把请求发出去了」，
 * 和 {@code checkSelfPermission} 无关（Robolectric 里后者一直是拒绝）。
 * 反向验证：把 onCreate 分支里补上的 {@code !Prefs.isNotifyAsked(this)} 去掉，
 * {@link #askedAlready_coldStart_doesNotAskAgain()} 变红。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
public class NotifyAskedOnceTest {

    private Context ctx() {
        return ApplicationProvider.getApplicationContext();
    }

    @Before
    public void setUp() {
        ctx().getSharedPreferences("weekday_alarm", Context.MODE_PRIVATE).edit().clear().commit();
        PendingTip.clear();
    }

    private void seedOneAlarm() {
        List<Alarm> list = new ArrayList<>();
        list.add(new Alarm(1, 7, 30, "起床", Alarm.Mode.WORKDAY, true));
        Prefs.setAlarms(ctx(), list);
    }

    private ActivityController<MainActivity> coldStart() {
        ActivityController<MainActivity> ctl =
                Robolectric.buildActivity(MainActivity.class).setup();
        ShadowLooper.idleMainLooper();
        return ctl;
    }

    private static ShadowActivity.PermissionsRequest lastAsk(MainActivity a) {
        return shadowOf(a).getLastRequestedPermission();
    }

    /**
     * 已问过 → 冷启动不再发起请求。
     */
    @Test
    public void askedAlready_coldStart_doesNotAskAgain() {
        Prefs.setOnboardDone(ctx(), true);
        seedOneAlarm();
        Prefs.setNotifyAsked(ctx(), true);

        MainActivity a = coldStart().get();

        assertNull("已经问过通知权限了，冷启动不该再弹系统框——"
                        + "反复弹只会逼用户去点「拒绝且不再询问」，把这条路彻底封死",
                lastAsk(a));
    }

    /**
     * 没问过 → 冷启动仍然要问（别把正常路径一起修掉）。
     *
     * <p>v1.23.17 起「一条闹钟都没有就别问」，反过来有闹钟、又没问过，就该问这一次。
     */
    @Test
    public void notAskedYet_coldStart_stillAsks() {
        Prefs.setOnboardDone(ctx(), true);
        seedOneAlarm();
        Prefs.setNotifyAsked(ctx(), false);

        MainActivity a = coldStart().get();

        ShadowActivity.PermissionsRequest req = lastAsk(a);
        assertNotNull("第一次（没问过）且有闹钟时应该问——这是正常路径，不许被上面那条修没了", req);
    }
}
