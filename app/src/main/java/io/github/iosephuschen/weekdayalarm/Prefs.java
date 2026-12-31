package io.github.iosephuschen.weekdayalarm;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 设置持久化：存盘键常量与对外入口。
 *
 * <p>2026-12-31：实现按主题拆到同包 6 个小类（PrefsSchedule / PrefsAlarms / PrefsDayPlan /
 * PrefsRing / PrefsBedtime / PrefsMisc），这里每个方法只剩一行转发，调用点、键名与行为不变。
 * KEY_* 常量必须留在本类：FrozenKeysTest 用反射逐个核对。
 */
public final class Prefs {


    static final String NAME = "weekday_alarm";   // 包内可见：测试要直接读盘上原值，见 PrefsTest 的迁移用例
    /**
     * 设备状态单独一个文件（2026-11-14）：备份规则排除它。
     *
     * <p>关机闹钟的 RTC 时刻只对当前这台设备有意义；跟着云备份/换机恢复走，
     * 新机就会拿到一条「本地有记录、RTC 里不存在」的时刻。
     */
    static final String DEVICE_NAME = "weekday_alarm_device";
    public static final String KEY_WEEK_BIG = "week_big";        // 本周是否大周
    public static final String KEY_ANCHOR = "anchor";            // 基准周六（大周周六）yyyy-MM-dd
    public static final String KEY_WEEK_MODE = "week_mode";      // 周休制度序号（v0.27.0，见 WeekSchedule.Mode）
    public static final String KEY_WEEK_START = "week_start";    // 一周开始日：0=周一，1=周日（v0.28.0，仅影响显示）
    public static final String KEY_ALARM_HOUR = "alarm_hour";    // 旧单闹钟时间（v0.11.0 起迁移到 alarms）
    public static final String KEY_ALARM_MIN = "alarm_min";
    public static final String KEY_ALARMS = "alarms_json";       // 多闹钟列表（Alarm.toJson）
    public static final String KEY_ALARMS_MIGRATED = "alarms_migrated";
    public static final String KEY_SMALL_REST_SAT = "small_rest_sat";
    public static final String KEY_HORIZON = "horizon_days"; // 提醒范围（天）
    public static final String KEY_SCHEDULED = "scheduled_dates"; // 已设置的闹钟日期集合
    public static final String KEY_FSI_GUIDED = "fsi_guided";     // 全屏意图权限是否已引导过（只引导一次）
    public static final String KEY_POPUP_GUIDED = "popup_guided"; // 弹窗权限引导：用户点过「我已开启」后不再提示
    public static final String KEY_LAST_RUN_VERSION = "last_run_version"; // 上次运行的 versionCode（升级后自动重排用）
    public static final String KEY_VACATION_DATES = "vacation_dates"; // 个人请假日期集合（yyyy-MM-dd）
    public static final String KEY_OVERTIME_DATES = "overtime_dates"; // 个人加班日期集合（yyyy-MM-dd）
    // v1.11.0：请假与加班合并成一张「按天覆盖」表（日期 → 班次 id，-1 = 请假）。
    // 两个旧键只读不写：升级时迁进新表，之后一直留着是为了回滚——删掉旧键，
    // 用户退回旧版本就什么记录都没有了。
    public static final String KEY_DAY_PLAN = "day_plan";
    public static final String KEY_DAY_PLAN_MIGRATED = "day_plan_migrated";
    public static final String KEY_VOLKEY_ACTION = "volkey_action";   // 音量键作用：0 无 / 1 稍后提醒 / 2 关闭
    public static final String KEY_POWERKEY_ACTION = "powerkey_action"; // 电源键作用：同上
    public static final String KEY_FADE_IN = "fade_in";               // 铃声渐响（约 30 秒到设定音量）
    public static final String KEY_VIBRATE = "alarm_vibrate";          // 响铃时是否震动，默认开
    public static final String KEY_RING_MINUTES = "ring_minutes";      // 响铃多久自动停止，0 = 不限（一直响）
    public static final String KEY_RINGTONE_URI = "ringtone_uri";        // 自定义铃声 Uri（content://），空=系统默认闹钟铃
    public static final String KEY_SNOOZE_MINUTES = "snooze_minutes"; // 稍后提醒间隔（分钟），默认 5
    public static final String KEY_SNOOZE_TIMES = "snooze_times";       // 每次响铃最多稍后几次，-1 = 不限
    public static final String KEY_PRE_NOTICE_MINUTES = "pre_notice_minutes"; // 提前多久发通知栏提醒，0 = 关闭
    // v0.41.0：上次选过的非零提前量。关掉再打开时要回到这个数，而不是默认值——
    // 否则「临时关一下」会被人悄悄改成 1 小时，用户下次被提前一小时吵醒会莫名其妙
    public static final String KEY_PRE_NOTICE_LAST = "pre_notice_last_minutes";
    public static final String KEY_GUIDE_SEEN = "guide_seen";             // 使用说明是否已自动展开过（v0.22.1）
    public static final String KEY_ONBOARD_DONE = "onboard_done";         // 新手引导是否已看过（v0.23.0）
    // v1.23.20：日历下方那条「点任意一天」的提示是否已经出现过。
    // 记布尔而不是记次数：它只说一件事，说过一次就够了；用户点掉或标了任意一天都算说过。
    public static final String KEY_CAL_HINT_SEEN = "cal_hint_seen";
    // v1.23.23：已经为「通知权限」主动弹过一次系统框。
    // 系统这个框在 Android 13+ 每装一次只给有限几次机会，问过就该收手——
    // 更关键的是别让「拒绝过」的人每次保存闹钟都被拦一次。
    public static final String KEY_NOTIFY_ASKED = "notify_asked";
    // v1.23.24：建完第一条闹钟那张「还差两件」卡是否弹过。
    // 和 KEY_NOTIFY_ASKED 分开记：那个记的是「系统框问过没有」，这张卡讲的是自启动和
    // 班表，两件事的答案互不推算。卡只弹一次，弹过即记。
    public static final String KEY_CATCHUP_SHOWN = "catchup_shown";
    // v1.23.24：从卡上「自启动」那行进引导页了，回来还没开通知就补一个系统框。
    // 只在这一条链路上置位：从卡进「我的班表」、或用户直接点「知道了」，都不该在
    // 某次无关的 onResume 里突然冒出一个权限框。
    public static final String KEY_CATCHUP_PENDING = "catchup_pending";
    // v1.23.25：第 3 页那张权限清单，用户到底翻到过没有。
    // 不能拿 KEY_ONBOARD_DONE 代替：点「稍后设置」和按返回键都会写它（为了让引导页
    // 不再自动弹），于是「引导关掉了」和「权限清单看过了」变成同一个答案，
    // 补课卡就只能对按返回的人显示那一行——真正点「稍后设置」的人反而看不到。
    // 只在第 3 页真的显示出来时写，哪怕用户什么都没开、直接翻走。
    public static final String KEY_PERM_SEEN = "perm_seen";
    // v1.23.31：上一次全量重排没成功，系统里可能一个实例都不剩。
    // 标记跨进程持久化，等下一次开机 / 响铃 / 用户打开 App 时补排。
    public static final String KEY_RESCHEDULE_PENDING = "reschedule_pending";
    public static final String KEY_LEGACY_ALARMS_CLEANED = "legacy_alarms_cleaned"; // 旧 requestCode 残留是否已清理（v0.23.0）
    public static final String KEY_LEGACY_SCHEME_CLEANED = "legacy_scheme_cleaned"; // 旧 URI scheme 残留是否已清理（v0.87.2）
    // v0.87.5：被「这次不响」跳过的实例（"alarmId:yyyy-MM-dd"）。重排只认列表开关，
    // 不记这一笔的话，下一次响铃触发的全量重排会把刚取消的实例原样排回去——
    // 真机实测：13:13 点「这次不响」，13:40 午休闹钟一响，13:54 复活。
    public static final String KEY_SKIP_ONCE = "skip_once";
    // v0.87.6：闹钟 id 的持久计数器。以前 nextAlarmId 取「现有最大值 + 1」，
    // 删光闹钟后必然回到 1，新闹钟会撞上 skip_once 里残留的 "1:某天"，
    // 当天莫名其妙不响。改成只增不减，id 永不复用。
    public static final String KEY_ALARM_ID_SEQ = "alarm_id_seq";
    // v0.89.0：检查更新的节律与「已知有新版本」缓存。
    // 已知版本要落盘：静默检查查到新版时不弹任何东西，只把结果记下来，
    // 等用户下次打开「关于」页再由那一行自己说不出来——否则静默检查等于白跑。
    public static final String KEY_UPDATE_CHECKED_AT = "update_checked_at";
    public static final String KEY_UPDATE_LAST_FAILED = "update_last_failed";
    public static final String KEY_UPDATE_KNOWN_CODE = "update_known_code";
    public static final String KEY_UPDATE_KNOWN_NAME = "update_known_name";

    /**
     * 主页提示条被关掉的那一版（v1.0.0）。
     *
     * <p>为什么按 code 记而不是记个布尔：新版本出现时 code 会变大，提示自然重新出现；
     * 用布尔开关就得在每次查到新版时手动复位，漏一处就再也不会提示第二次。
     */
    public static final String KEY_UPDATE_DISMISSED_CODE = "update_dismissed_code";

    /**
     * 已经交给 vendor 关机闹钟（RTC）的那个时刻（v1.26.0）。
     *
     * <p>必须记下来：vendor 的 CANCEL 广播只在 {@code time} 与它自己存的时刻**相等**时才生效，
     * 不记就撤不掉——闹钟删了，RTC 里那条还会在夜里把手机叫起来。
     */
    public static final String KEY_POWER_OFF_ARMED = "power_off_armed";

    /**
     * 已经确认过的最后一份崩溃日志文件名（v1.0.1）。
     *
     * <p>为什么按文件名记而不是记布尔：崩溃文件是带秒级时间戳的，新崩溃的名字一定更大。
     * 存布尔就得在每次崩溃后手动复位，而崩溃的那一刻正是代码最不可靠的时刻（写文件本身
     * 都可能失败），少一处复位就再也不提示了。
     */
    public static final String KEY_CRASH_SEEN = "crash_seen";
    public static final String KEY_BEDTIME_MINUTES = "bedtime_minutes";   // 睡前提醒时刻（当日分钟数），-1 = 关闭（v0.24.0）
    public static final String KEY_BEDTIME_WORKDAY_ONLY = "bedtime_workday_only"; // 睡前提醒只在明天要上班时发（v0.24.0）
    public static final String KEY_LUNAR_FESTIVALS = "lunar_festivals";    // 日历显示农历节日（v0.24.0）
    public static final String KEY_CHRISTIAN_FESTIVALS = "christian_festivals"; // 日历显示基督教节日（v0.26.0）
    static final String KEY_SNOOZE_COUNT_PREFIX = "snooze_count_";   // + "{alarmId}_{date}"

    // 锁屏显示自测（v0.55.3）：这一项没有 API 可查，只能「试一下」。
    // 存结果而不是存布尔，是因为「还没测过」和「测了没通过」要分开显示——
    // 都写成 false 的话，第一次打开引导页就会说「没通过」，像在指责用户
    static final String KEY_LOCK_PROBE_RESULT = "lock_probe_result";
    static final String KEY_LOCK_PROBE_AT = "lock_probe_at";

    // 按键作用取值（v0.14.0）
    public static final int KEY_ACTION_NONE = 0;
    public static final int KEY_ACTION_SNOOZE = 1;
    public static final int KEY_ACTION_STOP = 2;

    /** 稍后提醒次数上限的可选值：-1 表示不限次数（v0.15.0）。 */
    public static final int SNOOZE_UNLIMITED = -1;

    private Prefs() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    static SharedPreferences deviceSp(Context c) {
        return c.getApplicationContext().getSharedPreferences(DEVICE_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isWeekBig(Context c) { return PrefsSchedule.isWeekBig(c); }

    public static LocalDate getAnchor(Context c) { return PrefsSchedule.getAnchor(c); }

    public static void setAnchor(Context c, LocalDate anchor) { PrefsSchedule.setAnchor(c, anchor); }

    public static WeekSchedule.Mode getWeekMode(Context c) { return PrefsSchedule.getWeekMode(c); }

    public static void setWeekMode(Context c, WeekSchedule.Mode mode) { PrefsSchedule.setWeekMode(c, mode); }

    public static WeekSchedule.Rule getRule(Context c) { return PrefsSchedule.getRule(c); }

    // ================= 自定义 / 轮班（v1.1.0）=================

    /** 入口：0 = 自定义（固定 7 天，勾星期），1 = 轮班（N 天循环）。只影响界面文案与默认值。 */
    public static final int CYCLE_KIND_WEEK = 0;
    public static final int CYCLE_KIND_ROTATION = 1;

    public static final String KEY_CYCLE_LEN = "cycle_len";
    public static final String KEY_CYCLE_MASK = "cycle_mask";
    public static final String KEY_CYCLE_START = "cycle_start";
    public static final String KEY_CYCLE_TIMES = "cycle_times";
    public static final String KEY_CYCLE_HOLIDAY = "cycle_holiday";
    public static final String KEY_CYCLE_KIND = "cycle_kind";

    public static int getCycleKind(Context c) { return PrefsSchedule.getCycleKind(c); }

    public static void setCycleKind(Context c, int kind) { PrefsSchedule.setCycleKind(c, kind); }

    public static int getCycleLen(Context c) { return PrefsSchedule.getCycleLen(c); }

    public static void setCycleLen(Context c, int len) { PrefsSchedule.setCycleLen(c, len); }

    public static long getCycleMask(Context c) { return PrefsSchedule.getCycleMask(c); }

    public static void setCycleMask(Context c, long mask) { PrefsSchedule.setCycleMask(c, mask); }

    public static LocalDate getCycleStart(Context c) { return PrefsSchedule.getCycleStart(c); }

    public static void setCycleStart(Context c, LocalDate start) { PrefsSchedule.setCycleStart(c, start); }

    public static int[] getCycleTimes(Context c) { return PrefsSchedule.getCycleTimes(c); }

    public static void setCycleTimes(Context c, int[] times) { PrefsSchedule.setCycleTimes(c, times); }

    // ================= 班次（v1.8.0）=================

    public static final String KEY_SHIFT_DEFS = "shift_defs";
    public static final String KEY_SHIFT_CYCLE = "shift_cycle";

    public static List<Shift> getShifts(Context c) { return PrefsSchedule.getShifts(c); }

    public static void setShifts(Context c, List<Shift> shifts) { PrefsSchedule.setShifts(c, shifts); }

    public static int nextShiftId(Context c) { return PrefsSchedule.nextShiftId(c); }

    public static int[] getShiftCycle(Context c) { return PrefsSchedule.getShiftCycle(c); }

    public static void setShiftCycle(Context c, int[] cycle) { PrefsSchedule.setShiftCycle(c, cycle); }

    public static boolean hasShifts(Context c) { return PrefsSchedule.hasShifts(c); }

    // ================= 轮班表备份（v1.11.3）=================

    public static final String KEY_ROTATION_BACKUP = "rotation_backup";

    /**
     * 上一次排好的轮班表（「上 12 休 2」那张）。
     *
     * <p><b>为什么要有这份备份</b>：切回按周时必须把 {@code shift_cycle} 清掉——
     * 留着的话，一张 7 天的轮班表碰上同样 7 天的自定义班表长度正好相等，
     * {@code getShiftCycle} 会把它读出来，按周态又按班次算时刻了（v1.8.1 那个坑）。
     * 但清掉之后用户辛苦排的表就没了，切回来只能从「4 天、铺满第一个班次」重排。
     *
     * <p>所以切成两份：生效的那份照旧清，另存一份在这里只做默认值。它不参与
     * 任何计算——日历、闹钟、小组件都不读它，只在 {@code ShiftCycleSheet} 打开时
     * 当初始值用。这也是 v1.11.2「数据不删、残影不生效」的同一条原则。
     */
    public static final class Rotation {
        public final int len;
        public final LocalDate start;
        public final int[] cycle;
        /** 轮班时的「跟随法定节假日」；旧备份没有这一位时为 null（按旧行为默认 false）。 */
        public final Boolean holiday;

        Rotation(int len, LocalDate start, int[] cycle, Boolean holiday) {
            this.len = len;
            this.start = start;
            this.cycle = cycle;
            this.holiday = holiday;
        }
    }

    public static void saveRotationBackup(Context c, LocalDate start, int[] cycle, boolean holiday) { PrefsSchedule.saveRotationBackup(c, start, cycle, holiday); }

    public static Rotation getRotationBackup(Context c) { return PrefsSchedule.getRotationBackup(c); }

    public static boolean isCycleHoliday(Context c) { return PrefsSchedule.isCycleHoliday(c); }

    public static void setCycleHoliday(Context c, boolean follow) { PrefsSchedule.setCycleHoliday(c, follow); }

    // ================= 一周开始日（v0.28.0）=================

    public static final int WEEK_START_MONDAY = 0;
    public static final int WEEK_START_SUNDAY = 1;

    public static int getWeekStart(Context c) { return PrefsSchedule.getWeekStart(c); }

    public static void setWeekStart(Context c, int weekStart) { PrefsSchedule.setWeekStart(c, weekStart); }

    public static boolean isSundayFirst(Context c) { return PrefsSchedule.isSundayFirst(c); }

    // ================= 二十四节气（v0.70.0）=================

    /**
     * 节气开关，与「农历节日」分开。
     *
     * <p>不并进农历开关：农历那个管的是「重阳」「寒衣」这类传统节日名，
     * 节气（霜降、惊蛰）是另一类信息——有人只想要节气、不想要传统节日名。
     *
     * <p>默认打开：节气是日历常识，且只在当天那一格显示两个字，不占地方。
     */
    public static final String KEY_SOLAR_TERMS = "solar_terms";

    public static boolean isSolarTerms(Context c) { return PrefsBedtime.isSolarTerms(c); }

    public static void setSolarTerms(Context c, boolean on) { PrefsBedtime.setSolarTerms(c, on); }
    // ================= 多闹钟（v0.11.0 起）=================

    public static List<Alarm> getAlarms(Context c) { return PrefsAlarms.getAlarms(c); }

    public static boolean settleExpiredOnce(Context c) { return PrefsAlarms.settleExpiredOnce(c); }

    public static List<Alarm> getAlarmsSettled(Context c) { return PrefsAlarms.getAlarmsSettled(c); }

    public static void setAlarms(Context c, List<Alarm> alarms) { PrefsAlarms.setAlarms(c, alarms); }

    public static int nextAlarmId(Context c) { return PrefsAlarms.nextAlarmId(c); }

    public static boolean isSmallRestSat(Context c) { return PrefsSchedule.isSmallRestSat(c); }

    public static void setSmallRestSat(Context c, boolean v) { PrefsSchedule.setSmallRestSat(c, v); }

    public static int getHorizonDays(Context c) { return PrefsAlarms.getHorizonDays(c); }

    public static void setHorizonDays(Context c, int days) { PrefsAlarms.setHorizonDays(c, days); }

    public static Set<String> getScheduledDates(Context c) { return PrefsAlarms.getScheduledDates(c); }

    public static void setScheduledDates(Context c, Set<String> dates) { PrefsAlarms.setScheduledDates(c, dates); }

    public static Set<String> getSkipOnce(Context c) { return PrefsAlarms.getSkipOnce(c); }

    public static void addSkipOnce(Context c, int alarmId, LocalDate d) { PrefsAlarms.addSkipOnce(c, alarmId, d); }

    public static void pruneSkipOnce(Context c, LocalDate today) { PrefsAlarms.pruneSkipOnce(c, today); }

    public static boolean isSkippedOn(Context c, int alarmId, LocalDate d) { return PrefsAlarms.isSkippedOn(c, alarmId, d); }

    public static void removeSkipOnce(Context c, int alarmId, LocalDate d) { PrefsAlarms.removeSkipOnce(c, alarmId, d); }

    public static void clearSkipOnce(Context c, int alarmId) { PrefsAlarms.clearSkipOnce(c, alarmId); }

    public static boolean isPopupGuided(Context c) { return PrefsMisc.isPopupGuided(c); }

    public static void setPopupGuided(Context c, boolean v) { PrefsMisc.setPopupGuided(c, v); }

    public static int getLastRunVersion(Context c) { return PrefsMisc.getLastRunVersion(c); }

    public static void setLastRunVersion(Context c, int v) { PrefsMisc.setLastRunVersion(c, v); }
    // ================= 个人请假 / 加班（v0.12.0 起，v1.11.0 合并成一张表）=================

    public static Map<LocalDate, Integer> getDayPlan(Context c) { return PrefsDayPlan.getDayPlan(c); }

    public static void setDayPlan(Context c, Map<LocalDate, Integer> plan) { PrefsDayPlan.setDayPlan(c, plan); }

    public static Integer getDayShift(Context c, LocalDate d) { return PrefsDayPlan.getDayShift(c, d); }

    public static void setDayShift(Context c, LocalDate d, int value) { PrefsDayPlan.setDayShift(c, d, value); }

    public static void clearDayShift(Context c, LocalDate d) { PrefsDayPlan.clearDayShift(c, d); }

    public static Set<LocalDate> getVacationDates(Context c) { return PrefsDayPlan.getVacationDates(c); }

    public static void setVacationDates(Context c, Set<LocalDate> dates) { PrefsDayPlan.setVacationDates(c, dates); }

    public static boolean isVacation(Context c, LocalDate d) { return PrefsDayPlan.isVacation(c, d); }

    public static void addVacation(Context c, LocalDate d) { PrefsDayPlan.addVacation(c, d); }

    public static void removeVacation(Context c, LocalDate d) { PrefsDayPlan.removeVacation(c, d); }
    // ================= 个人加班（v0.13.0 起）=================

    public static Set<LocalDate> getOvertimeDates(Context c) { return PrefsDayPlan.getOvertimeDates(c); }

    public static void setOvertimeDates(Context c, Set<LocalDate> dates) { PrefsDayPlan.setOvertimeDates(c, dates); }

    public static boolean isOvertime(Context c, LocalDate d) { return PrefsDayPlan.isOvertime(c, d); }

    public static void addOvertime(Context c, LocalDate d) { PrefsDayPlan.addOvertime(c, d); }

    public static void removeOvertime(Context c, LocalDate d) { PrefsDayPlan.removeOvertime(c, d); }
    // ================= 响铃设置（v0.14.0 起）=================

    public static int getVolKeyAction(Context c) { return PrefsRing.getVolKeyAction(c); }

    public static void setVolKeyAction(Context c, int action) { PrefsRing.setVolKeyAction(c, action); }

    public static int getPowerKeyAction(Context c) { return PrefsRing.getPowerKeyAction(c); }

    public static void setPowerKeyAction(Context c, int action) { PrefsRing.setPowerKeyAction(c, action); }

    public static boolean isFadeIn(Context c) { return PrefsRing.isFadeIn(c); }

    public static void setFadeIn(Context c, boolean v) { PrefsRing.setFadeIn(c, v); }

    public static boolean isVibrate(Context c) { return PrefsRing.isVibrate(c); }

    public static void setVibrate(Context c, boolean v) { PrefsRing.setVibrate(c, v); }

    public static void setGuideSeen(Context c, boolean v) { PrefsMisc.setGuideSeen(c, v); }

    public static boolean isLegacyAlarmsCleaned(Context c) { return PrefsMisc.isLegacyAlarmsCleaned(c); }

    public static void setLegacyAlarmsCleaned(Context c, boolean v) { PrefsMisc.setLegacyAlarmsCleaned(c, v); }

    public static boolean isLegacySchemeCleaned(Context c) { return PrefsMisc.isLegacySchemeCleaned(c); }

    public static void setLegacySchemeCleaned(Context c, boolean v) { PrefsMisc.setLegacySchemeCleaned(c, v); }

    public static boolean isOnboardDone(Context c) { return PrefsMisc.isOnboardDone(c); }

    public static void setOnboardDone(Context c, boolean v) { PrefsMisc.setOnboardDone(c, v); }

    public static boolean isCalHintSeen(Context c) { return PrefsMisc.isCalHintSeen(c); }

    public static void setCalHintSeen(Context c, boolean v) { PrefsMisc.setCalHintSeen(c, v); }

    public static boolean isNotifyAsked(Context c) { return PrefsMisc.isNotifyAsked(c); }

    public static void setNotifyAsked(Context c, boolean v) { PrefsMisc.setNotifyAsked(c, v); }

    public static boolean isCatchUpShown(Context c) { return PrefsMisc.isCatchUpShown(c); }

    public static void setCatchUpShown(Context c, boolean v) { PrefsMisc.setCatchUpShown(c, v); }

    public static boolean isCatchUpPending(Context c) { return PrefsMisc.isCatchUpPending(c); }

    public static void setCatchUpPending(Context c, boolean v) { PrefsMisc.setCatchUpPending(c, v); }

    public static boolean isReschedulePending(Context c) { return PrefsMisc.isReschedulePending(c); }

    public static void setReschedulePending(Context c, boolean v) { PrefsMisc.setReschedulePending(c, v); }

    public static boolean isPermSeen(Context c) { return PrefsMisc.isPermSeen(c); }

    public static void setPermSeen(Context c, boolean v) { PrefsMisc.setPermSeen(c, v); }

    public static boolean hasWeekModeChosen(Context c) { return PrefsMisc.hasWeekModeChosen(c); }

    /**
     * 引导页停在哪一页（v1.0.3）。
     *
     * <p>GuideActivity 是叠在 MainActivity 之上的第二层，只有点「开始使用 / 稍后设置」才写
     * {@link #KEY_ONBOARD_DONE}。所以中途退出的人，任务栈里留着
     * {@code MainActivity → GuideActivity}；此时从通知或桌面图标再进来，系统会重建根
     * Activity、把上面这层销毁重开，页码只存在成员变量里就必然回到第 1 页——
     * 用户填过的周休制度看着像白填了。页码落盘，重开时接着上次那页。
     */
    public static final String KEY_GUIDE_PAGE = "guide_page";

    public static int getGuidePage(Context c) { return PrefsMisc.getGuidePage(c); }

    public static void setGuidePage(Context c, int page) { PrefsMisc.setGuidePage(c, page); }

    // ================= 睡前提醒与农历（v0.24.0）=================

    /**
     * 睡前提醒时刻：当天 0 点起的分钟数（如 22:00 = 1320）。
     * {@link #BEDTIME_OFF} 表示关闭；默认关闭——这是个「锦上添花」的功能，
     * 不该在用户没同意时先发通知。
     */
    public static final int BEDTIME_OFF = -1;

    public static int getBedtimeMinutes(Context c) { return PrefsBedtime.getBedtimeMinutes(c); }

    public static void setBedtimeMinutes(Context c, int minutesOfDay) { PrefsBedtime.setBedtimeMinutes(c, minutesOfDay); }

    /** 通知栏那条睡前提醒是哪天发的（ISO 日期，v0.58.8）。没发过为 null。 */
    public static final String KEY_BEDTIME_NOTICE_DAY = "bedtime_notice_day";

    /**
     * 睡前提醒通知上「明天/今天请假」按钮的一次性令牌（2026-12-31）。
     *
     * <p>每次发/重发通知都换一个新值，点按钮时带回来比对；用一次即清空。
     * 属于运行时状态，不进配置备份。
     */
    public static final String KEY_BEDTIME_SKIP_TOKEN = "bedtime_skip_token";

    public static String getBedtimeNoticeDay(Context c) { return PrefsBedtime.getBedtimeNoticeDay(c); }

    public static void setBedtimeNoticeDay(Context c, String isoDay) { PrefsBedtime.setBedtimeNoticeDay(c, isoDay); }

    public static String getBedtimeSkipToken(Context c) { return PrefsBedtime.getBedtimeSkipToken(c); }

    public static void setBedtimeSkipToken(Context c, String token) { PrefsBedtime.setBedtimeSkipToken(c, token); }

    /**
     * 上次开着时的睡前时刻（v0.60.0）。
     *
     * <p>关闭时 {@code KEY_BEDTIME_MINUTES} 存的是 -1，原值就丢了；下次打开要回到原时刻，
     * 不是重置成 22:00。没记过就按 22:00——本就这个功能的默认值。
     *
     * <p>2026-11-16 清死代码时发现：v1.71.8 改「值 + 箭头」交互把唯一读者删了，
     * 只剩一次空写，于是「关掉再打开回到原时刻」静默失效（关着进来点「其他时间」，
     * 滚轮固定回 22:00）。2026-11-17 按用户要求恢复成真读真写。
     */
    public static final String KEY_BEDTIME_LAST = "bedtime_last_minutes";

    public static int getBedtimeLast(Context c) { return PrefsBedtime.getBedtimeLast(c); }

    public static void setBedtimeLast(Context c, int minutesOfDay) { PrefsBedtime.setBedtimeLast(c, minutesOfDay); }

    public static boolean isBedtimeWorkdayOnly(Context c) { return PrefsBedtime.isBedtimeWorkdayOnly(c); }

    public static void setBedtimeWorkdayOnly(Context c, boolean v) { PrefsBedtime.setBedtimeWorkdayOnly(c, v); }

    public static boolean isLunarFestivals(Context c) { return PrefsBedtime.isLunarFestivals(c); }

    public static void setLunarFestivals(Context c, boolean v) { PrefsBedtime.setLunarFestivals(c, v); }

    public static boolean isChristianFestivals(Context c) { return PrefsBedtime.isChristianFestivals(c); }

    public static void setChristianFestivals(Context c, boolean v) { PrefsBedtime.setChristianFestivals(c, v); }

    /** 供 ConfigBackup 直接读写底层 SharedPreferences（导入需要一次性原子写入）。 */
    static SharedPreferences raw(Context c) {
        return sp(c);
    }

    /**
     * 响铃多少分钟后自动停止（防扰民 / 省电）。0 = 不限，一直响到手动停止。
     *
     * <p>v0.39.1 起默认 10 分钟：没人管的时候不该一直响——
     * 尤其响铃页改成滑动停止后，睡过头或滑不动时「一直响」没有下限。
     * 想要一直响的人去设置里改回「不限」，一行的事。
     */
    public static final int RING_MINUTES_DEFAULT = 10;

    public static int getRingMinutes(Context c) { return PrefsRing.getRingMinutes(c); }

    public static void setRingMinutes(Context c, int minutes) { PrefsRing.setRingMinutes(c, minutes); }

    public static Uri getRingtoneUri(Context c) { return PrefsRing.getRingtoneUri(c); }

    public static void setRingtoneUri(Context c, Uri uri) { PrefsRing.setRingtoneUri(c, uri); }
    // ================= 稍后提醒与提前通知（v0.15.0 起）=================

    public static int getSnoozeMinutes(Context c) { return PrefsRing.getSnoozeMinutes(c); }

    public static void setSnoozeMinutes(Context c, int minutes) { PrefsRing.setSnoozeMinutes(c, minutes); }

    /**
     * 每次响铃最多「稍后提醒」几次：默认 3；{@link #SNOOZE_UNLIMITED} = 不限次数。
     *
     * <p>v0.39.1 从 1 次放宽到 3 次：只给一次的话，按掉之后想再眯五分钟就没机会了，
     * 人得彻底清醒才能决定「今天要不要再睡」——而这恰恰是刚响铃时最做不到的事。
     * 5 分钟 × 3 次 = 最多多睡 15 分钟，仍在多数人的可控范围内。
     */
    public static final int SNOOZE_TIMES_DEFAULT = 3;

    public static int getSnoozeTimes(Context c) { return PrefsRing.getSnoozeTimes(c); }

    public static void setSnoozeTimes(Context c, int times) { PrefsRing.setSnoozeTimes(c, times); }

    /**
     * 响铃前提前多少分钟推送通知栏提醒：0 = 关闭。默认提前 1 小时（v0.39.1）。
     *
     * <p>以前默认关着，理由是「不该在用户没同意时先发通知」。但对闹钟来说，
     * 提前一小时知道「还有一小时就要响了」是有用的信息——够决定要不要今晚早点睡，
     * 也够在响之前把这个闹钟关掉。而且它带「关闭这次响铃」，不像纯提醒那么多余。
     * 真不想要的人去设置里选「关闭」，同样一行的事。
     */
    public static final int PRE_NOTICE_DEFAULT = 60;

    public static int getPreNoticeMinutes(Context c) { return PrefsRing.getPreNoticeMinutes(c); }

    public static int getPreNoticeLastMinutes(Context c) { return PrefsRing.getPreNoticeLastMinutes(c); }

    public static void setPreNoticeMinutes(Context c, int minutes) { PrefsRing.setPreNoticeMinutes(c, minutes); }

    public static int getSnoozeCount(Context c, int alarmId, LocalDate d) { return PrefsRing.getSnoozeCount(c, alarmId, d); }

    public static void incrementSnoozeCount(Context c, int alarmId, LocalDate d) { PrefsRing.incrementSnoozeCount(c, alarmId, d); }

    public static void clearSnoozeCount(Context c, int alarmId, LocalDate d) { PrefsRing.clearSnoozeCount(c, alarmId, d); }

    public static void pruneSnoozeCounts(Context c) { PrefsRing.pruneSnoozeCounts(c); }

    // ================= 锁屏显示自测（v0.55.3）=================

    /** 自测结果：还没测过。 */
    public static final int LOCK_PROBE_NONE = 0;
    /** 自测结果：通过——锁屏状态下测试页成功显示在锁屏之上。 */
    public static final int LOCK_PROBE_PASS = 1;
    /** 自测结果：没通过——测试页起来了，但当时屏幕没锁。 */
    public static final int LOCK_PROBE_UNLOCKED = 2;

    public static int getLockProbeResult(Context c) { return PrefsRing.getLockProbeResult(c); }

    public static long getLockProbeAt(Context c) { return PrefsRing.getLockProbeAt(c); }

    public static void setLockProbe(Context c, int result, long at) { PrefsRing.setLockProbe(c, result, at); }
    // ================= 关机闹钟（v1.26.0）=================

    public static long getPowerOffArmed(Context c) { return PrefsMisc.getPowerOffArmed(c); }

    public static void setPowerOffArmed(Context c, long millis) { PrefsMisc.setPowerOffArmed(c, millis); }

    /**
     * 关机闹钟的总开关（v1.27.0）。
     *
     * <p>为什么需要单独一个键：v1.26.0 只能申请权限、开了关不掉——用户想关只能去系统设置
     * 撤权限，而撤了权限连「撤掉已交出去的那条」都做不到。有了这个键，关掉时先 CANCEL；
     * 时刻保留在设备文件里，后续每次重排再撤一次（广播是 fire-and-forget，可能丢）。
     */
    public static final String KEY_POWER_OFF_ENABLED = "power_off_enabled";

    public static boolean powerOffEnabled(Context c) { return PrefsMisc.powerOffEnabled(c); }

    public static boolean hasPowerOffEnabled(Context c) { return PrefsMisc.hasPowerOffEnabled(c); }

    public static void setPowerOffEnabled(Context c, boolean on) { PrefsMisc.setPowerOffEnabled(c, on); }
    // ================= 检查更新（v0.89.0）=================

    public static long updateCheckedAt(Context c) { return PrefsMisc.updateCheckedAt(c); }

    public static boolean updateLastFailed(Context c) { return PrefsMisc.updateLastFailed(c); }

    public static void setUpdateChecked(Context c, long at, boolean failed) { PrefsMisc.setUpdateChecked(c, at, failed); }

    public static void setKnownUpdate(Context c, int code, String name) { PrefsMisc.setKnownUpdate(c, code, name); }

    public static int knownUpdateCode(Context c) { return PrefsMisc.knownUpdateCode(c); }

    public static String knownUpdateName(Context c) { return PrefsMisc.knownUpdateName(c); }

    public static void clearKnownUpdate(Context c) { PrefsMisc.clearKnownUpdate(c); }

    public static int updateDismissedCode(Context c) { return PrefsMisc.updateDismissedCode(c); }

    public static void setUpdateDismissed(Context c, int code) { PrefsMisc.setUpdateDismissed(c, code); }

    public static String crashSeen(Context c) { return PrefsMisc.crashSeen(c); }

    public static void setCrashSeen(Context c, String name) { PrefsMisc.setCrashSeen(c, name); }
}
