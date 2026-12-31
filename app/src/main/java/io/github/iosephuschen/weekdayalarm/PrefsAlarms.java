package io.github.iosephuschen.weekdayalarm;

import android.content.Context;
import android.content.SharedPreferences;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 多闹钟列表、跳过标记与提醒范围。设置持久化的分块实现；对外入口见 Prefs。 */
final class PrefsAlarms {

    private PrefsAlarms() {
    }

    private static SharedPreferences sp(Context c) {
        return Prefs.raw(c);
    }



    /**
     * 原始读取：首次读取时把旧版单闹钟（alarm_hour/alarm_min）迁移为「起床」闹钟。
     *
     * <p>v1.0.1 去掉了原来顺带预置的那条「午休 12:30 · 每天 · 关闭」：它是 v0.11.0
     * 从单闹钟改多闹钟时留下的，当时的理由是「新用户开箱即有午休可选」。可它默认是关的，
     * 连演示都算不上，只是一行灰掉的占位；用户看到的第一反应是「这谁设的，是不是有 bug」
     * （2026-10-31 用户重装后正是这么问的）。而且它的模式是「每天」，对一个主打
     * 「只在该上班的日子响」的 App 来说，恰好是最不该当范本的那一条。
     *
     * <p>v1.23.17（C）：连「起床」也不预置了。用户点「稍后设置」表达的是「先不设」，
     * 却会得到一条明早真会响的闹钟——语义相反（2026-11-09 用户提出）。现在全新安装
     * 读到的是空列表，首页走它本来就有的「还没有闹钟」空态。
     *
     * <p>但**升级必须照旧迁移**：旧版单闹钟真的写过 {@code Prefs.KEY_ALARM_HOUR}，那台机器
     * 上有用户自己设的时间；不迁移等于把老用户的闹钟清空。判据只能是「这个键存不存在」——
     * 全新安装没有任何代码写过它，老机器一定有。
     *
     * <p>只影响从未迁移过的设备。老用户走的是下面的分支，列表一个字都不会变。
     */
    private static List<Alarm> getAlarmsRaw(Context c) {
        SharedPreferences sp = sp(c);
        if (!sp.getBoolean(Prefs.KEY_ALARMS_MIGRATED, false)) {
            // 标记丢了但列表还在（极端情况：写入中断、有人在别处删了这一个键）——
            // 就地认下来，绝不按「新装」处理。宁可多一条预置，也不能清空用户的闹钟。
            String existing = sp.getString(Prefs.KEY_ALARMS, null);
            if (existing != null) {
                sp.edit().putBoolean(Prefs.KEY_ALARMS_MIGRATED, true).apply();
                return Alarm.fromJson(existing);
            }
            List<Alarm> migrated = new java.util.ArrayList<>();
            if (sp.contains(Prefs.KEY_ALARM_HOUR)) {
                int h = sp.getInt(Prefs.KEY_ALARM_HOUR, 7);
                int m = sp.getInt(Prefs.KEY_ALARM_MIN, 30);
                migrated.add(new Alarm(1, h, m, "起床", Alarm.Mode.WORKDAY, true));
            }
            sp.edit()
                    .putString(Prefs.KEY_ALARMS, Alarm.toJson(migrated))
                    .putBoolean(Prefs.KEY_ALARMS_MIGRATED, true)
                    .apply();
            return migrated;
        }
        return Alarm.fromJson(sp.getString(Prefs.KEY_ALARMS, null));
    }

    /**
     * 读取闹钟列表。<b>纯读</b>，不修改任何状态、不落盘（v0.44.0）。
     *
     * <p>这里曾经挂着一层副作用：读的时候顺手把已经过期的一次性闹钟置为关闭。
     * 「收在唯一读取入口，三条消费路径自动都对」这个出发点是对的，代价是
     * 一个叫 {@code get} 的方法会改数据——于是导出备份、生成新 id、小组件刷新
     * 这些纯查询场景也在悄悄写盘。现在拆开：本方法只负责读，结算走
     * {@link #settleExpiredOnce} / {@link #getAlarmsSettled}。
     */
    public static List<Alarm> getAlarms(Context c) {
        return getAlarmsRaw(c);
    }

    /**
     * 把已经响过的一次性闹钟置为关闭，并落盘。返回是否真的关掉了什么。
     *
     * <p>只置 {@code enabled = false}，不删除（v0.42.0）。用户反馈「响过就消失」
     * 比「留着但关掉」更难接受——他会怀疑自己是不是建错了、或者想照着这条
     * 再设一次却找不到参照。留着一条关掉的记录，既能说明「这条已经响过了」，
     * 也能一键再打开（见 {@link Alarm#reviveOnce}）。
     */
    public static boolean settleExpiredOnce(Context c) {
        return settleExpiredOnce(c, getAlarmsRaw(c));
    }

    /** 同上，作用在调用方已读好的列表上；顺带把这份列表里对象的状态改对。 */
    private static boolean settleExpiredOnce(Context c, List<Alarm> all) {
        LocalDateTime now = LocalDateTime.now();
        boolean changed = false;
        for (Alarm a : all) {
            // 已经关掉的不用再算：它本来就不响，日期过没过都不影响任何路径
            if (a.enabled && a.isExpiredAt(now)) {
                a.enabled = false;
                changed = true;
            }
        }
        if (changed) {
            sp(c).edit().putString(Prefs.KEY_ALARMS, Alarm.toJson(all)).apply();
        }
        return changed;
    }

    /**
     * 结算过期一次性闹钟后读取，供「读完就要立刻用、且必须反映最新状态」的路径使用：
     * 列表渲染（{@link MainActivity}）、排程（{@link ScheduleManager#rescheduleAll}）、
     * 睡前提醒（{@link BedtimeReminder}）。
     *
     * <p>为什么这三处必须结算，其余地方用纯读就够了：过期的 ONCE 闹钟不会被排到未来
     * （它的适用日期已经过去），所以它不会漏响也不会多响。不结算的唯一后果是列表上
     * 显示「已开启」而实际永远不会响——那正是要修的表现。排程与展示前结算一次即可。
     */
    public static List<Alarm> getAlarmsSettled(Context c) {
        List<Alarm> all = getAlarmsRaw(c);
        settleExpiredOnce(c, all);
        return all;
    }

    public static void setAlarms(Context c, List<Alarm> alarms) {
        // 必须同时置「已迁移」：否则「先写列表、后读列表」会被迁移逻辑当成首次启动，
        // 用预置的起床/午休把刚写的整份列表覆盖掉。真机上的触发条件是
        // 「装好后还没读过列表就写」——比如恢复备份、或引导页在首次读取前落库。
        // 用 commit 而不是 apply（v0.45.0）：写完之后紧接着就会读——rescheduleAll 要拿列表
        // 排程、refreshAll 要重画列表。apply 的落盘是异步的，读回旧值时迁移逻辑会以为
        // 「这台机器还没初始化」，把预置的起床 / 午休塞回来，用户刚删掉的闹钟就复活了。
        // 这份 JSON 只有几百字节，同步写一次的代价远小于这种错乱。
        sp(c).edit()
                .putString(Prefs.KEY_ALARMS, Alarm.toJson(alarms))
                .putBoolean(Prefs.KEY_ALARMS_MIGRATED, true)
                .commit();
    }

    /**
     * 生成不会碰撞的新闹钟 id（v0.87.6：只增不减，永不复用）。
     *
     * <p>原实现是「现有最大 id + 1」，看起来不会碰撞，但删光闹钟后必然回到 1。
     * v0.87.5 的跳过标记按 {@code alarmId:日期} 记账，于是新建的 id=1 会撞上
     * 残留的 "1:今天"，当天不响、主页不显示下次闹钟——用户完全无从理解。
     *
     * <p>现在用一个持久计数器，并且取「计数器与现有最大值中的较大者」：
     * 从旧版本升级上来时，计数器还不存在（默认 0），靠现有最大值兜住；
     * 老数据里若有手工改大的 id，也不会被计数器反超。
     */
    public static int nextAlarmId(Context c) {
        int max = 0;
        for (Alarm a : getAlarms(c)) {
            if (a.id > max) max = a.id;
        }
        int next = Math.max(max, sp(c).getInt(Prefs.KEY_ALARM_ID_SEQ, 0)) + 1;
        sp(c).edit().putInt(Prefs.KEY_ALARM_ID_SEQ, next).apply();
        ScheduleManager.warnIfAlarmIdNearLimit(next);   // v1.0.0：逼近 requestCode 上限时留一行日志
        return next;
    }

    /** 提醒范围（天）：默认 90，可选 90 / 180 / 365。节假日数据只内置到 2027 年底，超出部分按纯大小周规则推算。 */
    public static int getHorizonDays(Context c) {
        return sp(c).getInt(Prefs.KEY_HORIZON, 90);
    }

    public static void setHorizonDays(Context c, int days) {
        sp(c).edit().putInt(Prefs.KEY_HORIZON, days).apply();
    }

    public static Set<String> getScheduledDates(Context c) {
        return new HashSet<>(sp(c).getStringSet(Prefs.KEY_SCHEDULED, Collections.emptySet()));
    }

    public static void setScheduledDates(Context c, Set<String> dates) {
        sp(c).edit().putStringSet(Prefs.KEY_SCHEDULED, new HashSet<>(dates)).apply();
    }

    /** 被「这次不响」跳过的实例集合，元素 "alarmId:yyyy-MM-dd"（v0.87.5）。 */
    public static Set<String> getSkipOnce(Context c) {
        return new HashSet<>(sp(c).getStringSet(Prefs.KEY_SKIP_ONCE, Collections.emptySet()));
    }

    /**
     * 记一笔「这次不响」：这个闹钟在这一天不响，重排时不许复活（v0.87.5）。
     *
     * <p>标记按「闹钟 + 日期」记账，不碰列表开关——每天闹钟今天跳过、明天照常。
     * 标记由 {@link #pruneSkipOnce} 在重排时顺手清过期项。
     */
    public static void addSkipOnce(Context c, int alarmId, LocalDate d) {
        Set<String> s = getSkipOnce(c);
        s.add(alarmId + ":" + d);
        sp(c).edit().putStringSet(Prefs.KEY_SKIP_ONCE, new HashSet<>(s)).apply();
    }

    /**
     * 清掉今天之前的跳过标记（v0.87.5）。
     *
     * <p>标记只管「那一次」，日期一过就是死数据；顺手把解析不了的脏数据也丢掉。
     * 在重排开头调用，调用频度与重排一致，不必单独挂定时。
     */
    public static void pruneSkipOnce(Context c, LocalDate today) {
        Set<String> s = getSkipOnce(c);
        if (s.isEmpty()) return;
        Set<String> keep = new HashSet<>();
        for (String e : s) {
            int i = e.lastIndexOf(':');
            if (i <= 0) continue;
            try {
                // v1.23.38 B2：跨天实例的响铃日是「昨天」（00:00 班次提前到 23:00），
                // 零点后重排时不能把它当过期清掉，否则标记没了、实例又复活。
                if (LocalDate.parse(e.substring(i + 1)).isBefore(today.minusDays(1))) continue;
            } catch (Exception ignore) {
                continue;
            }
            keep.add(e);
        }
        if (keep.size() != s.size()) {
            sp(c).edit().putStringSet(Prefs.KEY_SKIP_ONCE, keep).apply();
        }
    }

    /**
     * 这条闹钟在 {@code d} 那天是不是被「这次不响」跳过（v0.91.8）。
     *
     * <p>给列表用：点完通知里那个按钮，行上得留个痕迹，否则用户会怀疑按钮没生效。
     */
    public static boolean isSkippedOn(Context c, int alarmId, LocalDate d) {
        return getSkipOnce(c).contains(alarmId + ":" + d);
    }

    /**
     * 只作废「那一天」的跳过标记（v0.91.8）。
     *
     * <p>和 {@link #clearSkipOnce} 的区别是粒度：那个按闹钟清全部（改时间、开关切换时用），
     * 这个只清一天——列表里点「今天不响」四个字撤销时用，明天的标记不该被一起抹掉。
     */
    public static void removeSkipOnce(Context c, int alarmId, LocalDate d) {
        Set<String> s = getSkipOnce(c);
        if (s.remove(alarmId + ":" + d)) {
            sp(c).edit().putStringSet(Prefs.KEY_SKIP_ONCE, new HashSet<>(s)).apply();
        }
    }

    /**
     * 作废某条闹钟的跳过标记（v0.87.6）。
     *
     * <p>两种情形要调它，共同点是「用户重新表达了意图，今天该响」：
     * <ul>
     *   <li>编辑保存：{@code AlarmEditor.applyEdit} 里写着「改完就开」，
     *       改了时间却还压着跳过标记，等于改了个空；</li>
     *   <li>列表里关掉再打开：等同重新启用，和 {@code toggleAlarm} 的语义一致。</li>
     * </ul>
     *
     * <p>按前缀匹配，注意后缀带冒号：清 id=1 不会误伤 id=12。
     */
    public static void clearSkipOnce(Context c, int alarmId) {
        Set<String> s = getSkipOnce(c);
        if (s.isEmpty()) return;
        String prefix = alarmId + ":";
        Set<String> keep = new HashSet<>();
        for (String e : s) {
            if (!e.startsWith(prefix)) keep.add(e);
        }
        if (keep.size() != s.size()) {
            sp(c).edit().putStringSet(Prefs.KEY_SKIP_ONCE, keep).apply();
        }
    }
}
