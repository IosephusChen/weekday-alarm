package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 「跳过法定节假日」存不住（2026-12-09 真机查出）。
 *
 * <p><b>真机现场</b>（Redmi Note 12 Turbo / HyperOS 3.0）：
 * 一条「每天」的闹钟，在编辑页把「跳过法定节假日」拨成开（副标题变成
 * 「春节、国庆自动标成『休』」）→ 保存 → 重新打开，副标题又回到
 * 「春节、国庆也照常上班」。**用户的这次设置丢了**。
 *
 * <p>同一操作换成「自己排一周」（自定义）就保得住——对照组实测。
 *
 * <p><b>根因</b>：{@code cycleHoliday} 只在闹钟<b>自带班表</b>时才落盘
 * （{@code Alarm.toJson} 里 {@code if (mode.isOwnRule() && cycleLen > 0)} 才写），
 * 也只在自带班表时才参与排程（{@code ruleFor} 同理）。而「跟随我的班表 / 每天 /
 * 仅休息日 / 仅一次」都不持有自己的班表，于是：
 * <ol>
 *   <li>拨了存不下来（往返丢失）；</li>
 *   <li>就算存下来也不进排程；</li>
 *   <li>但 UI 照样能拨、还给出确定的承诺文案。</li>
 * </ol>
 *
 * <p>这三条是本测试要钉住的现状。<b>修复方向未定</b>（隐藏开关 / 让它对所有模式生效），
 * 所以这里先只钉「往返会丢」这个事实，等方向定了再把断言换成目标行为。
 */
public class HolidayTogglePersistTest {

    private static String jsonOf(List<Alarm> l) {
        return Alarm.toJson(l);
    }

    /**
     * 「跟随我的班表」（默认模式）拨开关 → 往返后丢。
     *
     * <p>这条现在会<b>绿</b>，因为钉的是现状。等修复方向定了、行为变了，
     * 它必须反过来变红并改成断言「保住」——别让它变成一条永远绿的假测试。
     */
    @Test
    public void workdayAlarm_holidayChoice_isLostOnRoundTrip() {
        Alarm a = new Alarm(1, 7, 30, "闹钟", Alarm.Mode.WORKDAY, true);
        a.cycleHoliday = true;

        List<Alarm> list = new ArrayList<>();
        list.add(a);
        List<Alarm> back = Alarm.fromJson(jsonOf(list));

        assertEquals(1, back.size());
        assertEquals("钉住现状：非自带班表的闹钟，cycleHoliday 往返会丢",
                false, back.get(0).cycleHoliday);
    }

    /**
     * 「每天」同样丢。
     */
    @Test
    public void dailyAlarm_holidayChoice_isLostOnRoundTrip() {
        Alarm a = new Alarm(1, 6, 22, "闹钟", Alarm.Mode.DAILY, true);
        a.cycleHoliday = true;

        List<Alarm> list = new ArrayList<>();
        list.add(a);
        List<Alarm> back = Alarm.fromJson(jsonOf(list));

        assertEquals("钉住现状：DAILY 的 cycleHoliday 往返也会丢",
                false, back.get(0).cycleHoliday);
    }

    /**
     * 对照组：自带班表（自定义）能保住——这是真机上确实成立的那一半。
     */
    @Test
    public void customAlarm_holidayChoice_survivesRoundTrip() {
        Alarm a = new Alarm(1, 6, 22, "闹钟", Alarm.Mode.CUSTOM, true);
        a.applyOwnRule(WeekSchedule.Rule.cycle(7, 0b0011111L, LocalDate.now(), null, true));

        List<Alarm> list = new ArrayList<>();
        list.add(a);
        List<Alarm> back = Alarm.fromJson(jsonOf(list));

        assertEquals("自带班表时必须保住——真机上这条是对的",
                true, back.get(0).cycleHoliday);
    }

    /**
     * 非自带班表的闹钟，排程用的是<b>全局</b>规则，自己那个 cycleHoliday 不参与。
     */
    @Test
    public void workdayAlarm_schedulingIgnoresItsOwnHolidayFlag() {
        Alarm a = new Alarm(1, 7, 30, "闹钟", Alarm.Mode.WORKDAY, true);
        a.cycleHoliday = false;   // 用户明确关掉「跳过节假日」

        // 全局是「跟节假日」
        WeekSchedule.Rule global = WeekSchedule.Rule.cycle(
                7, 0b1111111L, LocalDate.now(), null, true);

        WeekSchedule.Rule used = a.ruleFor(global);
        assertNull("非自带班表时 ownRule() 必须为 null", a.ownRule());
        assertTrue("钉住现状：排程用的是全局那张表，自己那个 false 不生效",
                used.cycleHoliday);
    }
}
