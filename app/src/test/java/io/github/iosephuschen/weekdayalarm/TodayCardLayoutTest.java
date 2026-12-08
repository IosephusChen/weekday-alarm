package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.text.TextUtils;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/**
 * 首页今日卡的「大字」不许被长班次名撑破（2026-12-09 真机查出）。
 *
 * <p>真机现场：轮班制里班次名取 `MidnightRotationShiftTeam`（25 个字符），
 * 首页大字折成两行——「今天 MidnightRotationShi / ftTeam」，整张紫卡被撑高，
 * 下面的副标题与两颗按钮全被往下挤。更短一点的 `NightShiftABCDEFG` 虽然没折行，
 * 也已经顶到卡片右边缘、把内边距吃掉了。
 *
 * <p>旧实现用 {@code substring(0, 2)} 硬截躲过这个版面问题，代价是英文名被腰斩成
 * 半个词（`night` → `今天ni`，见 {@link TodayCardTest}）。两条一起守：
 * <b>名字要给全，版面还得放得下</b>——靠控件的一行 + 省略号，不是靠砍名字。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class TodayCardLayoutTest {

    private Context ctx() {
        return ApplicationProvider.getApplicationContext();
    }

    @Before
    public void setUp() {
        ctx().getSharedPreferences("weekday_alarm", Context.MODE_PRIVATE).edit().clear().commit();
        PendingTip.clear();
    }

    private ActivityController<MainActivity> launch() {
        ActivityController<MainActivity> ctl =
                Robolectric.buildActivity(MainActivity.class).setup();
        ShadowLooper.idleMainLooper();
        return ctl;
    }

    /**
     * 大字必须限制在一行并带省略号。
     *
     * <p>判据是控件属性而不是渲染结果：Robolectric 不做真实测量，
     * 但 {@code maxLines=1} + {@code ellipsize} 是「长名字也不会把卡片撑高」的
     * 充分条件，而它在旧布局里一个都没有。
     */
    @Test
    public void heroStatus_singleLineWithEllipsis() {
        MainActivity a = launch().get();
        TextView status = a.findViewById(R.id.tv_today_status);
        assertNotNull("找不到首页大字控件", status);

        assertEquals("大字只许一行——否则长班次名会把紫卡撑高、把下面的按钮挤走",
                1, status.getMaxLines());
        assertTrue("放不下时要省略号收尾，不能硬折成两行",
                status.getEllipsize() != null);
        assertTrue("省略号必须落在行尾",
                status.getEllipsize() == TextUtils.TruncateAt.END);
    }

    /**
     * 中文班次名仍压到 2 字（「今天夜班」），这条老约束不许因为上一条被改丢。
     *
     * <p>中文与英文的差别在这里：中文 2 字已经说完了名字的意图（夜班 / 白班），
     * 英文按字符截就是半个词。所以截不截看是不是全汉字，见
     * {@link TodayCard#statusText(boolean, boolean, boolean, String)}。
     */
    @Test
    public void chineseShiftName_stillTwoChars_englishKeptWhole() {
        assertEquals("中文名截 2 字", "今天夜班",
                TodayCard.statusText(false, false, true, "夜班八点"));
        assertEquals("英文名不截", "今天night",
                TodayCard.statusText(false, false, true, "night"));
    }
}
