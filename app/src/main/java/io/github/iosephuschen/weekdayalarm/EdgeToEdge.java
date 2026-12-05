package io.github.iosephuschen.weekdayalarm;

import android.app.Activity;
import android.content.Context;
import android.view.View;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * 真边到边的统一入口（2026-12-02，为 targetSdk 36 铺路）。
 *
 * <p>为什么需要：Android 15（API35）起 targetSdk ≥ 35 默认边到边，36 起连
 * {@code windowOptOutEdgeToEdgeEnforcement} 都删了。之前 35 版靠 opt-out 把边到边
 * 关掉保版式，升 36 就没有退路了——必须真正让内容铺到系统栏下、再按 inset 把内容
 * 压回来。全 App 10 屏如果各写一段 inset 监听，改一处漏一处；所以收在这一个类里，
 * 每屏 {@code onCreate} 里 setContentView 之后调一行 {@link #apply(Activity, int)}。
 *
 * <p>为什么不用布局里的 {@code fitsSystemWindows="true"}：那是给非边到边窗口补位移的，
 * 边到边生效后它不再「把内容压回栏内」，反而会和手动 inset 抢着加两遍 padding。
 * 所以接线时把根布局的 {@code fitsSystemWindows} 去掉，位移全交给这里。
 *
 * <p>纯 Java、这个类不依赖第三方库（整个 App 的依赖见 {@code about_license_body}）；
 * 判据（base padding + inset）用 {@link #insetPadding}
 * 表达，单测直接喂一份 Insets 就能钉住，不用渲真机。
 */
final class EdgeToEdge {

    private EdgeToEdge() {
    }

    /**
     * 在当前窗口启用边到边，并给 {@code rootId} 指的根视图按「系统栏 + 挖孔」追加内边距。
     *
     * <p>只追加、不覆盖：布局自己在根上写的 padding（如 14dp）保留，inset 加在上面。
     */
    static void apply(Activity activity, int rootId) {
        if (activity == null) return;
        // 让内容铺到系统栏底下（API 21+ 无操作，这里统一走，省得各屏再判版本）
        WindowCompat.setDecorFitsSystemWindows(activity.getWindow(), false);
        final View root = activity.findViewById(rootId);
        if (root == null) return;
        applyToView(root);
    }

    /**
     * 给某个已有视图挂 inset 监听（供 {@link #apply} 复用；单测也能直接对视图调用）。
     *
     * <p>记下布局原本的 padding，每次回调按「原值 + inset」重算——和 {@code AlarmActivity}
     * 里那段老实现同一思路，避免把 XML 的 padding 和这里写成两份独立的数值。
     */
    static void applyToView(View root) {
        if (root == null) return;
        final int baseLeft = root.getPaddingLeft();
        final int baseTop = root.getPaddingTop();
        final int baseRight = root.getPaddingRight();
        final int baseBottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(baseLeft + bars.left, baseTop + bars.top,
                    baseRight + bars.right, baseBottom + bars.bottom);
            // 不消费：子视图若也要 insets 仍能拿到（本项目根即内容，消费与否都在根处理）
            return insets;
        });
        // 布局已挂载时要主动请求一次，否则某些机型首帧拿不到 insets
        ViewCompat.requestApplyInsets(root);
    }

    /**
     * 纯函数：把「布局原 padding + 系统栏 inset」算成新的四边 padding。
     *
     * <p>抽出来是为了单测能直接验算，不必渲染真实窗口。返回顺序 {left, top, right, bottom}。
     */
    static int[] insetPadding(int baseLeft, int baseTop, int baseRight, int baseBottom,
                              Insets bars) {
        int l = baseLeft + (bars == null ? 0 : bars.left);
        int t = baseTop + (bars == null ? 0 : bars.top);
        int r = baseRight + (bars == null ? 0 : bars.right);
        int b = baseBottom + (bars == null ? 0 : bars.bottom);
        return new int[]{l, t, r, b};
    }

    /** 便捷：给 Context 拿到 Activity（个别调用点只有 Context）。取不到时返回 null。 */
    static Activity activityOf(Context c) {
        if (c instanceof Activity) return (Activity) c;
        return null;
    }
}
