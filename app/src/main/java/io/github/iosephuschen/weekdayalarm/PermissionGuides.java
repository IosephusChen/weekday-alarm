package io.github.iosephuschen.weekdayalarm;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

/**
 * 权限请求与「去设置」引导（v0.52.2 从 {@code MainActivity} 拆出，纯搬运）。
 *
 * <p>四件事都属于「系统不让，只能请用户去开」：通知权限、精确闹钟、全屏通知 / 悬浮窗、
 * 应用详情页。它们不碰闹钟数据，也不改界面状态，和主界面的业务逻辑没有耦合，
 * 放在同一个类里比散在 900 行的 Activity 中更容易一次改全。
 */
final class PermissionGuides {

    private PermissionGuides() {
    }

    /**
     * 跳「自启动 / 后台运行」白名单（v0.58.0）。
     *
     * <p>它不是 Android 权限，没有标准 API 能读状态，也没有标准入口——各厂商自己藏了一个页面。
     * 这里按常见 ROM 依次尝试，全都不认（原生 / 三星等）就退回应用详情页。
     *
     * <p>为什么值得为它写一坨硬编码：小米 / 澎湃默认不给侧载应用自启动，而它影响
     * <b>开机后能否收到 {@code BOOT_COMPLETED} 重新排程</b>——没开的话，重启手机后
     * 闹钟不会自动恢复，用户只看到「闹钟没了」却看不出原因。
     *
     * <p>2026-12-05 修正：原来这里写「App 被划掉后闹钟到点广播直接被丢弃」——错。
     * 排程走 {@code AlarmManager.setAlarmClock}，由系统直接派发 {@code PendingIntent}，
     * 不经过 App 进程，划掉 App 照样响（用户实测确认）。
     */
    static void openAutoStart(Activity activity) {
        String[][] candidates = {
                {"com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity"},
                {"com.huawei.systemmanager",
                        "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
                {"com.hihonor.systemmanager",
                        "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
                {"com.coloros.safecenter",
                        "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
                {"com.oppo.safe",
                        "com.oppo.safe.permission.startup.StartupAppListActivity"},
                {"com.vivo.permissionmanager",
                        "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
                {"com.iqoo.secure",
                        "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"},
        };
        for (String[] c : candidates) {
            try {
                Intent i = new Intent().setComponent(new ComponentName(c[0], c[1]));
                if (activity.getPackageManager().resolveActivity(i, 0) != null) {
                    activity.startActivity(i);
                    return;
                }
            } catch (Exception ignore) {
                // 换下一个候选
            }
        }
        Toast.makeText(activity, "这台机器没有可直达的自启动页，请到「应用管理 → 打工人闹钟」里找",
                Toast.LENGTH_LONG).show();
        openAppDetails(activity);
    }

    /**
     * 跳「后台弹出界面」（v0.58.1）。
     *
     * <p>为什么用它替掉原来的「锁屏时弹出闹钟」：真机验证发现两者联动——
     * 开「后台弹出界面」会连带开启全屏通知，反过来不成立。所以这一项覆盖得更全，
     * 引导里只留一个入口就够了。
     *
     * <p>它不是标准权限：小米 / 澎湃把它藏在「应用管理 → 其他权限」里，只能拼 intent
     * 定位到本应用的权限编辑页；认不出来就退回全屏通知设置，再不行交给调用方兜底。
     *
     * @return true 表示已经成功跳转
     */
    static boolean openBackgroundPopup(Activity activity) {
        try {
            Intent i = new Intent("miui.intent.action.APP_PERM_EDITOR")
                    .setClassName("com.miui.securitycenter",
                            "com.miui.permcenter.permissions.PermissionsEditorActivity")
                    .putExtra("extra_pkgname", activity.getPackageName());
            if (activity.getPackageManager().resolveActivity(i, 0) != null) {
                activity.startActivity(i);
                return true;
            }
        } catch (Exception ignore) {
            // 换下一个入口
        }
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                activity.startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                        .setData(Uri.parse("package:" + activity.getPackageName())));
                return true;
            }
        } catch (Exception ignore) {
            // 落到调用方兜底
        }
        return false;
    }

    /**
     * 通知权限请求用的 requestCode。全 App 只有这一个值——回调里必须靠它分辨，
     * 否则会把别处的权限结果一起吃掉。
     */
    static final int REQUEST_NOTIFICATION = 1;

    /**
     * Android 13+ 的通知权限。未授予时静默请求，不解释——系统弹窗自带说明。
     *
     * @return true = 真弹了框，调用方要等 {@link Activity#onRequestPermissionsResult}；
     *         false = 没弹（已授权，或 Android 12 及以下根本没这个权限），调用方该当场把话说完。
     *         <p>2026-11-09 加返回值（A5）：原来靠调用方自己复刻「SDK≥33 且未授权」去猜弹没弹，
     *         两处条件一旦写岔，就会出现「以为弹了其实没弹」，那句话永远不说。
     */
    static boolean requestNotification(Activity activity) {
        if (Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(activity,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATION);
                return true;
            }
        }
        return false;
    }

    /**
     * 通知这条路通不通：权限给了，且系统里的通知总开关也没关。
     *
     * <p>2026-11-09 从 {@code GuideActivity} 搬过来（原来那份是 private 实例方法）：引导页说完
     * 「会响」、首页接手说同一句话，两处必须问同一个问题。{@code GuideActivity.canNotify()}
     * 现在只是转调这里，判据只有这一份实现。
     */
    static boolean canNotify(Context context) {
        boolean granted = Build.VERSION.SDK_INT < 33
                || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    /** 保存后提醒一句「通知没开」——不弹权限框，避免打断用户当前操作。 */
    static void warnIfNotificationOff(Activity activity) {
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(activity, "建议在系统设置里允许本应用发送通知，否则提醒可能不显示",
                    Toast.LENGTH_LONG).show();
        }
    }

    /**
     * 弹窗权限引导：全屏通知 / 悬浮窗未开启时，对话框说明需要哪些设置。
     * 三个出口：去设置（打开应用详情页）/ 我已开启（不再提示）/ 暂不（下次保存再问）。
     */
    static void showPopupGuideIfNeeded(Activity activity) {
        if (Prefs.isPopupGuided(activity)) return;
        boolean needFsi = !ScheduleManager.canUseFullScreenIntent(activity);
        boolean needOverlay = !Settings.canDrawOverlays(activity);
        if (!needFsi && !needOverlay) return;

        StringBuilder sb = new StringBuilder();
        sb.append("要让闹钟响铃时自动弹出操作界面（包括正在使用手机时），请在系统设置里为本应用开启：\n");
        if (needFsi) {
            sb.append("\n· 通知 → 全屏通知");
        }
        sb.append("\n· 后台弹出界面（小米 / 红米 / HyperOS 必开）");
        if (needOverlay) {
            sb.append("\n· 显示悬浮窗（可选，开启后使用手机时也能直接弹出）");
        }
        sb.append("\n\n以上都不开也能响铃，只是需要下拉通知栏点通知来操作。");
        View view = DialogKit.messageView(activity, "开启自动弹出权限", sb.toString());
        RoundedDialog.Builder b = new RoundedDialog.Builder(activity);
        b.setView(view);
        b.setPositiveButton(activity.getString(R.string.button_go_settings), (d, w) -> openAppDetails(activity));
        b.setNeutralButton(activity.getString(R.string.button_opened), (d, w) -> Prefs.setPopupGuided(activity, true));
        b.setNegativeButton(activity.getString(R.string.button_not_now), null);
        b.show();
    }

    /** 打开本应用的系统设置详情页。 */
    static void openAppDetails(Activity activity) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(i);
        } catch (Exception ignore) {
        }
    }

    /** 引导用户去系统设置开启「闹钟和提醒」权限（Android 12+）。 */
    static void requestExactAlarm(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
            i.setData(Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(i);
        } catch (Exception e) {
            openAppDetails(activity);
        }
    }
}
