package io.github.iosephuschen.weekdayalarm;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 单个闹钟。
 *
 * - mode = WORKDAY：仅上班日响（默认，按周休制度自动排程，节假日/调休自动适配）
 * - mode = DAILY：每天响
 * - mode = WEEKEND：仅休息日响（随周休制度：双休=周六日，单休=那一个休息日）
 * - mode = ONCE：仅 {@link #onceDate} 那一天响（v0.41.0：临时闹钟；响过自动关闭，
 *   条目留在列表里，v0.42.0 起不再自动删除）
 * - mode = CUSTOM / ROSTER：按自己带的班表响（v1.2.0，见 {@link #cycleLen}）
 */
public final class Alarm {

    public enum Mode {
        WORKDAY("仅上班日"),
        DAILY("每天"),
        WEEKEND("仅休息日"),
        /** v0.41.0：一次性。只有 onceDate 那天响，与周休制度、节假日、请假都无关。 */
        ONCE("仅一次"),
        /** v1.2.0：自定义七天，勾周一到周日。班表存在 {@link #cycleLen} 那组字段里。 */
        CUSTOM("自定义"),
        /** v1.2.0：N 天一轮（N = 1~62），上二休二、四班三倒这类。 */
        ROSTER("轮班");

        private final String text;

        Mode(String text) {
            this.text = text;
        }

        public String text() {
            return text;
        }

        /** 是否按「自己带的班表」判定，而不是全局那张。 */
        public boolean isOwnRule() {
            return this == CUSTOM || this == ROSTER;
        }

        /**
         * 由 JSON 里的 ordinal 还原。越界一律兜回 {@link #WORKDAY}。
         *
         * <p>v0.41.0 之前是「钳到最近的一端」，那时最大值是 WEEKEND，钳过去只是
         * 变成「仅休息日」，无伤大雅。现在最大值是 ONCE——越界的脏数据若钳到它，
         * 会造出一个没有 onceDate、永远不会响的「仅一次」闹钟躺在列表里，
         * 比「仅上班日」糟糕得多。兜回默认值才是安全的那个方向。
         *
         * <p>v1.2.0 同理：旧版本 App 读到新备份里的 mode=4/5 会兜回「仅上班日」，
         * 排班错但不会漏响——降级方向安全，这也正是「追加在末尾」的意义。
         */
        public static Mode fromOrdinal(int i) {
            Mode[] vs = values();
            return i < 0 || i >= vs.length ? WORKDAY : vs[i];
        }
    }

    public int id;
    public int hour;
    public int minute;
    public String label;
    public Mode mode;
    public boolean enabled;

    /**
     * 一次性闹钟的那一天（v0.41.0，{@link Mode#ONCE} 专用）。
     *
     * <p>存字符串而不是 {@link LocalDate}：一是 {@code LocalDate} 不可序列化进 JSON，
     * 二是这个字段本来就只在 {@link #appliesTo} 里跟传入的 {@code d} 比一次，
     * 用不用得上的差别很小，字符串反而省掉一次 parse 失败的分支。
     *
     * <p>为 null 时（老版本数据、或构造时忘了给）{@link Mode#ONCE} 视为不响——
     * 宁可少响一次，也不要因为一个空日期在用户不知道的情况下乱响。
     */
    public String onceDate;

    /**
     * 用途配色（v0.46.0）：0 = 默认，1 橙 / 2 绿 / 3 紫。
     *
     * <p>只影响列表里时间大字的颜色，不影响响铃、排程与任何判定——换句话说，
     * 这个字段坏掉最多是「颜色不对」，绝不会让人漏响。因此越界值一律兜回 0，
     * 不像 mode 那样需要额外的迁移处理。
     */
    public int color;

    /** 可选配色的数量（含默认色）。 */
    public static final int COLOR_COUNT = 4;

    /**
     * 这条闹钟单独用的铃声（v0.88.0）。{@code null} / 空串 = 跟随「设置 → 铃声」。
     *
     * <p><b>为什么默认是 null 而不是新建时抄一份当时的铃声</b>：用户换默认铃声时，
     * 没单独设过的闹钟应该跟着变。抄成快照就变成「我改了默认，老闹钟还是旧声音」，
     * 而人不会想到还有第二个地方要改。
     *
     * <p>内容只是一串 {@code content://} URI，指向系统媒体库里的闹钟铃声——不存音频文件，
     * 也不申请持久读权限。换设备后这条 URI 可能对不上号，播放侧有兜底
     * （{@link AlarmService} 会退回默认铃声），不会因此不响。
     */
    public String ringtone;

    /**
     * 这条闹钟不响铃，只走其余流程（v0.90.0）。
     *
     * <p><b>为什么不复用 {@code ringtone}</b>：那个字段的 null 已经表示「跟随设置」，
     * 再让空值兼表示静音会分不开。更危险的是有人会图省事把静音编码成一个字符串
     * （比如 {@code "silent"}）——{@link AlarmService} 拿到非法 Uri 会走「铃声失效」
     * 的兜底，把系统默认闹钟铃放出来，于是「静音的闹钟」反而响了。必须是独立布尔。
     *
     * <p>到点仍然起前台服务、弹全屏页、震动（震动跟全局开关）、发通知、自动停止倒计时，
     * 只跳过播放铃声那一段。和「这次不响」不是一回事：那是本次跳过，这是这条闹钟长期的属性。
     */
    public boolean silent;

    /**
     * 这条闹钟挂在哪些班次上（v1.8.0）；{@code null} / 空数组 = 不跟轮班。
     *
     * <p>一条闹钟可以同时管白班和夜班（都勾上），这样「开始前 1 小时 30 分」
     * 只写一遍，白班那天 06:30、夜班那天 18:30 自动各响各的——这正是用户
     * 2026-11-03 说的「明天我上夜班」的落地方式。
     *
     * <p>休息日没有班次，这条自然不响；不需要再定义「休息日响不响」。
     */
    public int[] shiftIds;

    /**
     * 相对班次<b>开始</b>时刻的偏移（分钟，v1.8.0）。
     *
     * <p>负值 = 提前（起床），正值 = 延后（午休结束、下班）。
     * 只锚定「开始」，不锚定「结束」：下班不用提醒，提醒也没有可执行的动作
     * （用户 2026-11-03 定，见 {@code docs/历史-版本记录.md} 开头 A~K 施工图 D 节；
     *  {@code docs/项目状态.md} 6.1 只留结论）。
     */
    public int offsetMin;

    /**
     * 这条闹钟在 {@code d} 这天的响铃时刻（v1.7.0）。
     *
     * <p>只有 {@link Mode#WORKDAY} 会读班表的逐日时间——「跟随我的班表」这四个字
     * 本来就该连时间一起跟：班表里填的每天时刻，唯一会读它的就是这条闹钟。
     *
     * <p>v1.6.0 曾另设一个 {@code followSchedule} 开关来做这件事，结果是编辑页上
     * 出现两个都叫「跟班表」的东西：一个管哪天响、一个管几点响，各自只说一半。
     * 用户得先知道这个分工，才知道该拨哪一个——所以 v1.7.0 把它收回
     * {@link Mode} 里，开关连同字段一起删了。
     *
     * <p>班表那天取不到时间（{@code cycleTimeOf} 返回 -1：休息日、那天没填、
     * 或整张表没有逐日时间）就退回自己的 {@code hour/minute}——宁可响在旧时刻，
     * 也不要因为班表漏填一天就让这条闹钟整天不响。双休、单休的班表里根本没有
     * 逐日时间，那些用户一直走的是回退分支，行为与 v1.5.0 逐字一致。
     */
    /**
     * 这条闹钟的时间是否由 {@code rule} 决定（v1.7.0，v1.8.0 扩到班次）。
     *
     * <p>列表和编辑页都要回答「这条跟不跟班表」，判定必须只有一处，
     * 否则总有一边先对不上。
     */
    public boolean timeFromRule(WeekSchedule.Rule rule) {
        if (mode != Mode.WORKDAY || rule == null) return false;
        // v1.8.2：空 shiftIds 表示「全部班次」（不筛），不能当成「没挂班次」——
        // 否则引导页与编辑页建的那条永远不带「跟班表」标记，班表页还会误报
        // 「这张表还没有闹钟在用」
        if (rule.mode.isCycle() && rule.shiftCycle != null) return true;
        if (rule.cycleTimes == null) return false;
        for (int m : rule.cycleTimes) if (m >= 0) return true;
        return false;
    }

    /** {@link #timeOn} 的「这天不响」。不能用 -1：提前量跨到前一天时，-1 是合法时刻。 */
    public static final int NO_TIME = Integer.MIN_VALUE;

    /**
     * 这条闹钟在 {@code d} 这天的响铃时刻（v1.8.0 改为返回分钟数）。
     *
     * <p><b>为什么不再返回 {@code LocalTime}</b>：班次 00:30、提前 1 小时 30 分落在
     * 前一天 23:00；班次 20:00、开始后 4 小时 30 分落在次日 00:30。两头都装不进
     * 一个「一天之内」的类型。返回「当天第几分钟」并允许负值与 ≥1440，
     * 调用方一律用 {@code plusMinutes} 落地，正负都吃得下，不用分支。
     *
     * @return 当天第几分钟；{@link #NO_TIME} 表示这天不响
     */
    public int timeOn(LocalDate d, WeekSchedule.Rule rule) {
        return timeOn(d, rule, false);
    }

    /**
     * @param overtime 这天是否被个人标为「加班」。休息日标加班后，跟班表的闹钟照响——
     *                 那天若指定了班次，时刻就按那个班算；只有老数据（没指定班次）
     *                 才退回自己的 {@code hour/minute}（挂了班次的退到第一个勾选的班次）。
     */
    public int timeOn(LocalDate d, WeekSchedule.Rule rule, boolean overtime) {
        if (mode == Mode.WORKDAY && rule != null) {
            // v1.11.0：覆盖表指定了具体班次，就按它算时刻——这才是「加班选了班次」
            // 的意义。必须放在 mode.isCycle() 前面：轮班模式下的加班日同样要走这里。
            // v1.11.2：只对「有班次」的班表成立。双休 / 单休 / 大小周的班次表只是
            // 切换模式后的残留，拿它改响铃时刻等于给没有班的班表凭空加了一维。
            Integer ov = rule.effectiveOverride(rule.overrideOf(d));
            if (ov != null && ov >= 0) {
                // effectiveOverride 已保证这个 id 对应的班次还在
                return rule.shiftById(ov).start + offsetMin;
            }
            // 同上：只有班表当前真的是「N 天一轮」时才认班次，否则退回下面的老路径
            if (rule.mode.isCycle() && rule.shiftCycle != null) {
                Shift s = WeekSchedule.shiftOn(d, rule);
                if (s == null) {
                    if (!overtime) return NO_TIME;
                    if (shiftIds == null || shiftIds.length == 0) return hour * 60 + minute;
                    s = rule.shiftById(shiftIds[0]);
                    if (s == null) return NO_TIME;
                } else if (shiftIds != null && shiftIds.length > 0 && !containsShift(shiftIds, s.id)) {
                    return NO_TIME;
                }
                return s.start + offsetMin;
            }
            int m = WeekSchedule.cycleTimeOf(d, rule);
            if (m >= 0) return m;
            // 老路径（逐日时刻）分两种情况：上班但那天没填时刻 → 退回自己的数；
            // 休息日 → 不响。两者 cycleTimeOf 都返回 -1，必须再判一次，
            // 否则休息日会响在一个谁也没为这天设过的时刻上
            if (!WeekSchedule.isWorkday(d, rule) && !overtime) return NO_TIME;
        }
        return hour * 60 + minute;
    }

    private static boolean containsShift(int[] ids, int id) {
        for (int v : ids) if (v == id) return true;
        return false;
    }

    /**
     * 这条闹钟是不是「挂在班次上」的（v1.8.0）。
     *
     * <p>v1.10.0：补 {@code rule.mode.isCycle()}。切回双休 / 单休之后
     * {@code shift_cycle} 还留在 Prefs 里（没人清，下次切回轮班还要用），
     * 少了这半句，闹钟行会一直挂着「跟班表」标记，而班表已经没有班次可跟。
     */
    public boolean followsShifts(WeekSchedule.Rule rule) {
        return mode == Mode.WORKDAY && rule != null && rule.mode.isCycle()
                && rule.shiftCycle != null
                && shiftIds != null && shiftIds.length > 0;
    }

    /** 把任意整数收敛到合法的配色下标。 */
    public static int clampColor(int c) {
        return c < 0 || c >= COLOR_COUNT ? 0 : c;
    }

    // ================= 自带班表（v1.2.0）=================

    /**
     * 这条闹钟自己的班表。{@code 0} 表示没有，走全局那张（{@link Mode#WORKDAY} /
     * {@link Mode#WEEKEND} 的常态）。
     *
     * <p><b>为什么不是「引用全局」而是复制一份</b>：全局那张叫「我的班表」，是给日历、
     * 月统计、小组件看的；而闹钟的重复规则是「这一条什么时候叫」。两者多数时候一致，
     * 但医院、工厂的人会同时需要「日历按轮班显示」和「吃药闹钟每天响」——只有一个
     * 全局的话，改一边就把另一边带跑了。
     *
     * <p>四个字段和 {@link WeekSchedule.Rule#cycle} 的参数一一对应，语义也照抄：
     * {@code cycleMask} 第 i 位 = 第 i+1 天上班，{@code cycleStart} 是第 1 天，
     * {@code cycleHoliday} 表示跟不跟法定节假日。逐日时间这里没有——一条闹钟只有
     * 一个时刻，{@code Alarm.hour/minute} 就是它。
     */
    public int cycleLen;

    /** 第 i 位为 1 表示循环第 i+1 天上班。见 {@link #cycleLen}。 */
    public long cycleMask;

    /** 循环的第 1 天。null 时 {@link #ownRule()} 退回今天，绝不抛。 */
    public LocalDate cycleStart;

    /** 自带班表跟不跟法定节假日/调休。默认 false：轮班的人春节照上班。 */
    public boolean cycleHoliday;

    /**
     * 「跳过法定节假日」在没存过时的初值（2026-12-09）。
     *
     * <p>取「过去实际会怎么做」，所以老备份读进来行为一个都不变：
     * <ul>
     *   <li>跟随我的班表 / 仅休息日：过去节假日被 {@code dayType} 判成 HOLIDAY、
     *       从不上班，等效于「跳过」→ true；</li>
     *   <li>每天 / 自己排一周 / 轮班 / 仅一次：过去压根不看节假日，等效于「不跳过」→ false。</li>
     * </ul>
     *
     * <p>用户一旦在编辑页拨过，就以存下来的值为准（{@link #toJson} 现在无论真假都写）。
     */
    static boolean defaultHolidayForMode(Mode m) {
        return m == Mode.WORKDAY || m == Mode.WEEKEND;
    }

    /**
     * 这条闹钟自己的规则；没有自带班表返回 {@code null}。
     *
     * <p>每次调用新建一个对象而不是缓存：{@code Rule} 是不可变的，而排程一次要算
     * 几十天，缓存反而要处理失效。一个对象几十字节，GC 完全不在乎。
     */
    public WeekSchedule.Rule ownRule() {
        if (cycleLen <= 0) return null;
        return WeekSchedule.Rule.cycle(cycleLen, cycleMask, cycleStart, null, cycleHoliday);
    }

    /**
     * 判定这一天该用哪张表：自带优先，没有则用传进来的全局。
     *
     * <p>排程、日历之外的每一个判断点（{@code ScheduleManager} 的排程与倒计时、
     * 请假/加班的过滤）都从这里取规则，不要在调用方各写一遍「有就用自己的」——
     * 漏一处就会出现「首页说会响、实际不响」。
     */
    public WeekSchedule.Rule ruleFor(WeekSchedule.Rule global) {
        WeekSchedule.Rule own = ownRule();
        return own != null ? own : global;
    }

    /** 把循环参数设成给定的规则（{@code null} = 清空，回到跟全局）。 */
    public void applyOwnRule(WeekSchedule.Rule rule) {
        if (rule == null) {
            cycleLen = 0;
            cycleMask = 0L;
            cycleStart = null;
            cycleHoliday = false;
            return;
        }
        cycleLen = rule.cycleLen;
        cycleMask = rule.cycleMask;
        cycleStart = rule.cycleStart;
        cycleHoliday = rule.cycleHoliday;
    }

    /**
     * 自带班表的一句话说明：「轮班 · 4天上2天」「自定义 · 休2天」。
     *
     * <p>不复用 {@link WeekSchedule#describe}：那个按「周期是不是 7 天」猜入口，
     * 而这里 {@link #mode} 本来就写着答案，没必要猜。猜错的时候用户会看到
     * 一条「自定义」闹钟显示成「轮班」。
     */
    public String ownRuleText() {
        WeekSchedule.Rule r = ownRule();
        if (r == null) return mode.text();
        return describeOwn(mode, r);
    }

    /**
     * 自带班表的一句话说明，给列表行和编辑页的摘要行共用。
     *
     * <p>单拎成静态是为了编辑页能在「还没保存」的时候也算出同一句话——那里手上
     * 只有一个草稿 {@code Rule}，没有 Alarm 实例。两处各写一套的话，用户在编辑页
     * 看到「轮班 · 4天上2天」，保存后列表却写成别的，会以为没存上。
     */
    static String describeOwn(Mode mode, WeekSchedule.Rule r) {
        if (r == null || r.cycleLen <= 0) return mode.text();
        int work = r.cycleWorkDays();
        int rest = r.cycleLen - work;
        if (work == 0) return mode.text() + " · 每天都休";
        // v1.3.0：单条闹钟不再提供「按 N 天一轮」的入口，老数据里若还有
        // ROSTER，摘要照旧写「轮班 · 4天上2天」——不能让它显示成一个陌生的说法
        if (mode == Mode.ROSTER) return "轮班 · " + r.cycleLen + " 天上 " + work + " 天";
        return "自己排一周 · 休 " + rest + " 天";
    }

    public Alarm(int id, int hour, int minute, String label, Mode mode, boolean enabled) {
        this(id, hour, minute, label, mode, enabled, null);
    }

    public Alarm(int id, int hour, int minute, String label, Mode mode, boolean enabled,
                 String onceDate) {
        this.id = id;
        this.hour = hour;
        this.minute = minute;
        this.label = label;
        this.mode = mode;
        this.enabled = enabled;
        this.onceDate = onceDate;
        // 2026-12-09：「跳过法定节假日」现在对所有模式都生效，所以新对象也得有个
        // 和过去一致的初值。过去这两种模式节假日从来不响（dayType 判成 HOLIDAY），
        // 也就是「跳过」；而「每天 / 自己排一周」过去不看节假日，等于「不跳过」。
        // fromJson 读不到这个键时同样走这里，老备份的行为一模一样。
        this.cycleHoliday = defaultHolidayForMode(mode);
    }

    /** 一次性闹钟的规则文案，带上具体日期：「仅一次 · 明天 · 10月23日」。 */
    public String modeTextWithDate() {
        if (mode != Mode.ONCE) {
            // v1.2.0：自带班表的不走 text()，要带上「几天一轮、上几天」
            return mode.isOwnRule() ? ownRuleText() : mode.text();
        }
        String day = onceDayLabel();
        return day == null ? mode.text() : mode.text() + " · " + day;
    }

    /**
     * 一次性闹钟的日期文案（带相对词）：「明天 · 10月23日」；离得远退回「10月30日 周五」。
     *
     * <p>和 {@link #onceDayText()} 的分工：那个是「哪一天」的纯绝对说法，给「已响过」
     * 那一行用——已经过去的事说「昨天」没意义，还显得在提醒你什么；
     * 这个给「还会响」的场合用，相对词才是用户当下要判断的东西。
     */
    public String onceDayLabel() {
        LocalDate d = parseOnceDate();
        return d == null ? null : dayLabel(d, LocalDate.now());
    }

    /**
     * 日期文案的统一出口（v0.55.3）。
     *
     * <p>以前列表行与编辑框各写一套：列表是「10月22日 周四」，编辑框是「明天 · 10月22日」，
     * 同一天在两处长得不一样。现在都从这里出。
     *
     * <p>规则：近处用相对词，远处用绝对日期。
     * <ul>
     *   <li>前天 / 昨天 / 今天 / 明天 / 后天 → 「明天 · 10月23日」</li>
     *   <li>其余 → 「10月30日 周五」</li>
     * </ul>
     * 远处不放「周三」在前面：今天的周三说「周三」指的是本周三（已过），
     * 十天后的周三说「周三」指的是哪个周三？不如直接给日期。
     *
     * @param today 由调用方传入而不是内部取 {@code now()}——否则每条断言都绑在跑测试的那一天，
     *              今天写得对、明天就红
     */
    static String dayLabel(LocalDate d, LocalDate today) {
        long delta = java.time.temporal.ChronoUnit.DAYS.between(today, d);
        String rel = delta == 0 ? "今天"
                : delta == 1 ? "明天"
                : delta == 2 ? "后天"
                : delta == -1 ? "昨天"
                : delta == -2 ? "前天"
                : null;
        String md = d.getMonthValue() + "月" + d.getDayOfMonth() + "日";
        return rel == null ? md + " " + TimeText.week(d) : rel + " · " + md;
    }

    /**
     * 一次性闹钟的日期文案「10月21日 周三」；不是 ONCE 或日期解析失败返回 null。
     *
     * <p>单独抽出来，是因为「已响过」那一行要的只是日期，前面不该再挂「仅一次」——
     * 那条已经响完了，再写「仅一次」像是在说它还会响一次。
     */
    public String onceDayText() {
        LocalDate d = parseOnceDate();
        return d == null ? null
                : d.getMonthValue() + "月" + d.getDayOfMonth() + "日 " + TimeText.week(d);
    }

    /** onceDate 解析失败返回 null，绝不抛——渲染路径上抛异常会直接崩首页。 */
    public LocalDate parseOnceDate() {
        if (onceDate == null || onceDate.isEmpty()) return null;
        try {
            return LocalDate.parse(onceDate);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 请假是否该把这支闹钟一起静音（v0.41.1）。
     *
     * <p>「请假」的语义是「我今天不上班，按作息排的闹钟别吵我」——它针对的是
     * 跟着排班走的那几种模式。一次性闹钟是用户指着日历说「这天要叫我」，
     * 哪怕那天他正好请了假（赶车、赶飞机、约了人），也照响。
     *
     * <p>抽成一个方法而不是各处写 {@code mode != ONCE}：请假过滤散在排程、
     * 计数、下次响铃、自检四个地方，漏一处就会出现「首页说会响、实际不响」
     * 这种最难查的不一致。
     */
    public boolean ignoresVacation() {
        return mode == Mode.ONCE;
    }

    /**
     * 一次性闹钟是否已经过期（v0.41.1 起按「时刻」而不只是「日期」判断）。
     *
     * <p>只比日期的话，今天 6:30 响过之后它还会以「已开启」的样子躺到明天零点，
     * 用户会以为它还会再响一次。按时刻判断，响过那一刻起就算过期，
     * 由 {@link Prefs#getAlarms} 自动关掉（v0.42.0：关掉而不是删除）。
     */
    public boolean isExpiredAt(LocalDateTime now) {
        if (mode != Mode.ONCE) return false;
        LocalDate d = parseOnceDate();
        if (d == null) return true;
        return !LocalDateTime.of(d, LocalTime.of(hour, minute)).isAfter(now);
    }

    /**
     * 把已经过期的一次性闹钟顺延到下一个「该时刻」（v0.42.0）。
     *
     * <p>自动关闭之后，用户再打开这条闹钟，意思多半是「就照这个时间再来一次」。
     * 若只把开关打开、日期留在过去，它显示「已开启」却永远不会响——又回到
     * 之前那种哑弹。这里顺手把日期推到今天或明天同一时刻。
     *
     * <p>返回是否真的改动过；非 ONCE、还没过期都返回 false。
     */
    public boolean reviveOnce(LocalDateTime now) {
        if (mode != Mode.ONCE || !isExpiredAt(now)) return false;
        LocalDate d = parseOnceDate();
        LocalDate today = now.toLocalDate();
        if (d == null || d.isBefore(today)) d = today;
        LocalTime t = LocalTime.of(hour, minute);
        // 先跳到今天再逐日补：从备份恢复或改过系统时间的闹钟可能落后好几年，
        // 一天一天加会白转几千圈
        while (!LocalDateTime.of(d, t).isAfter(now)) {
            d = d.plusDays(1);
        }
        onceDate = d.toString();
        return true;
    }

    /** 该闹钟在指定日期是否应该响（按大小周判断，兼容旧调用）。 */
    public boolean appliesTo(LocalDate d, LocalDate anchor, boolean smallRestSat) {
        return appliesTo(d, anchor, smallRestSat, false);
    }

    /** 该闹钟在指定日期是否应该响（按当前周休制度判断）。 */
    public boolean appliesTo(LocalDate d, WeekSchedule.Rule rule) {
        return appliesTo(d, rule, false);
    }

    /**
     * 该闹钟在指定日期是否应该响。
     *
     * @param overtime 该日是否被个人标记为加班（v0.13.0）：休息日标记加班后，
     *                 「仅上班日」闹钟当天照响——加班也是去上班，起床闹钟照常。
     *                 「每天」本来就响、「仅休息日」周末本来就响，均不受影响。
     */
    public boolean appliesTo(LocalDate d, LocalDate anchor, boolean smallRestSat, boolean overtime) {
        return appliesTo(d, WeekSchedule.Rule.bigSmall(anchor, smallRestSat), overtime);
    }

    /**
     * 该闹钟在指定日期是否应该响（v0.27.0：按周休制度判断）。
     *
     * <p>「仅休息日」的含义随制度走——它取的是「这天在该制度下是不是休息日」，
     * 而不是死板的周六日：双休时是周六日；单休（周日休）时只有周日；
     * 单休（周六休）时只有周六；大小周时只有大周的周六日。
     * 这样单休用户设的「周末懒觉闹钟」不会在要上班的周六早上响。
     * 法定节假日不算（返回 HOLIDAY 而非 REST），假期不打扰。
     */
    public boolean appliesTo(LocalDate d, WeekSchedule.Rule rule, boolean overtime) {
        // v1.2.0：自带班表的先换表。不换的话，一条「轮班」闹钟会被拿去套全局的双休，
        // 休息日照响、工作日反而不响——两处都错，而且只有真到那天才发现。
        WeekSchedule.Rule r = mode.isOwnRule() ? ruleFor(rule) : rule;
        if (d == null) return false;

        // 临时闹钟只看日期：那天是休息日、法定节假日还是请假日，都照响。
        // 这是它存在的意义——「明早临时有事，早点起」，不是「按制度排的班」。
        // 所以它既不进下面的节假日闸门，也不看「跳过法定节假日」。
        if (mode == Mode.ONCE) return onceDate != null && onceDate.equals(d.toString());

        // 2026-12-09：「跳过法定节假日」是这条闹钟自己的选择，对所有模式生效。
        // 修之前它只在自带班表的模式里被 dayType 读到；跟随我的班表 / 每天 / 仅休息日
        // 三种模式根本没看它——开关拨了等于没拨，而 UI 照样承诺「春节、国庆自动标成休」。
        // 加班那天除外：标加班是用户亲手说「这天要去上班」，比节假日更具体。
        boolean legalHoliday = HolidayData.isHoliday(d);
        if (cycleHoliday && legalHoliday && !overtime) return false;
        // 关掉跳过时，节假日当天也要按「只看班表」算。dayType 会把这天判成 HOLIDAY，
        // 直接走 isWorkday 就变成「不上班」了；isScheduledWorkday 本来就是这个语义
        // （v1.2.0 起就有：「只看班表本身，不看节假日」），复用它，不新造第二套判据。
        boolean ignoreHoliday = !cycleHoliday && legalHoliday;

        switch (mode) {
            case ONCE:
                return onceDate != null && onceDate.equals(d.toString());
            case DAILY:
                return true;
            case WEEKEND:
                if (ignoreHoliday) return !WeekSchedule.isScheduledWorkday(d, r);
                return WeekSchedule.dayType(d, r) == WeekSchedule.DayType.REST;
            case CUSTOM:
            case ROSTER:
                // 请假在调用方统一处理（见 ScheduleManager），这里只管班表 + 加班。
                // 加班 = 用户亲手说「这天要去上班」，比班表更晚更具体，冲突时听他的
                return WeekSchedule.isWorkday(d, r) || overtime;
            case WORKDAY:
            default: {
                // 关掉「跳过节假日」时改用「只看班表」的判据，其余分支完全一致——
                // 两条路只差「这天算不算上班」，班次勾选那段不分岔。
                boolean work = ignoreHoliday
                        ? WeekSchedule.isScheduledWorkday(d, r)
                        : WeekSchedule.isWorkday(d, r);
                if (!(work || overtime)) return false;
                // v1.8.0：挂了班次的还要看「这天是不是我勾的那几个班」。
                // 不判这一句，一条只勾白班的午休闹钟会在夜班那天也响
                //
                // v1.10.0：这里只看了 shiftCycle 非空，没看 mode。切回双休后
                // shiftCycle 还留着，而 shiftOn() 因为有 mode 闸门返回 null，
                // 于是走到下面的 `return overtime` = false —— 一周五天全被判成
                // 「今天不响」，首页倒计时直接变成 --:--:--。
                // 症状是「今天上班，但没有要响的闹钟」，但闹钟其实好好的。
                if (rule != null && rule.mode.isCycle() && rule.shiftCycle != null
                        && shiftIds != null && shiftIds.length > 0) {
                    Shift s = WeekSchedule.shiftOn(d, rule);
                    // 加班日没有班次：放行，时刻在 timeOn 里退到第一个勾选的班次
                    if (s == null) return overtime;
                    return containsShift(shiftIds, s.id);
                }
                return true;
            }
        }
    }

    public String timeText() {
        return TimeText.clock(hour, minute);
    }

    // ================= JSON 序列化 =================

    public static String toJson(List<Alarm> alarms) {
        JSONArray arr = new JSONArray();
        for (Alarm a : alarms) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", a.id);
                o.put("hour", a.hour);
                o.put("minute", a.minute);
                o.put("label", a.label);
                o.put("mode", a.mode.ordinal());
                o.put("enabled", a.enabled);
                if (a.onceDate != null) o.put("onceDate", a.onceDate);
                // 默认色不落盘：老版本的 JSON 里没有这个键，读的时候也按 0 处理，
                // 两边保持一致，备份文件才不会被一堆 "color":0 撑大
                if (a.color != 0) o.put("color", a.color);
                // 同 color：默认值（跟随设置）不落盘，老备份里没有这个键也照常读
                if (a.ringtone != null && !a.ringtone.isEmpty()) o.put("ringtone", a.ringtone);
                // 同 color / ringtone：默认值（不静音）不落盘。老备份没有这个键，读时按 false
                if (a.silent) o.put("silent", true);
                // v1.2.0：只有自带班表的模式才写这四个键。其余模式写进去也没人看，
                // 只会让备份文件多出一堆 0
                if (a.mode.isOwnRule() && a.cycleLen > 0) {
                    o.put("cycleLen", a.cycleLen);
                    o.put("cycleMask", a.cycleMask);
                    if (a.cycleStart != null) o.put("cycleStart", a.cycleStart.toString());
                }
                // 2026-12-09：不再只在自带班表时写。这条闹钟自己的「跳过法定节假日」
                // 现在对所有模式都生效（见 appliesTo），所以「跟随我的班表 / 每天 /
                // 仅休息日 / 仅一次」也必须存住它——否则保存后重开就变回去，
                // 用户以为设了、实际没设。默认 false 仍不落盘，老备份行为不变。
                o.put("cycleHoliday", a.cycleHoliday);
                // v1.8.0：挂在班次上的闹钟。空数组不落盘，老备份读不到这两个键时
                // shiftIds 为空 → 退回逐日时刻，行为与 v1.7 一致
                if (a.shiftIds != null && a.shiftIds.length > 0) {
                    JSONArray ids = new JSONArray();
                    for (int id : a.shiftIds) ids.put(id);
                    o.put("shiftIds", ids);
                }
                // v1.8.1：偏移必须和 shiftIds 分开判断。原来写在上面那个 if 里，
                // 于是「全部班次」（shiftIds 为空）的闹钟偏移永远存不下来——
                // 引导页排完班次显示 06:30，落盘却是 0（上班时刻响），读回来还对不上
                if (a.offsetMin != 0) o.put("offsetMin", a.offsetMin);
                arr.put(o);
            } catch (Exception ignore) {
            }
        }
        return arr.toString();
    }

    /**
     * 解析闹钟列表。整份 JSON 坏了返回空列表；单条坏了只跳过那一条。
     *
     * <p>不能因为一条脏数据把整列闹钟丢掉：备份文件是纯文本，用户手改、或从别的版本
     * 导入时格式有差异，坏一条不代表其余几条也不是用户的闹钟。整份解析失败才返回空，
     * 由调用方补默认闹钟。
     */
    public static List<Alarm> fromJson(String json) {
        List<Alarm> out = new ArrayList<>();
        if (json == null || json.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                try {
                    JSONObject o = arr.getJSONObject(i);
                    // v0.73.3：hour / minute 必须夹到合法区间。配置文件是纯文本 JSON，
                    // 用户手改编坏（"hour": 99）是现实场景——optInt 原样收下的话，
                    // 之后任何一处 LocalTime.of(hour, minute)（排程 / 结算 / 统计）
                    // 都会抛 DateTimeException 把 App 带崩，而且是在主线程。
                    Alarm a = new Alarm(
                            o.optInt("id", i + 1),
                            clamp(o.optInt("hour", 7), 0, 23),
                            clamp(o.optInt("minute", 30), 0, 59),
                            o.optString("label", "闹钟"),
                            Mode.fromOrdinal(o.optInt("mode", 0)),
                            o.optBoolean("enabled", true),
                            // 老版本没有这个键：optString 默认给 null，
                            // ONCE 遇到 null 就视为不响（见字段注释）
                            o.optString("onceDate", null));
                    a.color = clampColor(o.optInt("color", 0));
                    // 空串等同于没设：老版本 / 手改的备份里可能是 ""，别让它覆盖默认铃声
                    String ring = o.optString("ringtone", null);
                    a.ringtone = ring == null || ring.trim().isEmpty() ? null : ring.trim();
                    // 老版本 / 手改的备份里没有这个键：默认 false，即照常响
                    a.silent = o.optBoolean("silent", false);
                    // v1.2.0：自带班表。缺字段（老备份）时 cycleLen = 0 → ownRule() 返回 null
                    // → 退回全局那张，行为与升级前完全一致
                    a.cycleLen = clamp(o.optInt("cycleLen", 0), 0,
                            WeekSchedule.Rule.MAX_CYCLE_LEN);
                    a.cycleMask = a.cycleLen > 0
                            ? (o.optLong("cycleMask", 0L) & WeekSchedule.Rule.maskOf(a.cycleLen))
                            : 0L;
                    a.cycleStart = parseDate(o.optString("cycleStart", null));
                    // 2026-12-09：缺这个键时按模式给默认（老备份行为不变），
                    // 不能一律 false——那会让老闹钟在春节突然响起来
                    a.cycleHoliday = o.has("cycleHoliday")
                            ? o.optBoolean("cycleHoliday")
                            : defaultHolidayForMode(a.mode);
                    // v1.8.0：挂班次。缺字段 / 空数组 = 不跟轮班，退回上面的老路径
                    a.shiftIds = parseShiftIds(o.optJSONArray("shiftIds"));
                    a.offsetMin = clamp(o.optInt("offsetMin", 0), -1440, 2880);
                    out.add(a);
                } catch (Exception skip) {
                    // 单条坏数据跳过，别连带丢掉其余闹钟
                }
            }
        } catch (Exception e) {
            return new ArrayList<>();
        }
        return out;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** 解析 ISO 日期；坏数据返回 null 而不是抛——反序列化路径上抛会丢掉整条闹钟。 */
    private static LocalDate parseDate(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        try {
            return LocalDate.parse(s.trim());
        } catch (Exception e) {
            return null;
        }
    }

    /** 解析班次 id 数组；坏数据返回 null（= 不跟轮班），绝不让一条脏数据毁掉整条闹钟。 */
    private static int[] parseShiftIds(JSONArray arr) {
        if (arr == null || arr.length() == 0) return null;
        int[] out = new int[arr.length()];
        for (int i = 0; i < arr.length(); i++) {
            int id = arr.optInt(i, -1);
            if (id < 0) return null;
            out[i] = id;
        }
        return out;
    }
}
