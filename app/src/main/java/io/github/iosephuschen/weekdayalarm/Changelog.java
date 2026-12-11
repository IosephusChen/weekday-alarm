package io.github.iosephuschen.weekdayalarm;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;


import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 内置更新日志（v0.29.0）。
 *
 * <p>为什么内置而不是联网拉：闹钟 App 不该为了看一眼「改了什么」去要网络权限，
 * 也不该在弱网时转圈。日志随安装包走，离线可看，版本号与 versionCode 一一对应。
 *
 * <p>新增一版时，在 {@code res/raw/changelog_1.txt} 顶部加一段（code|version|date|title，
 * 随后每行一条要点），code 必须与 build.gradle 的 versionCode 一一对应——更新日志页
 * 据此标出「当前版本」，对不上就不标。数据 2026-12-12 从本类搬出去，改日志不再动 Java。
 */
public final class Changelog {

    private Changelog() {
    }

    /** 一个版本：版本名 + 一句话主题 + 若干条要点。 */
    public static final class Entry {
        public final int code;
        public final String version;
        /** 发版日期，yyyy/MM/dd。时分对用户没有决策价值，反而让列表更吵，只留日期。 */
        public final String date;
        public final String title;
        public final String[] points;

        Entry(int code, String version, String date, String title, String... points) {
            this.code = code;
            this.version = version;
            this.date = date;
            this.title = title;
            this.points = points;
        }
    }

    /** 解析结果缓存：更新日志页分页追加会反复取同一个列表。 */
    private static volatile List<Entry> CACHE;

    /** 全部版本，从新到旧。数据在 {@code res/raw/changelog_*.txt}。 */
    public static List<Entry> all(Context c) {
        List<Entry> cached = CACHE;
        if (cached == null) {
            cached = parse(c);
            CACHE = cached;
        }
        return cached;
    }

    /**
     * 数据分段：{@code res/raw/changelog_1..N}。每段 <20 KB（提交钩子的上限），
     * 按段号顺序读完才是完整列表；切分只在版本行之间切，一条不会被拆到两段。
     */
    private static final int[] PARTS = {
            R.raw.changelog_1, R.raw.changelog_2, R.raw.changelog_3,
            R.raw.changelog_4, R.raw.changelog_5, R.raw.changelog_6,
    };

    /**
     * 解析内置更新日志数据。
     *
     * <p>格式（一行一段版本，要点跟在后面）：
     * <pre>
     * 341|1.27.13|2026/12/09|六处修复
     * - 「跳过法定节假日」跟随班表、每天等模式也生效
     * </pre>
     * 空行和 {@code #} 开头是注释；版本行必须是四段，少了直接抛——宁可装不上，
     * 也别让更新日志页少一条或错位。
     */
    private static List<Entry> parse(Context c) {
        List<Entry> out = new ArrayList<>();
        int code = 0;
        String version = null, date = null, title = null;
        List<String> points = new ArrayList<>();
        for (int part : PARTS) {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(
                    c.getResources().openRawResource(part), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    if (line.startsWith("- ")) {
                        if (version == null) {
                            throw new IllegalStateException("要点出现在版本行之前：" + line);
                        }
                        points.add(line.substring(2).trim());
                        continue;
                    }
                    if (version != null) {
                        out.add(new Entry(code, version, date, title, points.toArray(new String[0])));
                    }
                    String[] f = line.split("\\|", 4);
                    if (f.length != 4) {
                        throw new IllegalStateException(
                                "更新日志数据行格式不对（要 code|version|date|title）：" + line);
                    }
                    code = Integer.parseInt(f[0].trim());
                    version = f[1].trim();
                    date = f[2].trim();
                    title = f[3].trim();
                    points.clear();
                }
            } catch (IOException e) {
                throw new IllegalStateException("读不到内置更新日志数据（res/raw/changelog_*）", e);
            }
        }
        if (version != null) {
            out.add(new Entry(code, version, date, title, points.toArray(new String[0])));
        }
        return Collections.unmodifiableList(out);
    }

    /**
     * 当前安装包的 versionCode（v1.0.0 起直接读 {@link BuildConfig}）。
     *
     * <p>原来走 {@code PackageManager.getPackageInfo}：更新日志页每次要标「当前版本」
     * 都要跨一次 binder，而 versionCode 在编译期就是常量。
     * R8 会把 BuildConfig 常量内联，连一次方法调用都不剩。
     *
     * <p>唯一要知道的差别：动态测试框架（比如改 manifest 重打包）改的是 APK，
     * 改不动已编译进去的常量——本项目所有测试都在同一份构建里跑，不受影响。
     */
    public static int installedCode() {
        return BuildConfig.VERSION_CODE;
    }

    /** 更新日志页首批画多少版，以及每次追加多少版（v0.56.5）。 */
    public static final int PAGE_SIZE = 15;

    /**
     * 把版本列表画进容器：一版一张白卡，当前版本用主色标出。
     *
     * <p>更新日志页（含分页追加）就用这一份渲染，样式只维护一处。
     *
     * <p>v0.30.0：v0.22.0 起的版本都是同一天赶出来的，每张卡都印一遍日期太吵。
     * 与上一张卡同一天时，第二行只写「同日」，日期仍然只出现一次。
     */
    public static void renderInto(Context c, LinearLayout box, List<Entry> entries,
                                  int highlightCode) {
        box.removeAllViews();
        appendInto(c, box, entries, 0, entries.size(), highlightCode);
    }


    /**
     * 从 {@code from} 起追加至多 {@code count} 张卡，返回下一张的下标。
     *
     * <p>v0.56.5：114 版一次性 inflate 约 570 个 View，进页面要卡一下。更新日志页改成
     * 先画 {@link #PAGE_SIZE} 张、滚到接近底部再追加一批；全部画完时返回值等于
     * {@code entries.size()}，调用方据此停止追加。
     *
     * <p>「同日」按绝对下标取上一版，所以分批画与一次性画的结果完全一致，
     * 跨批次也不会把换日的那一版误写成「同日」。
     */
    public static int appendInto(Context c, LinearLayout box, List<Entry> entries,
                                 int from, int count, int highlightCode) {
        float d = c.getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * d);
        int start = Math.max(0, from);
        int end = Math.min(entries.size(), start + Math.max(0, count));

        for (int i = start; i < end; i++) {
            Entry e = entries.get(i);
            boolean current = e.code == highlightCode;
            // entries 从新到旧：同一批日期里，只有最上面那张写完整日期
            boolean sameDay = i > 0 && entries.get(i - 1).date.equals(e.date);
            box.addView(buildCard(c, e, current, sameDay, pad, d));
        }
        return end;
    }

    /**
     * 一张版本卡（v0.76.5 改版）。
     *
     * <p>列表模式：「v0.76.4  标题」原来是一行整TextView，版本号混在标题里，
     * 扫一页要找「现在看到第几版了」得逐行读前几个字符。改成版本号徽章
     * （{@link RowKit#pill}）+ 标题两列：徽章一眼定位，标题自动换行。
     * 「当前版本」也从 meta 行里的一段文字升级成徽章——以前它跟在
     * 「同日 · versionCode 177」后面，容易被当成普通文字扫过去。
     *
     * <p>要点条目用{@link RowKit#bullet}悬挂缩进行：长要点换行后
     * 第二行顶到最左、和圆点齐平，一页卡下来左右边界不齐。
     *
     * <p>v1.1.0 三处调整，动机都是「这一页是读的，不是扫的」：
     * 条目 12→13sp（12sp 全 App 只剩弹窗正文在用，那是「看一句就走」的尺寸）、
     * 条间 7→9dp、当前版本卡加左侧色条（237 张里定位「我在哪一版」）。
     */
    private static LinearLayout buildCard(Context c, Entry e, boolean current, boolean sameDay,
                                          int pad, float d) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        // v1.1.0：当前版本卡加左侧 4dp 主色条。237 张白卡里，用户最需要知道的是
        // 「我在哪一版」，而原来只有 meta 行尾一枚 11sp 胶囊——单看一张卡能看见，
        // 滚起来完全没有方位感
        card.setBackgroundResource(current ? R.drawable.bg_card_current : R.drawable.bg_card);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(8 * d);   // v1.1.0：和 HelpCard 的卡片间距一致
        card.setLayoutParams(lp);

        // 头部行：版本徽章 + 标题
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.TOP);
        head.addView(RowKit.pill(c, "v" + e.version, R.color.indigo),
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(c);
        title.setText(e.title);
        title.setTextSize(14f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(c.getColor(R.color.ink));
        title.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Math.round(7 * d);
        head.addView(title, tlp);
        card.addView(head);

        // meta 行：日期 · versionCode，当前版本再跟一个徽章
        LinearLayout metaRow = new LinearLayout(c);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView meta = new TextView(c);
        meta.setText((sameDay ? "同日 " + shortDate(e.date) : displayDate(e.date))
                + " · versionCode " + e.code);
        meta.setTextSize(11f);
        meta.setTextColor(c.getColor(R.color.sub));
        metaRow.addView(meta);
        if (current) {
            TextView badge = RowKit.pill(c, "当前版本", R.color.indigo);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.leftMargin = Math.round(6 * d);
            metaRow.addView(badge, blp);
        }
        LinearLayout.LayoutParams mlp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        mlp2.topMargin = Math.round(5 * d);
        card.addView(metaRow, mlp2);

        for (String s : e.points) {
            View b = RowKit.bullet(c, s, 13);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            plp.topMargin = Math.round(9 * d);
            card.addView(b, plp);
        }
        return card;
    }

    /**
     * 「2026/10/31」→「10/31」。
     *
     * <p>给「同日」用：卡与卡之间隔着 8dp 空白和圆角，视觉上早已断开，
     * 从中间滚进来只看到「同日」根本不知道是哪天。只补月日不补年份——
     * 一整屏里年份出现一次就够了。
     *
     * <p>长度不是 10 就原样返回：日期格式哪天变了，宁可多印一串也不印错。
     */
    private static String shortDate(String date) {
        String full = displayDate(date);
        int cut = full.indexOf('年');
        return cut < 0 ? full : full.substring(cut + 1);
    }

    /**
     * 界面上的日期（v1.23.6）：数据里存 {@code yyyy/MM/dd}，显示成 {@code 2026年11月7日}。
     *
     * <p>数据格式不动：{@code yyyy/MM/dd} 好排序、好比对（「是否同日」直接比字符串），
     * 也是 {@code ChangelogTest} 钉着的约定。要改的只是它出现在屏幕上的样子——
     * App 里其它日期都是 {@code 2026年11月} / {@code 11月7日 周五} 这一套，
     * 只有更新日志写着斜杠日期，读起来像日志文件而不是给人看的时间。
     *
     * <p>解析用最笨的切分：这一列全是内置常量，不会出现 {@code 2026-11-07} 或带时分的写法；
     * 万一真来了个格式不对的，原样返回总比崩掉好。
     */
    public static String displayDate(String iso) {
        if (iso == null) return "";
        String[] p = iso.split("/");
        if (p.length != 3) return iso;
        try {
            return p[0] + "年" + Integer.parseInt(p[1]) + "月" + Integer.parseInt(p[2]) + "日";
        } catch (NumberFormatException e) {
            return iso;
        }
    }
}
