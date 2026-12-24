package io.github.iosephuschen.weekdayalarm;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;

/**
 * 小米超级岛（HyperOS 3 的「灵动岛」）接入：Android 17 实时活动（Live Updates）+ miui.focus 模板。
 *
 * <p>2026-12-24 按朋友在 Android 17 / HyperOS 上验证过的经验接入。真正让通知上岛的是
 * 实时活动路径——常驻通知加上 {@code setRequestPromotedOngoing(true)}
 * 和短文本 {@code setShortCriticalText(...)}；再附一份 {@code miui.focus.param} 模板兜底。
 * 光往 extras 里塞字符串不够，{@link Notification#hasPromotableCharacteristics()} 仍是 false。
 * 另外实时活动不能有 customContentView（自绘布局），所以走这条路的通知只能交给系统模板。
 *
 * <p><b>门槛</b>：{@link Build.VERSION#SDK_INT} ≥ 37，且系统设置里的
 * {@code notification_focus_protocol} ≥ 3（只有 OS3 的「超级岛」才认这套）。
 * 不满足就继续走原来那条自绘卡片的路，旧机器的行为一行不变。
 */
final class IslandNotice {

    /** 小米焦点通知/超级岛模板的 extras key（小米官方《超级岛开发指南》）。 */
    static final String EXTRA_FOCUS_PARAM = "miui.focus.param";
    static final String EXTRA_FOCUS_PICS = "miui.focus.pics";
    static final String PIC_ICON = "miui.focus.pic_icon";

    /** 小米限制：miui.focus.param 的 UTF-8 字节数不超过 3072。 */
    static final int MAX_PARAM_BYTES = 3072;

    private IslandNotice() {
    }

    /**
     * 当前系统的小米超级岛协议版本：1 / 2 = 老焦点通知，3 = 超级岛；非小米设备为 0。
     */
    static int focusProtocol(Context ctx) {
        try {
            return Settings.System.getInt(ctx.getContentResolver(),
                    "notification_focus_protocol", 0);
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * 这条通知要不要走实时活动（上岛）这条路。
     *
     * <p>只对 Android 17（API 37）及以上开：Android 16 上 setRequestPromotedOngoing
     * 还不是公开方法，AOSP 36 的 hasPromotableCharacteristics() 还要求 setColorized(true)
     * （与官方文档相反）——所以在 36 上走这条路只会变成一条不可提升的普通通知。
     * 协议 < 3 是 OS1 / OS2 的老焦点通知，没有超级岛。两个条件都满足才换系统模板，
     * 其余机器保持原样。
     */
    static boolean eligible(Context ctx) {
        return Build.VERSION.SDK_INT >= 37 && focusProtocol(ctx) >= 3;
    }

    /**
     * 给 Builder 挂上实时活动的两个标记。只能在 API 37+ 调用。
     *
     * <p>只往 extras 写字符串没用（系统要的是 Builder 的 setter 写在 notification 里的
     * 那几个字段）；必须真的调 setShortCriticalText / setRequestPromotedOngoing。
     */
    static void requestPromotion(Notification.Builder nb, String shortText) {
        if (Build.VERSION.SDK_INT < 37) return;
        nb.setShortCriticalText(shortText);
        // setRequestPromotedOngoing 是 API 37（Android 17）才有的公开方法
        nb.setRequestPromotedOngoing(true);
    }

    /**
     * 给已经建好的通知附一份小米的超级岛模板兜底（协议 3 的模板库）。
     *
     * <p>这是朋友验证过的精简结构：外层 param_v2，里面带 protocol / ticker / aodTitle /
     * param_island（大岛 + 小岛）和 baseInfo（通知卡片标题与正文）。
     * 不加右侧图标、不加 miui.focus.actions、不加 timeout——用户要的是左侧图标 + 两行字。
     */
    static void addFocusExtras(Context ctx, Notification.Builder nb, String word,
                               String title, String content) {
        Bundle extras = new Bundle();
        extras.putString(EXTRA_FOCUS_PARAM, focusParamJson(word, title, content));
        Bundle pics = new Bundle();
        pics.putParcelable(PIC_ICON, appIconBitmap(ctx));
        extras.putBundle(EXTRA_FOCUS_PICS, pics);
        // 必须在 build() 之前用 addExtras 附；build() 之后再改 notification.extras 不生效
        nb.addExtras(extras);
    }

    /**
     * 拼 miui.focus.param 的 JSON（UTF-8 ≤ 3072 字节；超了先截 content 再截 title）。
     *
     * <p>可见给 {@link #focusParamJson(String, String, String)} 的单元测试直接验结构。
     */
    static String focusParamJson(String word, String title, String content) {
        String c = content == null ? "" : content;
        String t = title == null ? "" : title;
        String json = buildFocusParam(word, t, c);
        while (byteLength(json) > MAX_PARAM_BYTES && !c.isEmpty()) {
            c = c.substring(0, c.length() - 1);
            json = buildFocusParam(word, t, c);
        }
        while (byteLength(json) > MAX_PARAM_BYTES && !t.isEmpty()) {
            t = t.substring(0, t.length() - 1);
            json = buildFocusParam(word, t, c);
        }
        return json;
    }

    private static String buildFocusParam(String word, String title, String content) {
        try {
            JSONObject picInfo = new JSONObject().put("type", 1).put("pic", PIC_ICON);
            JSONObject imageTextInfoLeft = new JSONObject()
                    .put("type", 1)
                    .put("picInfo", picInfo)
                    .put("textInfo", new JSONObject().put("title", word));
            JSONObject bigIslandArea = new JSONObject().put("imageTextInfoLeft", imageTextInfoLeft);
            JSONObject smallIslandArea = new JSONObject().put("picInfo", picInfo);
            JSONObject paramIsland = new JSONObject()
                    .put("islandProperty", 1)
                    .put("bigIslandArea", bigIslandArea)
                    .put("smallIslandArea", smallIslandArea);
            JSONObject baseInfo = new JSONObject()
                    .put("type", 2)
                    .put("title", title)
                    .put("content", content);
            JSONObject param = new JSONObject()
                    .put("protocol", 1)
                    .put("business", "weekday_alarm")
                    .put("updatable", true)
                    .put("enableFloat", false)
                    .put("ticker", word + " · " + title)
                    .put("aodTitle", word)
                    .put("param_island", paramIsland)
                    .put("baseInfo", baseInfo);
            return new JSONObject().put("param_v2", param).toString();
        } catch (JSONException e) {
            // 都是常量 key，正常走不到；真出错就返回空串，别让通知整个发不出去
            return "";
        }
    }

    private static int byteLength(String s) {
        return s.getBytes(StandardCharsets.UTF_8).length;
    }

    /**
     * 模板图片池里的图标：把桌面图标原样渲染成 192px 位图。
     *
     * <p>不要自己缩放 foreground 或拿透明前景当整图——桌面图标由 AdaptiveIconDrawable
     * 处理内外比例，直接 getApplicationIcon 画出来才和桌面上的图标一模一样。
     */
    static Bitmap appIconBitmap(Context ctx) {
        int size = 192;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        try {
            Drawable d = ctx.getPackageManager().getApplicationIcon(ctx.getPackageName());
            d.setBounds(0, 0, size, size);
            d.draw(new Canvas(bmp));
        } catch (Throwable ignore) {
            // 拿不到图标就留空；宁可少一个岛上的图标，也不能让通知发不出去
        }
        return bmp;
    }
}
