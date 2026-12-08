package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 「跳过法定节假日」这条闹钟自己的开关，对所有模式都生效（2026-12-09）。
 *
 * <p><b>修之前</b>：这个开关只对「自带班表」的模式（自己排一周 / 轮班）有意义。
 * 「跟随我的班表 / 每天 / 仅休息日 / 仅一次」四种模式拨了既不落盘、也不进排程，
 * 但 UI 照样能拨并给出确定的承诺——真机上拨完保存、重开就变回去了。
 *
 * <p><b>修之后</b>：这条闹钟自己的选择说了算——
 * <ul>
 *   <li>开：法定节假日当天不响（标了加班那天除外，那是用户亲手说要去上班）；</li>
 *   <li>关：当天按「只看班表」算，节假日的「假」不参与判定。</li>
 * </ul>
 * 判据用既有的 {@link WeekSchedule#isScheduledWorkday}（v1.2.0 就有，语义正是
 * 「只看班表本身，不看节假日」），不新造第二套。
 */
public class HolidayTogglePersistTest {

    /** 2027-01-01 元旦，内置数据里的法定节假日（HolidayData 注释里就举的这一天）。 */
    private static final LocalDate HOLIDAY = LocalDate.of(2027, 1, 1);

    /** 双休：周一到周五上班。2027-01-01 是周五，本来是上班日。 */
    private static WeekSchedule.Rule doubleRest() {
        return new WeekSchedule.Rule(WeekSchedule.Mode.DOUBLE_REST,
                LocalDate.of(2026, 12, 7), false, 0, 0L, null, null, true);
    }

    private static List<Alarm> roundTrip(Alarm a) {
        List<Alarm> l = new ArrayList<>();
        l.add(a);
        return Alarm.fromJson(Alarm.toJson(l));
    }

    // ================= 落盘：往返不许丢 =================

    @Test
    public void workdayAlarm_holidayChoice_survivesRoundTrip() {
        Alarm a = new Alarm(1, 7, 30, "闹钟", Alarm.Mode.WORKDAY, true);
        a.cycleHoliday = true;

        assertEquals("「跟随我的班表」的闹钟，这个选择必须存得住——"
                        + "修之前 toJson 只在自带班表时才写它，重开就变回去了",
                true, roundTrip(a).get(0).cycleHoliday);
    }

    @Test
    public void dailyAlarm_holidayChoice_survivesRoundTrip() {
        Alarm a = new Alarm(1, 6, 22, "闹钟", Alarm.Mode.DAILY, true);
        a.cycleHoliday = true;

        assertEquals("「每天」的闹钟同样要存得住",
                true, roundTrip(a).get(0).cycleHoliday);
    }

    @Test
    public void customAlarm_holidayChoice_survivesRoundTrip() {
        Alarm a = new Alarm(1, 6, 22, "闹钟", Alarm.Mode.CUSTOM, true);
        a.applyOwnRule(WeekSchedule.Rule.cycle(7, 0b0011111L, LocalDate.now(), null, true));

        assertEquals("自带班表本来就能存住，这条是回归保护",
                true, roundTrip(a).get(0).cycleHoliday);
    }

    @Test
    public void falseChoice_staysFalse_allModes() {
        for (Alarm.Mode m : new Alarm.Mode[]{
                Alarm.Mode.WORKDAY, Alarm.Mode.DAILY, Alarm.Mode.WEEKEND, Alarm.Mode.ONCE}) {
            Alarm a = new Alarm(1, 7, 0, "闹钟", m, true);
            a.cycleHoliday = false;
            assertFalse(m + "：关掉之后重开还得是关的", roundTrip(a).get(0).cycleHoliday);
        }
    }

    // ================= 响铃判定：开关真的管用 =================

    @Test
    public void workdayAlarm_skipsHoliday_whenOn() {
        Alarm a = new Alarm(1, 7, 30, "闹钟", Alarm.Mode.WORKDAY, true);
        a.cycleHoliday = true;
        assertTrue("前提：这一天确实是法定节假日", HolidayData.isHoliday(HOLIDAY));

        assertFalse("开着「跳过法定节假日」，元旦那天不该响",
                a.appliesTo(HOLIDAY, doubleRest(), false));
    }

    @Test
    public void workdayAlarm_ringsOnHoliday_whenOff() {
        Alarm a = new Alarm(1, 7, 30, "闹钟", Alarm.Mode.WORKDAY, true);
        a.cycleHoliday = false;
        assertTrue("前提：这一天确实是法定节假日", HolidayData.isHoliday(HOLIDAY));

        assertTrue("关掉「跳过法定节假日」，元旦那天要按班表照响——"
                        + "厂里春节上班的人靠的就是这一条",
                a.appliesTo(HOLIDAY, doubleRest(), false));
    }

    @Test
    public void dailyAlarm_skipsHoliday_whenOn() {
        Alarm a = new Alarm(1, 7, 0, "闹钟", Alarm.Mode.DAILY, true);
        a.cycleHoliday = true;

        assertFalse("「每天」的闹钟开着跳过，元旦也不该响（修之前它无条件响）",
                a.appliesTo(HOLIDAY, doubleRest(), false));
    }

    @Test
    public void dailyAlarm_ringsOnHoliday_whenOff() {
        Alarm a = new Alarm(1, 7, 0, "闹钟", Alarm.Mode.DAILY, true);
        a.cycleHoliday = false;

        assertTrue("关掉跳过，每天都响，节假日照响",
                a.appliesTo(HOLIDAY, doubleRest(), false));
    }

    @Test
    public void weekendAlarm_respectsHolidayToggle() {
        Alarm on = new Alarm(1, 9, 0, "懒觉", Alarm.Mode.WEEKEND, true);
        on.cycleHoliday = true;

        Alarm off = new Alarm(2, 9, 0, "懒觉", Alarm.Mode.WEEKEND, true);
        off.cycleHoliday = false;

        // 元旦是周五：按双休它本来就是上班日，两种设置都不响
        assertFalse("周五不是休息日，本来就不响", off.appliesTo(HOLIDAY, doubleRest(), false));
        assertFalse("开着跳过更不响", on.appliesTo(HOLIDAY, doubleRest(), false));
    }

    @Test
    public void onceAlarm_ignoresHolidayToggle() {
        Alarm a = new Alarm(1, 7, 0, "临时", Alarm.Mode.ONCE, true);
        a.onceDate = HOLIDAY.toString();
        a.cycleHoliday = true;

        assertTrue("「仅一次」只看日期，节假日也照响——这是它存在的意义",
                a.appliesTo(HOLIDAY, doubleRest(), false));
    }

    @Test
    public void overtime_stillRingsOnHoliday_evenWhenSkipping() {
        Alarm a = new Alarm(1, 7, 30, "闹钟", Alarm.Mode.WORKDAY, true);
        a.cycleHoliday = true;

        assertTrue("标了加班就是用户亲手说「这天要上班」，比节假日更具体，不能被盖掉",
                a.appliesTo(HOLIDAY, doubleRest(), true));
    }
}
