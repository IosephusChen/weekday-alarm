package io.github.iosephuschen.weekdayalarm;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.List;

/** 排班（大小周 / 轮班 / 班次表 / 轮班备份 / 一周开始日）。设置持久化的分块实现；对外入口见 Prefs。 */
final class PrefsSchedule {

    private PrefsSchedule() {
    }

    private static SharedPreferences sp(Context c) {
        return Prefs.raw(c);
    }


    public static boolean isWeekBig(Context c) {
        return sp(c).getBoolean(Prefs.KEY_WEEK_BIG, true);
    }

    /** 基准周六：必须是一个「大周的周六」。 */
    public static LocalDate getAnchor(Context c) {
        String s = sp(c).getString(Prefs.KEY_ANCHOR, null);
        if (s != null) {
            try {
                return LocalDate.parse(s);
            } catch (Exception ignore) {
            }
        }
        return WeekSchedule.saturdayOf(LocalDate.now());
    }

    public static void setAnchor(Context c, LocalDate anchor) {
        sp(c).edit().putString(Prefs.KEY_ANCHOR, anchor.toString()).apply();
    }

    /**
     * 周休制度（v0.27.0）：双休 / 单休（周日）/ 单休（周六）/ 大小周。
     *
     * 默认大小周——老用户升级后没有这个键，必须保持原来的排班不变，
     * 否则一升级日历全变、闹钟全错。
     */
    public static WeekSchedule.Mode getWeekMode(Context c) {
        SharedPreferences p = sp(c);
        // v1.23.21：键不存在 = 从没设过（新装、或跳过了引导）。原来这里顺手给 0（大小周），
        // 于是一个选项都没选的人被排成大小周——小周那个周六 07:30 会响。
        // 只影响从没写过这个键的安装：老用户哪怕存的就是 0，也走下面那行、仍是大小周。
        if (!p.contains(Prefs.KEY_WEEK_MODE)) return WeekSchedule.Mode.DOUBLE_REST;
        return WeekSchedule.Mode.fromOrdinal(p.getInt(Prefs.KEY_WEEK_MODE, 0));
    }

    public static void setWeekMode(Context c, WeekSchedule.Mode mode) {
        sp(c).edit().putInt(Prefs.KEY_WEEK_MODE, mode == null ? 0 : mode.ordinal()).apply();
    }

    /** 打包成一次判断所需的全部上下文；调度、日历、小组件、睡前提醒统一用它。 */
    public static WeekSchedule.Rule getRule(Context c) {
        int[] shiftCycle = getShiftCycle(c);
        List<Shift> defs = shiftCycle == null ? null : getShifts(c);
        // v1.11.0：按天覆盖与全局班次表。班次不分模式——双休用户标加班同样要选一个班次，
        // 「只有轮班才有班次」是 v1.8.0 的实现细节，不该漏到这一层
        List<Shift> all = getShifts(c);
        return new WeekSchedule.Rule(
                getWeekMode(c), getAnchor(c), isSmallRestSat(c),
                getCycleLen(c), getCycleMask(c), getCycleStart(c),
                getCycleTimes(c), isCycleHoliday(c),
                shiftCycle, defs == null || defs.isEmpty() ? null : defs.toArray(new Shift[0]),
                PrefsDayPlan.getDayPlan(c), all.isEmpty() ? null : all.toArray(new Shift[0]));
    }

    public static int getCycleKind(Context c) {
        return sp(c).getInt(Prefs.KEY_CYCLE_KIND, Prefs.CYCLE_KIND_WEEK) == Prefs.CYCLE_KIND_ROTATION
                ? Prefs.CYCLE_KIND_ROTATION : Prefs.CYCLE_KIND_WEEK;
    }

    public static void setCycleKind(Context c, int kind) {
        sp(c).edit().putInt(Prefs.KEY_CYCLE_KIND,
                kind == Prefs.CYCLE_KIND_ROTATION ? Prefs.CYCLE_KIND_ROTATION : Prefs.CYCLE_KIND_WEEK).apply();
    }

    /** 周期天数。越界夹到 1~62——脏数据不能让排班除零。 */
    public static int getCycleLen(Context c) {
        int n = sp(c).getInt(Prefs.KEY_CYCLE_LEN, 7);
        return Math.max(1, Math.min(n, WeekSchedule.Rule.MAX_CYCLE_LEN));
    }

    public static void setCycleLen(Context c, int len) {
        sp(c).edit().putInt(Prefs.KEY_CYCLE_LEN,
                Math.max(1, Math.min(len, WeekSchedule.Rule.MAX_CYCLE_LEN))).apply();
    }

    /**
     * 循环里哪天上班的位掩码，第 0 位 = 第 1 天。
     *
     * <p>默认「周一到周五上班」而不是 0（全休）：用户从「自定义」入口点进来时，
     * 看到的是一个能直接用的双休变体，而不是一张全灰的表还要自己从头点亮。
     */
    public static long getCycleMask(Context c) {
        long m = sp(c).getLong(Prefs.KEY_CYCLE_MASK, 0b0011111L);
        return m & WeekSchedule.Rule.maskOf(getCycleLen(c));
    }

    public static void setCycleMask(Context c, long mask) {
        sp(c).edit().putLong(Prefs.KEY_CYCLE_MASK, mask).apply();
    }

    public static LocalDate getCycleStart(Context c) {
        String s = sp(c).getString(Prefs.KEY_CYCLE_START, null);
        if (s != null) {
            try {
                return LocalDate.parse(s);
            } catch (Exception ignore) {
            }
        }
        // 缺省取「本周一」：自定义是按星期勾的，周一当第 1 天最符合直觉。
        return LocalDate.now().with(java.time.DayOfWeek.MONDAY);
    }

    public static void setCycleStart(Context c, LocalDate start) {
        if (start == null) return;
        sp(c).edit().putString(Prefs.KEY_CYCLE_START, start.toString()).apply();
    }

    /**
     * 循环里每天的时间（分钟，-1 = 休息）；没设过返回 null。
     *
     * <p>存成逗号分隔的字符串而不是数组：SharedPreferences 没有 int[]，
     * 而这个东西只在排班推算时读一次，解析开销可以忽略。
     * 长度对不上当前周期一律当 null——宁可退化成「跟闹钟时间」，也不要越界。
     */
    public static int[] getCycleTimes(Context c) {
        String s = sp(c).getString(Prefs.KEY_CYCLE_TIMES, null);
        if (s == null || s.isEmpty()) return null;
        String[] parts = s.split(",");
        int len = getCycleLen(c);
        if (parts.length != len) return null;
        int[] out = new int[len];
        try {
            for (int i = 0; i < len; i++) {
                int v = Integer.parseInt(parts[i].trim());
                out[i] = (v >= 0 && v <= 1439) ? v : -1;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return out;
    }

    public static void setCycleTimes(Context c, int[] times) {
        if (times == null || times.length == 0) {
            sp(c).edit().remove(Prefs.KEY_CYCLE_TIMES).apply();
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < times.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(times[i]);
        }
        sp(c).edit().putString(Prefs.KEY_CYCLE_TIMES, sb.toString()).apply();
    }

    /** 用户定义的班次（白 / 夜 / 值班…）。没配过返回空表，不返回 null。 */
    public static List<Shift> getShifts(Context c) {
        return Shift.fromJson(sp(c).getString(Prefs.KEY_SHIFT_DEFS, null));
    }

    public static void setShifts(Context c, List<Shift> shifts) {
        sp(c).edit().putString(Prefs.KEY_SHIFT_DEFS, Shift.toJson(shifts)).apply();
    }

    /** 下一个可用的班次 id：取现有最大值 +1，删掉的 id 不复用（老闹钟不会指错人）。 */
    public static int nextShiftId(Context c) {
        int max = 0;
        for (Shift s : getShifts(c)) {
            if (s.id > max) max = s.id;
        }
        return max + 1;
    }

    /**
     * 循环里每天是哪个班次，{@code -1} = 休息；没配过返回 {@code null}。
     *
     * <p>长度必须等于当前周期，否则当没配——宁可退回「逐日时刻」的老路径，
     * 也不要拿一张长度对不上的表去索引，那样会算出别人那天的班。
     */
    public static int[] getShiftCycle(Context c) {
        String s = sp(c).getString(Prefs.KEY_SHIFT_CYCLE, null);
        if (s == null || s.isEmpty()) return null;
        String[] parts = s.split(",");
        int len = getCycleLen(c);
        if (parts.length != len) return null;
        int[] out = new int[len];
        try {
            for (int i = 0; i < len; i++) {
                out[i] = Integer.parseInt(parts[i].trim());
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return out;
    }

    /**
     * 存「每天哪个班」，同时把「上不上班」的位掩码一起写掉。
     *
     * <p>两个字段必须同源：日历、小组件、{@code dayType} 只读 mask，闹钟时刻只读
     * shift cycle。分开写就会出现「日历说上班、闹钟说休息」，而这种错只有到那天
     * 早上才会被发现。
     */
    public static void setShiftCycle(Context c, int[] cycle) {
        if (cycle == null || cycle.length == 0) {
            sp(c).edit().remove(Prefs.KEY_SHIFT_CYCLE).apply();
            return;
        }
        long mask = 0;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cycle.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(cycle[i]);
            if (cycle[i] >= 0 && i < WeekSchedule.Rule.MAX_CYCLE_LEN) mask |= (1L << i);
        }
        sp(c).edit()
                .putString(Prefs.KEY_SHIFT_CYCLE, sb.toString())
                .putLong(Prefs.KEY_CYCLE_MASK, mask)
                .apply();
    }

    /** 是否已经配过班次表（有定义 + 有循环）。 */
    public static boolean hasShifts(Context c) {
        return getShiftCycle(c) != null && !getShifts(c).isEmpty();
    }

    public static void saveRotationBackup(Context c, LocalDate start, int[] cycle,
                                          boolean holiday) {
        if (cycle == null || cycle.length < 2) return;
        try {
            JSONObject o = new JSONObject();
            o.put("len", cycle.length);
            o.put("start", start == null ? "" : start.toString());
            JSONArray a = new JSONArray();
            for (int v : cycle) a.put(v);
            o.put("cycle", a);
            o.put("holiday", holiday);
            sp(c).edit().putString(Prefs.KEY_ROTATION_BACKUP, o.toString()).apply();
        } catch (Exception ignored) {
            // 备份坏了大不了下次从默认值开始重排，绝不能让它影响保存本身
        }
    }

    /** 上次的轮班表；没排过或数据坏了返回 {@code null}。 */
    public static Prefs.Rotation getRotationBackup(Context c) {
        String s = sp(c).getString(Prefs.KEY_ROTATION_BACKUP, null);
        if (s == null || s.isEmpty()) return null;
        try {
            JSONObject o = new JSONObject(s);
            JSONArray a = o.optJSONArray("cycle");
            if (a == null || a.length() < 2) return null;
            int[] cycle = new int[a.length()];
            for (int i = 0; i < a.length(); i++) cycle[i] = a.optInt(i, -1);
            String startStr = o.optString("start", "");
            LocalDate start = startStr.isEmpty() ? null : LocalDate.parse(startStr);
            Boolean holiday = o.has("holiday") ? Boolean.valueOf(o.optBoolean("holiday")) : null;
            return new Prefs.Rotation(a.length(), start, cycle, holiday);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 循环模式下是否跟随法定节假日。
     *
     * <p>默认值按入口分：自定义（勾星期）多是服务业、教培，春节真放假 → 跟；
     * 轮班（几天一倒）多是医院、工厂、安保，春节照上班 → 不跟。
     * 跟错方向的代价是整段假期不响或整段假期乱响，所以这个默认值不能一刀切。
     */
    public static boolean isCycleHoliday(Context c) {
        return sp(c).getBoolean(Prefs.KEY_CYCLE_HOLIDAY, getCycleKind(c) == Prefs.CYCLE_KIND_WEEK);
    }

    public static void setCycleHoliday(Context c, boolean follow) {
        sp(c).edit().putBoolean(Prefs.KEY_CYCLE_HOLIDAY, follow).apply();
    }

    /**
     * 一周从周几开始：0 = 周一，1 = 周日。
     *
     * <p>只影响日历与「本周班表」的排列，不参与排班计算——大小周以周六为切换点、
     * 双休单休是固定星期，跟这个设置无关，所以改它不会动任何闹钟。
     * 读越界（脏数据 / 手改配置）一律按周一起始，和默认值一致。
     */
    public static int getWeekStart(Context c) {
        return sp(c).getInt(Prefs.KEY_WEEK_START, Prefs.WEEK_START_MONDAY) == Prefs.WEEK_START_SUNDAY
                ? Prefs.WEEK_START_SUNDAY : Prefs.WEEK_START_MONDAY;
    }

    public static void setWeekStart(Context c, int weekStart) {
        sp(c).edit().putInt(Prefs.KEY_WEEK_START,
                weekStart == Prefs.WEEK_START_SUNDAY ? Prefs.WEEK_START_SUNDAY : Prefs.WEEK_START_MONDAY).apply();
    }

    public static boolean isSundayFirst(Context c) {
        return getWeekStart(c) == Prefs.WEEK_START_SUNDAY;
    }

    public static boolean isSmallRestSat(Context c) {
        return sp(c).getBoolean(Prefs.KEY_SMALL_REST_SAT, false);
    }

    public static void setSmallRestSat(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_SMALL_REST_SAT, v).apply();
    }
}
