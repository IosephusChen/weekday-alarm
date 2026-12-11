package io.github.iosephuschen.weekdayalarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

/**
 * 广播里「改完 Prefs 之后」的收尾：界面立刻刷新 + 后台重排 + 主线程刷组件（2026-12-12 抽出一处）。
 *
 * <p>原来 {@link BedtimeReceiver} 的「明天请假」与 {@link PreNoticeReceiver} 的「这次不响」
 * 各抄了一遍同样的十几行，连注释都是同一段话的两个副本。两份时序一旦分头改，就会出一个
 * 「点请假当场变、点这次不响要退出去再进来」的偏差——这类不一致没有测试盯着。
 *
 * <p>时序是有原因的，不是随手写的：
 * <ol>
 *   <li>先发 {@link UiRefresh}：界面读的是 Prefs，改完就该变，不必等重排；</li>
 *   <li>重排放后台线程：上百次 IPC 不能占广播主线程（10 秒上限）；</li>
 *   <li>刷组件甩回主线程：AGP9 的 ThreadConstraint 要求
 *       {@code AppWidgetManager.updateAppWidget} 在主线程。</li>
 * </ol>
 *
 * <p>重排失败不影响已经写好的状态：实例与通知该撤的已撤、跳过标记已记，下一次重排仍会认。
 * 所以这里吞掉异常，不往上抛给广播框架。
 */
final class AsyncReschedule {

    private AsyncReschedule() {
    }

    /**
     * 在广播回调里调用：自己 {@code goAsync()}，后台重排，主线程刷组件。
     *
     * @param owner      广播接收者，用来取 {@link BroadcastReceiver#goAsync()}；
     *                   测试里直接 new 出来调用时它会返回 null，这里按 null 处理
     * @param ctx        广播带来的 Context
     * @param threadName 后台线程名，排障时 {@code dumpsys} 里能认出是哪条路径
     */
    static void afterPrefsChanged(BroadcastReceiver owner, Context ctx, String threadName) {
        final BroadcastReceiver.PendingResult pending = owner.goAsync();
        final Context app = ctx.getApplicationContext();
        new Thread(() -> {
            try {
                ScheduleManager.rescheduleAll(app);
                new Handler(Looper.getMainLooper()).post(() -> Widgets.updateAll(app));
            } catch (Throwable ignore) {
            } finally {
                if (pending != null) pending.finish();   // 直接调用（测试）时为 null
            }
        }, threadName).start();
    }
}
