package io.github.iosephuschen.weekdayalarm;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.time.LocalDate;
import java.util.HashSet;

/** 响铃（按键、渐响、震动、铃声、稍后提醒、提前提醒、锁屏自测）。设置持久化的分块实现；对外入口见 Prefs。 */
final class PrefsRing {

    private PrefsRing() {
    }

    private static SharedPreferences sp(Context c) {
        return Prefs.raw(c);
    }



    // v0.91.0：App 不再持有自己的音量。
    //
    // 原来这里的 MIN_VOLUME / getVolume / setVolume 是一层乘数，最终响度等于
    // 「它 × 系统 STREAM_ALARM 档位」。系统那一档被调到最低时（多数机器是 1 档，
    // 界面显示 10%~14%，调不到 0），10% × 80% = 8%，响铃几乎听不见——而设置页
    // 还理直气壮写着「80%」。用户没法从这个数字推断任何事。
    //
    // 现在音量条直接读写系统那一档，见 {@link AlarmVolume}。
    // 旧键 alarm_volume 不再读取：它存的是乘数，换算不成系统档位，
    // 硬迁移只会把用户机器的音量改得更莫名其妙。

    /** 音量键在响铃时的作用：0 无 / 1 稍后提醒 / 2 关闭闹钟。默认稍后提醒。 */
    public static int getVolKeyAction(Context c) {
        return sp(c).getInt(Prefs.KEY_VOLKEY_ACTION, Prefs.KEY_ACTION_SNOOZE);
    }

    public static void setVolKeyAction(Context c, int action) {
        sp(c).edit().putInt(Prefs.KEY_VOLKEY_ACTION, action).apply();
    }

    /** 电源键在响铃时的作用：同上。默认无（电源键多被系统接管，见设置里说明）。 */
    public static int getPowerKeyAction(Context c) {
        return sp(c).getInt(Prefs.KEY_POWERKEY_ACTION, Prefs.KEY_ACTION_NONE);
    }

    public static void setPowerKeyAction(Context c, int action) {
        sp(c).edit().putInt(Prefs.KEY_POWERKEY_ACTION, action).apply();
    }

    /**
     * 铃声渐响：约 30 秒从极轻升到设定音量。默认关。
     *
     * <p>「逐步变响」按分贝算而不是按振幅（v0.91.2）：曲线形状见
     * {@code AlarmService.fadeGain}，来自 AOSP DeskClock 的 -40dB→0dB。
     */
    public static boolean isFadeIn(Context c) {
        return sp(c).getBoolean(Prefs.KEY_FADE_IN, false);
    }

    public static void setFadeIn(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_FADE_IN, v).apply();
    }

    /** 响铃时是否震动（配合音量 0 可实现「静音仅震动」或完全安静）。默认开。 */
    public static boolean isVibrate(Context c) {
        return sp(c).getBoolean(Prefs.KEY_VIBRATE, true);
    }

    public static void setVibrate(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_VIBRATE, v).apply();
    }

    public static int getRingMinutes(Context c) {
        return Math.max(0, sp(c).getInt(Prefs.KEY_RING_MINUTES, Prefs.RING_MINUTES_DEFAULT));
    }

    public static void setRingMinutes(Context c, int minutes) {
        sp(c).edit().putInt(Prefs.KEY_RING_MINUTES, Math.max(0, Math.min(60, minutes))).apply();
    }

    /** 自定义铃声 Uri（content://...）；null 表示使用系统默认闹钟铃。 */
    public static Uri getRingtoneUri(Context c) {
        String s = sp(c).getString(Prefs.KEY_RINGTONE_URI, null);
        return s == null ? null : Uri.parse(s);
    }

    public static void setRingtoneUri(Context c, Uri uri) {
        sp(c).edit().putString(Prefs.KEY_RINGTONE_URI, uri == null ? null : uri.toString()).apply();
    }


    /** 稍后提醒间隔（分钟）：默认 5，可选 3 / 5 / 10 / 15 / 30。 */
    public static int getSnoozeMinutes(Context c) {
        int m = sp(c).getInt(Prefs.KEY_SNOOZE_MINUTES, 5);
        return m < 1 ? 1 : m;
    }

    public static void setSnoozeMinutes(Context c, int minutes) {
        sp(c).edit().putInt(Prefs.KEY_SNOOZE_MINUTES, Math.max(1, Math.min(60, minutes))).apply();
    }

    public static int getSnoozeTimes(Context c) {
        return sp(c).getInt(Prefs.KEY_SNOOZE_TIMES, Prefs.SNOOZE_TIMES_DEFAULT);
    }

    public static void setSnoozeTimes(Context c, int times) {
        if (times < 0) times = Prefs.SNOOZE_UNLIMITED;
        sp(c).edit().putInt(Prefs.KEY_SNOOZE_TIMES, times).apply();
    }

    public static int getPreNoticeMinutes(Context c) {
        return sp(c).getInt(Prefs.KEY_PRE_NOTICE_MINUTES, Prefs.PRE_NOTICE_DEFAULT);
    }

    /**
     * 上次选过的非零提前量，用于「关掉再打开」时恢复。从没设过则给默认值。
     *
     * <p>v0.79.0 起设置页那行的开关已去掉（改成「值 + 箭头」进对话框），
     * App 内暂时没有调用方；键和写入逻辑保留，因为 {@link #setPreNoticeMinutes}
     * 仍在顺带维护它，删了会让老备份里这个键变成孤儿。
     */
    public static int getPreNoticeLastMinutes(Context c) {
        return sp(c).getInt(Prefs.KEY_PRE_NOTICE_LAST, Prefs.PRE_NOTICE_DEFAULT);
    }

    public static void setPreNoticeMinutes(Context c, int minutes) {
        int v = Math.max(0, Math.min(60, minutes));
        SharedPreferences.Editor e = sp(c).edit().putInt(Prefs.KEY_PRE_NOTICE_MINUTES, v);
        // 只在选了非零值时更新「上次的值」：关掉（0）不该把记忆清成 0
        if (v > 0) e.putInt(Prefs.KEY_PRE_NOTICE_LAST, v);
        e.apply();
    }

    /** 某闹钟在某日已经「稍后提醒」了几次。 */
    public static int getSnoozeCount(Context c, int alarmId, LocalDate d) {
        return sp(c).getInt(Prefs.KEY_SNOOZE_COUNT_PREFIX + alarmId + "_" + d, 0);
    }

    /** 递减可用次数：记录一次新的稍后提醒。 */
    public static void incrementSnoozeCount(Context c, int alarmId, LocalDate d) {
        String key = Prefs.KEY_SNOOZE_COUNT_PREFIX + alarmId + "_" + d;
        sp(c).edit().putInt(key, sp(c).getInt(key, 0) + 1).apply();
    }

    /** 清掉指定日期的稍后提醒计数（取消该次响铃时用）。 */
    public static void clearSnoozeCount(Context c, int alarmId, LocalDate d) {
        sp(c).edit().remove(Prefs.KEY_SNOOZE_COUNT_PREFIX + alarmId + "_" + d).apply();
    }

    /**
     * 清理过期的稍后提醒计数（日期早于昨天的全部删除）。
     * 计数按「闹钟 id + 日期」存，不清理会随时间无限增长；
     * v1.23.38 D1：必须保留昨天——跨零点的小睡链（23:58 响、计数记昨天、00:03
     * 小睡触发即重排）如果这时被清掉，次数就归零，用户能无限续睡。
     */
    public static void pruneSnoozeCounts(Context c) {
        String cutoff = LocalDate.now().minusDays(1).toString();
        SharedPreferences.Editor ed = sp(c).edit();
        for (String key : new HashSet<>(sp(c).getAll().keySet())) {
            if (!key.startsWith(Prefs.KEY_SNOOZE_COUNT_PREFIX)) continue;
            int sep = key.lastIndexOf('_');
            if (sep < 0) continue;
            String date = key.substring(sep + 1);
            if (date.compareTo(cutoff) < 0) ed.remove(key);   // ISO 日期字符串比较即时间序
        }
        ed.apply();
    }

    public static int getLockProbeResult(Context c) {
        return sp(c).getInt(Prefs.KEY_LOCK_PROBE_RESULT, Prefs.LOCK_PROBE_NONE);
    }

    public static long getLockProbeAt(Context c) {
        return sp(c).getLong(Prefs.KEY_LOCK_PROBE_AT, 0L);
    }

    /** 记一次自测：{@code result} 用上面三个常量，{@code at} 是发起时刻。 */
    public static void setLockProbe(Context c, int result, long at) {
        sp(c).edit()
                .putInt(Prefs.KEY_LOCK_PROBE_RESULT, result)
                .putLong(Prefs.KEY_LOCK_PROBE_AT, at)
                .apply();
    }
}
