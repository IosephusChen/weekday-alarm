package io.github.iosephuschen.weekdayalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * 无障碍守门（候选优化第 1 批，2026-12-16）：读屏描述与最小字号。
 *
 * <p>这组测试只静态解析 {@code res/layout}，不跑 Robolectric：两件事都能从 XML
 * 得到确定的答案，measure 出来的结果反而不可信。
 *
 * <p><b>为什么三个小组件布局豁免 ≤11sp</b>：{@code widget_month_compact.xml}
 * （93 处）、{@code widget_week_schedule_month.xml}（94 处）、
 * {@code widget_next_alarm.xml}（17 处）共 204 处 ≤11sp，是 42 格月历 / 紧凑提示
 * 为了装进 launcher 组件合同尺寸而逐屏调出来的（格子行高只有 20~28dp，字体放大
 * 到 12sp 会挤出格子）。它们由 {@code WidgetTextFit} 按格高再缩字，字号不是
 * 「全局最小辅助字」那一套；所以这三份布局单独豁免，只守另外那些页面 / 弹窗。
 *
 * <p><b>为什么 Java 里 6 处 11sp 不动</b>：{@code Changelog} 的更新日志 meta、
 * {@code CatchUpCard} 的副标题、{@code DialogKit} 的分组小标题、{@code RowKit} 的
 * pill、{@code CalendarPanel} 的非本月日期，都是刻意的 11sp 次级层级（有的还配了
 * 字距），不在「页面 / 弹窗正文最小 12sp」的范围内。而且本条守门只扫 {@code res/layout}
 * 的属性，不扫 Java 的 {@code setTextSize}；将来若要统一 Java 字号，应由专门的
 * 测试接住，不能在这里顺手扩围。
 */
public class AccessibilityGuardTest {

    private static final String HOLIDAY_DESCRIPTION = "法定假";

    /** 两份月视图小组件各 42 格，法定假圆点总数 84。 */
    private static final int HOLIDAY_DOT_COUNT = 84;

    /**
     * 三个小组件布局豁免 ≤11sp：它们共 204 处小字号，是组件合同尺寸下的紧凑排版，
     * 由 WidgetTextFit 按格高缩字（理由见类注释）。
     */
    private static final Set<String> WIDGET_LAYOUTS = new HashSet<>(Arrays.asList(
            "widget_month_compact.xml",
            "widget_week_schedule_month.xml",
            "widget_next_alarm.xml"));

    /** 非小组件布局中应当被扫到的 textSize 下限，用来发现「扫描失效变成空转」。 */
    private static final int MIN_NON_WIDGET_TEXT_SIZES = 100;

    private static final Pattern SP_VALUE = Pattern.compile("^([0-9]+(?:\\.[0-9]+)?)sp$");
    private static final Pattern DIMEN_REFERENCE = Pattern.compile("^@dimen/([A-Za-z0-9_]+)$");

    @Test
    public void monthWidgetHolidayDots_haveHolidayContentDescription() {
        File layoutDir = projectRoot("app/src/main/res/layout");
        File[] files = layoutFiles(layoutDir);

        List<String> bad = new ArrayList<>();
        int dots = 0;
        for (File f : files) {
            Document doc = parse(f);
            for (Element el : elementsIn(doc.getDocumentElement())) {
                String id = idOf(el);
                if (!id.startsWith("m_dot_")) continue;
                dots++;
                if (!"ImageView".equals(shortTag(el))) {
                    bad.add(f.getName() + " " + id + " 不是 ImageView（实际 <"
                            + el.getTagName() + ">）");
                    continue;
                }
                String description = attr(el, "android:contentDescription");
                if (!HOLIDAY_DESCRIPTION.equals(description)) {
                    bad.add(f.getName() + " " + id + " contentDescription="
                            + (description.isEmpty() ? "（缺失）" : "\"" + description + "\""));
                }
            }
        }

        assertTrue("这些法定假圆点没有读屏描述（应为 android:contentDescription=\""
                        + HOLIDAY_DESCRIPTION + "\"）：\n  " + String.join("\n  ", bad),
                bad.isEmpty());
        assertEquals("扫到的 m_dot_* 数应为 " + HOLIDAY_DOT_COUNT
                        + "（两份月视图各 42 个），实际 " + dots + " 个，扫描可能失效了",
                HOLIDAY_DOT_COUNT, dots);
    }

    @Test
    public void nonWidgetTextViews_haveNoTextBelow12sp() {
        File layoutDir = projectRoot("app/src/main/res/layout");
        File[] files = layoutFiles(layoutDir);
        Map<String, String> dimens = loadDimens(projectRoot("app/src/main/res/values/dimens.xml"));

        List<String> tooSmall = new ArrayList<>();
        Set<String> unresolved = new TreeSet<>();
        Set<String> scannedFiles = new HashSet<>();
        int checked = 0;
        for (File f : files) {
            if (WIDGET_LAYOUTS.contains(f.getName())) continue;
            Document doc = parse(f);
            for (Element el : elementsIn(doc.getDocumentElement())) {
                String raw = attr(el, "android:textSize");
                if (raw.isEmpty()) continue;
                checked++;
                scannedFiles.add(f.getName());
                Double sp = resolveSp(raw, dimens, 0);
                if (sp == null) {
                    unresolved.add(f.getName() + " <" + shortTag(el) + "> " + idOf(el)
                            + " android:textSize=\"" + raw + "\"");
                    continue;
                }
                if (sp <= 11.0) {
                    tooSmall.add(f.getName() + " <" + shortTag(el) + "> " + idOf(el)
                            + " android:textSize=\"" + raw + "\" = " + sp + "sp");
                }
            }
        }

        assertTrue("非小组件布局里有 " + tooSmall.size()
                        + " 处字号 ≤11sp（页面 / 弹窗最小辅助字统一为 12sp；"
                        + "三个小组件布局单独豁免，见类注释）：\n  "
                        + String.join("\n  ", tooSmall),
                tooSmall.isEmpty());
        assertTrue("这些 android:textSize 解析不了，守门测试无法判断，"
                        + "请写成裸 Nsp（如 11sp / 9.5sp）或能在 dimens.xml 里解析到 Nsp 的 @dimen/xxx：\n  "
                        + String.join("\n  ", unresolved),
                unresolved.isEmpty());
        assertTrue("只扫到 " + checked + " 处非小组件布局的 android:textSize（" + scannedFiles.size()
                        + " 个文件），少于预期的 " + MIN_NON_WIDGET_TEXT_SIZES
                        + " 处，扫描可能找错了目录或失效了",
                checked >= MIN_NON_WIDGET_TEXT_SIZES);
    }

    private static File[] layoutFiles(File layoutDir) {
        File[] files = layoutDir.listFiles((d, name) -> name.endsWith(".xml"));
        assertTrue("layout 目录里没有 xml，路径找错了：" + layoutDir.getAbsolutePath(),
                files != null && files.length > 0);
        return files;
    }

    private static Map<String, String> loadDimens(File dimensFile) {
        Map<String, String> values = new HashMap<>();
        Document doc = parse(dimensFile);
        NodeList list = doc.getElementsByTagName("dimen");
        for (int i = 0; i < list.getLength(); i++) {
            Element el = (Element) list.item(i);
            String name = el.getAttribute("name");
            if (!name.isEmpty()) values.put(name, el.getTextContent().trim());
        }
        return values;
    }

    /** 解析裸 Nsp 或 @dimen/xxx（递归解析维度引用）；解析不了返回 null。 */
    private static Double resolveSp(String raw, Map<String, String> dimens, int depth) {
        if (depth > 8) return null;
        String value = raw.trim();
        Matcher sp = SP_VALUE.matcher(value);
        if (sp.matches()) return Double.parseDouble(sp.group(1));
        Matcher ref = DIMEN_REFERENCE.matcher(value);
        if (ref.matches()) {
            String referenced = dimens.get(ref.group(1));
            if (referenced == null) return null;
            return resolveSp(referenced, dimens, depth + 1);
        }
        return null;
    }

    private static List<Element> elementsIn(Element root) {
        List<Element> out = new ArrayList<>();
        collectElements(root, out);
        return out;
    }

    private static void collectElements(Element el, List<Element> out) {
        out.add(el);
        NodeList kids = el.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            Node n = kids.item(i);
            if (n.getNodeType() == Node.ELEMENT_NODE) collectElements((Element) n, out);
        }
    }

    private static String idOf(Element el) {
        String id = attr(el, "android:id");
        if (id.startsWith("@+id/")) return id.substring(5);
        if (id.startsWith("@id/")) return id.substring(4);
        return id;
    }

    private static String shortTag(Element el) {
        String tag = el.getTagName();
        return tag.contains(".") ? tag.substring(tag.lastIndexOf('.') + 1) : tag;
    }

    private static String attr(Element el, String name) {
        NamedNodeMap attrs = el.getAttributes();
        Node n = attrs.getNamedItem(name);
        return n == null ? "" : n.getNodeValue();
    }

    private static Document parse(File f) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            return dbf.newDocumentBuilder().parse(f);
        } catch (Exception e) {
            throw new AssertionError("解析失败 " + f, e);
        }
    }

    /**
     * 测试 JVM 的工作目录不一定是项目根（gradle 跑在模块目录 app/ 下），逐级向上找。
     * 同 {@code LargeFontLayoutTest.projectRoot}。
     */
    private static File projectRoot(String relative) {
        File dir = new File(System.getProperty("user.dir")).getAbsoluteFile();
        while (dir != null) {
            File candidate = new File(dir, relative);
            if (candidate.exists()) return candidate;
            dir = dir.getParentFile();
        }
        throw new IllegalStateException("找不到 " + relative + "，user.dir="
                + System.getProperty("user.dir"));
    }
}
