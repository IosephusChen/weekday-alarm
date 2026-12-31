package io.github.iosephuschen.weekdayalarm;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 按天覆盖（请假 / 加班 / 补班迁移）。设置持久化的分块实现；对外入口见 Prefs。 */
final class PrefsDayPlan {

    private PrefsDayPlan() {
    }

    private static SharedPreferences sp(Context c) {
        return Prefs.raw(c);
    }



    /**
     * 全部按天覆盖：日期 → 班次 id。
     *
     * <p>{@link WeekSchedule#DAY_LEAVE} 表示请假，{@link WeekSchedule#DAY_OVERTIME_ANY}
     * 表示老数据迁过来的「加班但没指定班次」。表里没有的日期按轮转规则算。
     *
     * <p>第一次读时会先把两个旧日期集合搬进来（{@link #ensureDayPlanMigrated}），
     * 所以老用户升级后看见的还是原来那几天，不用重设。
     *
     * <p>损坏条目逐条忽略：一天的解析失败不能让整张表变空——那等于把这个月的请假
     * 和加班全丢了，用户只会看到闹钟在请假日乱响。
     */
    public static Map<LocalDate, Integer> getDayPlan(Context c) {
        ensureDayPlanMigrated(c);
        Map<LocalDate, Integer> out = new HashMap<>();
        String raw = sp(c).getString(Prefs.KEY_DAY_PLAN, null);
        if (raw == null || raw.isEmpty()) return out;
        try {
            JSONObject o = new JSONObject(raw);
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                try {
                    out.put(LocalDate.parse(k), o.optInt(k, WeekSchedule.DAY_LEAVE));
                } catch (Exception ignore) {
                }
            }
        } catch (Exception ignore) {
        }
        return out;
    }

    public static void setDayPlan(Context c, Map<LocalDate, Integer> plan) {
        ensureDayPlanMigrated(c);
        sp(c).edit().putString(Prefs.KEY_DAY_PLAN, encodeDayPlan(plan)).apply();
    }

    /** 这天在覆盖表里的值；没有例外返回 {@code null}。 */
    public static Integer getDayShift(Context c, LocalDate d) {
        return getDayPlan(c).get(d);
    }

    /** 把某天设成某个班次 / 请假（传 {@link WeekSchedule#DAY_LEAVE}）。 */
    public static void setDayShift(Context c, LocalDate d, int value) {
        Map<LocalDate, Integer> plan = getDayPlan(c);
        plan.put(d, value);
        setDayPlan(c, plan);
    }

    /** 清掉某天的例外，回到「按规则算」。 */
    public static void clearDayShift(Context c, LocalDate d) {
        Map<LocalDate, Integer> plan = getDayPlan(c);
        if (plan.remove(d) != null) setDayPlan(c, plan);
    }

    private static String encodeDayPlan(Map<LocalDate, Integer> plan) {
        JSONObject o = new JSONObject();
        if (plan != null) {
            for (Map.Entry<LocalDate, Integer> e : plan.entrySet()) {
                if (e.getKey() == null || e.getValue() == null) continue;
                try {
                    o.put(e.getKey().toString(), e.getValue().intValue());
                } catch (Exception ignore) {
                }
            }
        }
        return o.toString();
    }

    /**
     * 把 v1.10.x 的两个日期集合搬进新表，只做一次。
     *
     * <p>加班日给一个班次 id：有班次就取第一个——老版本没有记录「加的是哪个班」，
     * 取哪个都是猜，第一个至少与旧行为一致（旧代码也是退回第一个勾选的班次）。
     * 一个班次都没建过就记 {@link WeekSchedule#DAY_OVERTIME_ANY}，行为完全照旧。
     *
     * <p>同一天两边都有（旧版允许「假加」）→ 请假优先。旧版日历也是这么显示的：
     * 底色只能选一个，请假压过加班。
     */
    private static void ensureDayPlanMigrated(Context c) {
        SharedPreferences p = sp(c);
        if (p.getBoolean(Prefs.KEY_DAY_PLAN_MIGRATED, false)) return;
        Map<LocalDate, Integer> plan = new HashMap<>();
        for (String s : p.getStringSet(Prefs.KEY_VACATION_DATES, Collections.emptySet())) {
            try {
                plan.put(LocalDate.parse(s), WeekSchedule.DAY_LEAVE);
            } catch (Exception ignore) {
            }
        }
        // v1.23.12：老数据里没记班次，取哪一个取决于这张班表有没有班次概念。
        // 自定义七天没有轮班表，写正数 id 会被读取端当残影——搬过来等于没搬。
        // 这里不能调 PrefsSchedule.getRule()：它内部要 getDayPlan()，而本方法正是从那里来的。
        boolean hasShifts = hasShiftsRaw(c);
        int firstShift = hasShifts ? firstShiftId(c) : -1;
        for (String s : p.getStringSet(Prefs.KEY_OVERTIME_DATES, Collections.emptySet())) {
            try {
                LocalDate d = LocalDate.parse(s);
                if (!plan.containsKey(d)) {
                    plan.put(d, firstShift >= 0 ? firstShift : WeekSchedule.DAY_OVERTIME_ANY);
                }
            } catch (Exception ignore) {
            }
        }
        p.edit().putString(Prefs.KEY_DAY_PLAN, encodeDayPlan(plan))
                .putBoolean(Prefs.KEY_DAY_PLAN_MIGRATED, true).apply();
    }

    /**
     * 「这张班表有没有班次」的轻量版（v1.23.12）。
     *
     * <p>与 {@link WeekSchedule.Rule#hasShifts()} 同一判据，但不构造 Rule——
     * 迁移发生在 {@link #getDayPlan} 内部，而 Rule 的构造函数里就要读 dayPlan，
     * 调 {@code PrefsSchedule.getRule()} 会无限递归。
     */
    private static boolean hasShiftsRaw(Context c) {
        return PrefsSchedule.getWeekMode(c).isCycle() && PrefsSchedule.getShiftCycle(c) != null;
    }

    private static int firstShiftId(Context c) {
        for (Shift s : PrefsSchedule.getShifts(c)) {
            if (s != null) return s.id;
        }
        return -1;
    }

    /** 全部请假日期（损坏条目自动忽略）。 */
    public static Set<LocalDate> getVacationDates(Context c) {
        Set<LocalDate> out = new HashSet<>();
        for (Map.Entry<LocalDate, Integer> e : getDayPlan(c).entrySet()) {
            if (e.getValue() != null && e.getValue() == WeekSchedule.DAY_LEAVE) out.add(e.getKey());
        }
        return out;
    }

    /** 整体替换请假集合（备份恢复用）；加班项原样保留。 */
    public static void setVacationDates(Context c, Set<LocalDate> dates) {
        Map<LocalDate, Integer> plan = getDayPlan(c);
        plan.values().removeIf(v -> v != null && v == WeekSchedule.DAY_LEAVE);
        if (dates != null) {
            for (LocalDate d : dates) plan.put(d, WeekSchedule.DAY_LEAVE);
        }
        setDayPlan(c, plan);
    }

    /** 某天是否被标记为个人请假（请假日全部闹钟不响）。 */
    public static boolean isVacation(Context c, LocalDate d) {
        Integer v = getDayShift(c, d);
        return v != null && v == WeekSchedule.DAY_LEAVE;
    }

    public static void addVacation(Context c, LocalDate d) {
        setDayShift(c, d, WeekSchedule.DAY_LEAVE);
    }

    public static void removeVacation(Context c, LocalDate d) {
        if (isVacation(c, d)) clearDayShift(c, d);
    }


    /** 全部加班日期（含「加班但没指定班次」的老数据）。 */
    public static Set<LocalDate> getOvertimeDates(Context c) {
        Set<LocalDate> out = new HashSet<>();
        // v1.23.12：判据统一到 Rule.effectiveOverride。原来这里只看 isCycle()，
        // 自定义七天的正数 id 被算成加班，而按钮 / 格子按 hasShifts() 判残影——
        // 同一份数据，闹钟响、格子不显示。
        // 现在只解析一次规则，循环里是纯函数；不再逐日读 Prefs。
        WeekSchedule.Rule rule = PrefsSchedule.getRule(c);
        for (Map.Entry<LocalDate, Integer> e : getDayPlan(c).entrySet()) {
            Integer v = rule.effectiveOverride(e.getValue());
            if (v == null || v == WeekSchedule.DAY_LEAVE) continue;
            out.add(e.getKey());
        }
        return out;
    }

    /** 整体替换加班集合（备份恢复用）；请假项原样保留。 */
    public static void setOvertimeDates(Context c, Set<LocalDate> dates) {
        Map<LocalDate, Integer> plan = getDayPlan(c);
        plan.values().removeIf(v -> v != null && v != WeekSchedule.DAY_LEAVE);
        int firstShift = firstShiftId(c);
        int value = firstShift >= 0 ? firstShift : WeekSchedule.DAY_OVERTIME_ANY;
        if (dates != null) {
            for (LocalDate d : dates) {
                if (!plan.containsKey(d)) plan.put(d, value);
            }
        }
        setDayPlan(c, plan);
    }

    /** 某天是否被标记为个人加班（休息日标记后「仅上班日」闹钟当天照响）。 */
    public static boolean isOvertime(Context c, LocalDate d) {
        // v1.23.12：判据统一到 Rule.effectiveOverride——自定义七天 + 正数 id 这种
        // 残影，四处（这里 / getOvertimeDates / 按钮 / 日历）必须给出同一个答案
        Integer v = PrefsSchedule.getRule(c).effectiveOverride(getDayShift(c, d));
        return v != null && v != WeekSchedule.DAY_LEAVE;
    }

    /**
     * 标加班，但没说上哪个班。
     *
     * <p>只有一个班次时直接用它的 id——「我们厂只有一个班」是常见情况，让用户为
     * 一个选项再点一次没有意义。多个班次或没有班次时记
     * {@link WeekSchedule#DAY_OVERTIME_ANY}，行为与旧版一致；日历里可以再改。
     */
    public static void addOvertime(Context c, LocalDate d) {
        // v1.11.2：没有班次的班表一律记 -2。不判模式的话，一个只建过白班的
        // 双休用户会被写成「白班」，而那个 id 在双休下不生效——标了等于没标
        //
        // v1.23.12：判据从 `PrefsSchedule.getWeekMode().isCycle()` 换成 `PrefsSchedule.getRule().hasShifts()`。
        // 自定义七天也是 CYCLE，但没有轮班表——旧写法会存一个正数 id，而读取端
        // 按 hasShifts() 判它是残影，结果按钮文案和日历格子都不动（用户实测）。
        List<Shift> shifts = PrefsSchedule.getRule(c).hasShifts() ? PrefsSchedule.getShifts(c) : null;
        int value = shifts != null && shifts.size() == 1 && shifts.get(0) != null
                ? shifts.get(0).id : WeekSchedule.DAY_OVERTIME_ANY;
        setDayShift(c, d, value);
    }

    public static void removeOvertime(Context c, LocalDate d) {
        if (isOvertime(c, d)) clearDayShift(c, d);
    }
}
