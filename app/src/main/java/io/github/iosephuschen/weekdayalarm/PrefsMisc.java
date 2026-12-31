package io.github.iosephuschen.weekdayalarm;

import android.content.Context;
import android.content.SharedPreferences;

/** 引导、权限提示、关机闹钟、检查更新、崩溃记录等杂项。设置持久化的分块实现；对外入口见 Prefs。 */
final class PrefsMisc {

    private PrefsMisc() {
    }

    private static SharedPreferences sp(Context c) {
        return Prefs.raw(c);
    }

    private static SharedPreferences deviceSp(Context c) {
        return Prefs.deviceSp(c);
    }


    /** 弹窗权限引导：用户点击「我已开启」后置 true，不再反复提示。 */
    public static boolean isPopupGuided(Context c) {
        return sp(c).getBoolean(Prefs.KEY_POPUP_GUIDED, false);
    }

    public static void setPopupGuided(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_POPUP_GUIDED, v).apply();
    }

    /** 上次成功运行的 versionCode；0 表示首次安装。升级后 MainActivity 会重排一次闹钟。 */
    public static int getLastRunVersion(Context c) {
        return sp(c).getInt(Prefs.KEY_LAST_RUN_VERSION, 0);
    }

    public static void setLastRunVersion(Context c, int v) {
        sp(c).edit().putInt(Prefs.KEY_LAST_RUN_VERSION, v).apply();
    }

    /**
     * 标记「使用说明」的展开状态（v0.22.1）。
     *
     * <p>v0.56.5：读取侧 {@code isGuideSeen()} 已删——v0.48.1 把使用说明收成一行入口、
     * 交给引导页之后，生产代码不再读这个标记。写入侧暂时保留，因为 13 个测试文件
     * 在初始化时仍调用它；等 v0.57.0 一并清理测试初始化，届时这个 key 可以整个删掉。
     */
    public static void setGuideSeen(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_GUIDE_SEEN, v).apply();
    }

    /**
     * 旧版 requestCode 残留是否已清理（v0.23.0）。
     * 只在升级后第一次重排时做一次兼容清理，之后每次重排不必再多做两轮 IPC 查询。
     */
    public static boolean isLegacyAlarmsCleaned(Context c) {
        return sp(c).getBoolean(Prefs.KEY_LEGACY_ALARMS_CLEANED, false);
    }

    public static void setLegacyAlarmsCleaned(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_LEGACY_ALARMS_CLEANED, v).apply();
    }

    /**
     * 旧 URI scheme 残留是否已清理（v0.87.2）。
     *
     * <p>和 {@link #isLegacyAlarmsCleaned} 同一个套路：只在升级后清一次，之后每次重排
     * 都拿旧 scheme 去查 400 个日期，纯属白花 IPC。
     */
    public static boolean isLegacySchemeCleaned(Context c) {
        return sp(c).getBoolean(Prefs.KEY_LEGACY_SCHEME_CLEANED, false);
    }

    public static void setLegacySchemeCleaned(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_LEGACY_SCHEME_CLEANED, v).apply();
    }

    /** 新手引导：首次启动自动展示一次，看过（或跳过）后置 true，不再自动弹出。 */
    public static boolean isOnboardDone(Context c) {
        return sp(c).getBoolean(Prefs.KEY_ONBOARD_DONE, false);
    }

    public static void setOnboardDone(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_ONBOARD_DONE, v).apply();
    }

    /** 日历那条一次性提示是否已经说过（v1.23.20）。 */
    public static boolean isCalHintSeen(Context c) {
        return sp(c).getBoolean(Prefs.KEY_CAL_HINT_SEEN, false);
    }

    public static void setCalHintSeen(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_CAL_HINT_SEEN, v).apply();
    }

    /** 是否已经为通知权限主动弹过一次系统框（v1.23.23）。 */
    public static boolean isNotifyAsked(Context c) {
        return sp(c).getBoolean(Prefs.KEY_NOTIFY_ASKED, false);
    }

    public static void setNotifyAsked(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_NOTIFY_ASKED, v).apply();
    }

    /** 建完第一条闹钟那张补课卡是否弹过（v1.23.24）。 */
    public static boolean isCatchUpShown(Context c) {
        return sp(c).getBoolean(Prefs.KEY_CATCHUP_SHOWN, false);
    }

    public static void setCatchUpShown(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_CATCHUP_SHOWN, v).apply();
    }

    /** 是否正等着「从补课卡进引导页、回来补问通知」（v1.23.24）。 */
    public static boolean isCatchUpPending(Context c) {
        return sp(c).getBoolean(Prefs.KEY_CATCHUP_PENDING, false);
    }

    public static void setCatchUpPending(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_CATCHUP_PENDING, v).apply();
    }

    /** 上一次全量重排是不是没成功、还欠着一次补排（v1.23.31）。 */
    public static boolean isReschedulePending(Context c) {
        return sp(c).getBoolean(Prefs.KEY_RESCHEDULE_PENDING, false);
    }

    public static void setReschedulePending(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_RESCHEDULE_PENDING, v).apply();
    }

    /**
     * 第 3 页的权限清单，用户看见过没有（v1.23.25）。
     *
     * <p>判据是「第 3 页显示过」，不是「权限开没开」——自启动和锁屏显示系统读不到状态，
     * 想记「开好了」也记不准。补课卡要问的只是「这张清单他有没有机会看到」。
     */
    public static boolean isPermSeen(Context c) {
        return sp(c).getBoolean(Prefs.KEY_PERM_SEEN, false);
    }

    public static void setPermSeen(Context c, boolean v) {
        sp(c).edit().putBoolean(Prefs.KEY_PERM_SEEN, v).apply();
    }

    /**
     * 用户有没有亲手选过班表（v1.23.24）。
     *
     * <p>判据是「键存不存在」，不是「值等不等于默认值」——新装默认就是双休，
     * 一个什么都没选的人与一个认真选了双休的人，值一模一样。补课卡要问的正是前者。
     * 引导页点「开始使用」会把草稿落盘（{@code draft.commit}），所以走过引导的人这里有键；
     * 点「稍后设置」跳过的没有——那正是这张卡存在的理由。
     *
     * <p>老用户升级上来一般有这个键（v0.27.0 起就有），但万一没有，最坏结果只是多弹
     * 一次卡，不影响任何排班。
     */
    public static boolean hasWeekModeChosen(Context c) {
        return sp(c).contains(Prefs.KEY_WEEK_MODE);
    }

    public static int getGuidePage(Context c) {
        return Math.max(0, sp(c).getInt(Prefs.KEY_GUIDE_PAGE, 0));
    }

    public static void setGuidePage(Context c, int page) {
        sp(c).edit().putInt(Prefs.KEY_GUIDE_PAGE, Math.max(0, page)).apply();
    }


    /** 已经交给 vendor 关机闹钟的时刻（毫秒），0 = 当前没有交给它。存在设备文件里，不进备份。 */
    public static long getPowerOffArmed(Context c) {
        SharedPreferences device = deviceSp(c);
        if (device.contains(Prefs.KEY_POWER_OFF_ARMED)) {
            return device.getLong(Prefs.KEY_POWER_OFF_ARMED, 0L);
        }
        // v1.26.0~v1.27.1 存在主文件里：迁移一次并删掉，主文件是会进备份的那份。
        SharedPreferences main = sp(c);
        if (!main.contains(Prefs.KEY_POWER_OFF_ARMED)) return 0L;
        long millis = main.getLong(Prefs.KEY_POWER_OFF_ARMED, 0L);
        // 只有设备文件落盘成功才删主文件里的副本；写失败就留着，下次再迁。
        if (device.edit().putLong(Prefs.KEY_POWER_OFF_ARMED, millis).commit()) {
            main.edit().remove(Prefs.KEY_POWER_OFF_ARMED).apply();
        }
        return millis;
    }

    public static void setPowerOffArmed(Context c, long millis) {
        deviceSp(c).edit().putLong(Prefs.KEY_POWER_OFF_ARMED, millis).apply();
    }

    /** 默认关：要在设置页主动打开，并且必须已授权才生效。 */
    public static boolean powerOffEnabled(Context c) {
        return sp(c).getBoolean(Prefs.KEY_POWER_OFF_ENABLED, false);
    }

    /** 键是否写过（v1.27.1）。区分「用户主动关掉」与「v1.26.x 升级上来还没有这个键」。 */
    public static boolean hasPowerOffEnabled(Context c) {
        return sp(c).contains(Prefs.KEY_POWER_OFF_ENABLED);
    }

    public static void setPowerOffEnabled(Context c, boolean on) {
        sp(c).edit().putBoolean(Prefs.KEY_POWER_OFF_ENABLED, on).apply();
    }


    /** 上次检查的时刻（毫秒），0 = 从未检查过。 */
    public static long updateCheckedAt(Context c) {
        return sp(c).getLong(Prefs.KEY_UPDATE_CHECKED_AT, 0L);
    }

    /** 上次检查是否失败。失败后隔天再试，成功后回到 7 天一次。 */
    public static boolean updateLastFailed(Context c) {
        return sp(c).getBoolean(Prefs.KEY_UPDATE_LAST_FAILED, false);
    }

    /** 记一次检查结果：时刻 + 成败，一次写入，避免两次 apply 之间被杀进程留下矛盾状态。 */
    public static void setUpdateChecked(Context c, long at, boolean failed) {
        sp(c).edit()
                .putLong(Prefs.KEY_UPDATE_CHECKED_AT, at)
                .putBoolean(Prefs.KEY_UPDATE_LAST_FAILED, failed)
                .apply();
    }

    /**
     * 记下「已知有更新的版本」。
     *
     * <p>为什么不在每次打开「关于」页时现查：那会把一次网络往返挂在页面打开路径上，
     * 弱网时那一行的值会先空着再跳变。静默检查查到的结果存在这里，界面直接读。
     */
    public static void setKnownUpdate(Context c, int code, String name) {
        sp(c).edit()
                .putInt(Prefs.KEY_UPDATE_KNOWN_CODE, code)
                .putString(Prefs.KEY_UPDATE_KNOWN_NAME, name == null ? "" : name)
                .apply();
    }

    public static int knownUpdateCode(Context c) {
        return sp(c).getInt(Prefs.KEY_UPDATE_KNOWN_CODE, 0);
    }

    public static String knownUpdateName(Context c) {
        String s = sp(c).getString(Prefs.KEY_UPDATE_KNOWN_NAME, "");
        return s == null ? "" : s;
    }

    /** 已经是最新时清掉旧记录，否则那一行会一直挂着「有新版本」。 */
    public static void clearKnownUpdate(Context c) {
        sp(c).edit()
                .remove(Prefs.KEY_UPDATE_KNOWN_CODE)
                .remove(Prefs.KEY_UPDATE_KNOWN_NAME)
                .apply();
    }

    /**
     * 主页那条「有新版本」被关掉时记下的版本（v1.0.0）。
     *
     * <p>0 表示没关过。主页据此判断要不要显示提示条——已知新版的 code 大于已关掉的
     * code 时才显示，所以关掉 v1.0.1 之后，v1.0.2 出现时它会自己重新冒出来。
     */
    public static int updateDismissedCode(Context c) {
        return sp(c).getInt(Prefs.KEY_UPDATE_DISMISSED_CODE, 0);
    }

    public static void setUpdateDismissed(Context c, int code) {
        sp(c).edit().putInt(Prefs.KEY_UPDATE_DISMISSED_CODE, code).apply();
    }

    /**
     * 已确认过的最后一份崩溃日志（v1.0.1）。空串表示一份都没确认过。
     *
     * <p>主页据此判断要不要提示「上次运行崩溃过」：目录里最新那份的名字比这里大，就说明
     * 上游有新崩溃没被处理过。
     */
    public static String crashSeen(Context c) {
        String s = sp(c).getString(Prefs.KEY_CRASH_SEEN, "");
        return s == null ? "" : s;
    }

    public static void setCrashSeen(Context c, String name) {
        sp(c).edit().putString(Prefs.KEY_CRASH_SEEN, name == null ? "" : name).apply();
    }
}
