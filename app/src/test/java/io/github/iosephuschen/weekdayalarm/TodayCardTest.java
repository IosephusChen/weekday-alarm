package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 「今天状态卡」与 4×2 桌面小组件共用的文案规则（v0.76.1 从 MainActivity 抽出）。
 *
 * <p>这些字符串同时出现在首页卡片和桌面小组件上——同一天两处必须逐字一致，
 * 否则用户只会更疑心哪个错了。规则本身从 v0.30.0 / v0.74.1 起就没变过，
 * 这条测试把既有行为原样钉死，防的是抽取过程改丢字。
 */
public class TodayCardTest {

    private static final LocalDate today = LocalDate.of(2026, 10, 25); // 周日，固定日期

    // ---------- 大字段 ----------

    @Test
    public void statusText_fourStates() {
        assertEquals("今天请假", TodayCard.statusText(true, false, false));
        assertEquals("今天加班", TodayCard.statusText(false, true, true));
        assertEquals("今天上班", TodayCard.statusText(false, false, true));
        assertEquals("今天休息", TodayCard.statusText(false, false, false));
    }

    // ---------- 大字段里的班次名（2026-12-09 真机查出） ----------

    /**
     * 班次名不该被腰斩（2026-12-09 真机查出）。
     *
     * <p>真机现场：轮班制里把班次建成英文名 `night`（23:00 开始），首页大字
     * 显示成「<b>今天ni</b>」——后半截直接没了，也没有省略号。用户看到的是半个词。
     *
     * <p>根因：旧实现无条件 {@code substring(0, 2)}。那条「截到 2 字」的约束是为中文
     * 班次名（「夜班」「白班」）定的——注释写的是「超过 4 个字会换行或缩字号」。
     * 但英文名按字符数截，`night` 只剩 `ni`，信息直接丢一半。
     */
    @Test
    public void statusText_englishShiftName_notCutInHalf() {
        assertEquals("英文班次名不许腰斩——旧实现 substring(0,2) 会给出「今天ni」",
                "今天night", TodayCard.statusText(false, false, true, "night"));
    }

    /**
     * 中文班次名照旧压到 2 字（「今天夜班」），这条约束不能因为上一条被改丢。
     */
    @Test
    public void statusText_chineseShiftName_stillTwoChars() {
        assertEquals("中文名仍截 2 字", "今天夜班",
                TodayCard.statusText(false, false, true, "夜班八点"));
    }

    // ---------- 角标 ----------

    @Test
    public void chipText_comesFromWeekScheduleDescribe() {
        // 角标就是 WeekSchedule.describe 的薄包装，首页 chip 与桌面 chip 同源
        assertEquals(WeekSchedule.describe(PrefsRuleFixture.doubleRest(), today),
                TodayCard.chipText(PrefsRuleFixture.doubleRest(), today));
    }

    // ---------- 副信息前缀 ----------

    @Test
    public void dayTagText_priorityAndEmptyForPlainWorkday() {
        assertEquals("个人请假", TodayCard.dayTagText(WeekSchedule.DayType.WORK, true, false));
        assertEquals("个人加班", TodayCard.dayTagText(WeekSchedule.DayType.REST, false, true));
        assertEquals("调休补班", TodayCard.dayTagText(WeekSchedule.DayType.MAKEUP_WORK, false, false));
        assertEquals("法定节假日", TodayCard.dayTagText(WeekSchedule.DayType.HOLIDAY, false, false));
        // v1.1.0：休息日不再出前缀。角标写「休 2 天」、大字写「今天休息」，
        // 第三遍「休息日 · 下次闹钟…」只是在重复大字，还挤掉半句副标题
        assertEquals("休息日不出前缀", "",
                TodayCard.dayTagText(WeekSchedule.DayType.REST, false, false));
        assertEquals("普通上班日不出前缀", "",
                TodayCard.dayTagText(WeekSchedule.DayType.WORK, false, false));
    }

    // ---------- 响铃时刻 ----------

    @Test
    public void ringText_relativeWordsThenDate() {
        assertEquals("今天只写时分", "07:00",
                TodayCard.ringText(at(0, 7, 0), today));
        assertEquals("明天加前缀", "明天 07:00",
                TodayCard.ringText(at(1, 7, 0), today));
        assertEquals("后天加前缀", "后天 07:00",
                TodayCard.ringText(at(2, 7, 0), today));
        assertEquals("更远补日期星期", "10月30日 周五 07:00",
                TodayCard.ringText(at(5, 7, 0), today));
    }

    @Test
    public void ringText_labelAppendedWhenPresent() {
        assertEquals("明天 07:00 起床",
                TodayCard.ringText(new ScheduleManager.NextAlarm(dt(1, 7, 0), "起床", 1), today));
        assertEquals("没有名字不补空格", "明天 07:00",
                TodayCard.ringText(new ScheduleManager.NextAlarm(dt(1, 7, 0), "", 1), today));
        assertEquals("null 名字不补空格", "明天 07:00",
                TodayCard.ringText(new ScheduleManager.NextAlarm(dt(1, 7, 0), null, 1), today));
    }

    // ---------- 副信息整行 ----------

    @Test
    public void subText_vacationOverridesEverything() {
        // 请假当天一律「个人请假 · 闹钟全部跳过」，哪怕有闹钟、是上班日
        assertEquals("个人请假 · 闹钟全部跳过",
                TodayCard.subText("个人请假", at(0, 7, 0), today, true, true, true));
    }

    @Test
    public void subText_noAlarmExplainsWhy() {
        assertEquals("上班日说清楚今天没有要响的",
                "今天上班，但没有要响的闹钟",
                TodayCard.subText("", null, today, true, false, false));
        assertEquals("休息日只说没有启用的闹钟",
                "没有启用的闹钟",
                TodayCard.subText("", null, today, false, false, false));
    }

    /**
     * 闹钟开着、只是班表里没有要响的日子（v1.23.11）。
     *
     * <p>同一条路径 {@code next == null} 下有截然不同的两种原因，原来共用一句
     * 「没有启用的闹钟」——用户 2026-11-08 指出：闹钟明明是绿点，App 说它没启用。
     */
    @Test
    public void subText_saysAlarmsAreOnWhenOnlyScheduleIsQuiet() {
        assertEquals("开着但不响，要说成班表的问题",
                "闹钟开着，但这几天的班表都不响",
                TodayCard.subText("", null, today, false, false, true));
        assertEquals("上班日仍是那一句：今天确实没有要响的",
                "今天上班，但没有要响的闹钟",
                TodayCard.subText("", null, today, true, false, true));
    }

    @Test
    public void subText_alwaysNamesTheSubject() {
        assertEquals("当天也写「下次闹钟」，不再用没宾语的「下一个」",
                "下次闹钟 23:59",
                TodayCard.subText("", at(0, 23, 59), today, true, false, true));
        assertEquals("休息日不再带前缀：大字已经说了「今天休息」",
                "下次闹钟 明天 07:00",
                TodayCard.subText("", at(1, 7, 0), today, false, false, true));
        assertEquals("调休补班日也带前缀",
                "调休补班 · 下次闹钟 明天 07:00",
                TodayCard.subText("调休补班", at(1, 7, 0), today, true, false, true));
    }

    @Test
    public void nextTail_isTheSameWordsAsSubTextTail() {
        // 4×2 部件与本月班表底部都用这一句，三处必须是同一串字
        assertEquals("下次闹钟 明天 07:00",
                TodayCard.nextTail(at(1, 7, 0), today));
        assertEquals("下次闹钟 23:59",
                TodayCard.nextTail(at(0, 23, 59), today));
    }

    // ---------- 工具 ----------

    private static LocalDateTime dt(int dayOffset, int hour, int minute) {
        return today.plusDays(dayOffset).atTime(hour, minute);
    }

    /** 无标签闹钟——ringText 的相对词用例要的就是「今天只写时分」的干净输出。 */
    private static ScheduleManager.NextAlarm at(int dayOffset, int hour, int minute) {
        return new ScheduleManager.NextAlarm(dt(dayOffset, hour, minute), null, 1);
    }

    /** 双休规则。只为 chipText 用例服务，anchor 取值不影响结论。 */
    static final class PrefsRuleFixture {
        static WeekSchedule.Rule doubleRest() {
            return new WeekSchedule.Rule(WeekSchedule.Mode.DOUBLE_REST, today, false);
        }
    }
}
