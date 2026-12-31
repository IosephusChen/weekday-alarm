package io.github.iosephuschen.weekdayalarm;

import android.content.Context;
import android.content.SharedPreferences;

/** 睡前提醒与日历节日开关（农历 / 基督教 / 节气）。设置持久化的分块实现；对外入口见 Prefs。 */
final class PrefsBedtime {

    private PrefsBedtime() {
    }

    private static SharedPreferences sp(Context c) {
        return Prefs.raw(c);
    }


    public static boolean isSolarTerms(Context c) {
        return sp(c).getBoolean(Prefs.KEY_SOLAR_TERMS, true);
    }

    public static void setSolarTerms(Context c, boolean on) {
        sp(c).edit().putBoolean(Prefs.KEY_SOLAR_TERMS, on).apply();
    }

    public static int getBedtimeMinutes(Context c) {
        int v = sp(c).getInt(Prefs.KEY_BEDTIME_MINUTES, Prefs.BEDTIME_OFF);
        // 兜底：旧版本 / 手改坏的值（如 5000）不能让 LocalTime.of 抛异常
        return (v < 0 || v >= 24 * 60) ? Prefs.BEDTIME_OFF : v;
    }

    public static void setBedtimeMinutes(Context c, int minutesOfDay) {
        int v = (minutesOfDay < 0 || minutesOfDay >= 24 * 60) ? Prefs.BEDTIME_OFF : minutesOfDay;
        sp(c).edit().putInt(Prefs.KEY_BEDTIME_MINUTES, v).apply();
    }

    public static String getBedtimeNoticeDay(Context c) {
        return sp(c).getString(Prefs.KEY_BEDTIME_NOTICE_DAY, null);
    }

    public static void setBedtimeNoticeDay(Context c, String isoDay) {
        sp(c).edit().putString(Prefs.KEY_BEDTIME_NOTICE_DAY, isoDay).apply();
    }

    /** 当前有效的睡前提醒「请假」令牌；没有则 null。 */
    public static String getBedtimeSkipToken(Context c) {
        return sp(c).getString(Prefs.KEY_BEDTIME_SKIP_TOKEN, null);
    }

    /** 写入或清空（传 null / 空串）睡前提醒「请假」令牌。 */
    public static void setBedtimeSkipToken(Context c, String token) {
        if (token == null || token.isEmpty()) {
            sp(c).edit().remove(Prefs.KEY_BEDTIME_SKIP_TOKEN).apply();
        } else {
            sp(c).edit().putString(Prefs.KEY_BEDTIME_SKIP_TOKEN, token).apply();
        }
    }

    public static int getBedtimeLast(Context c) {
        int v = sp(c).getInt(Prefs.KEY_BEDTIME_LAST, 22 * 60);
        // 兜底同 getBedtimeMinutes：手改坏的值不能让滚轮算出 25:00
        return (v < 0 || v >= 24 * 60) ? 22 * 60 : v;
    }

    public static void setBedtimeLast(Context c, int minutesOfDay) {
        if (minutesOfDay >= 0 && minutesOfDay < 24 * 60) {
            sp(c).edit().putInt(Prefs.KEY_BEDTIME_LAST, minutesOfDay).apply();
        }
    }

    /** 睡前提醒是否只在「明天要上班」时发送；默认 true（休息日不打扰）。 */
    public static boolean isBedtimeWorkdayOnly(Context c) {
        return sp(c).getBoolean(Prefs.KEY_BEDTIME_WORKDAY_ONLY, true);
    }

    public static void setBedtimeWorkdayOnly(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_BEDTIME_WORKDAY_ONLY, v).apply();
    }

    /** 日历格子是否用农历节日名替代「班/休/假/补」标签；默认开。 */
    public static boolean isLunarFestivals(Context c) {
        return sp(c).getBoolean(Prefs.KEY_LUNAR_FESTIVALS, true);
    }

    public static void setLunarFestivals(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_LUNAR_FESTIVALS, v).apply();
    }

    /** 日历格子是否显示基督教节日（含天主教共同遵守的节日）；默认关。 */
    public static boolean isChristianFestivals(Context c) {
        return sp(c).getBoolean(Prefs.KEY_CHRISTIAN_FESTIVALS, false);
    }

    public static void setChristianFestivals(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_CHRISTIAN_FESTIVALS, v).apply();
    }
}
