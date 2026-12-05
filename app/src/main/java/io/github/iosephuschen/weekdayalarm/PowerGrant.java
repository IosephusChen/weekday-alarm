package io.github.iosephuschen.weekdayalarm;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * 关机闹钟的授权入口（v1.27.7）：三条路，按可用性依次探测。
 *
 * <p><b>为什么要三条路</b>：{@code org.codeaurora.permission.POWER_OFF_ALARM} 是 vendor 应用
 * （{@code com.qualcomm.qti.poweroffalarm}）自己定义的 dangerous 权限，但它的 manifest 里
 * <b>没有 {@code android:permissionGroup}</b>。Android 的运行时授权框按「权限组」渲染，
 * 没有组 → 框里没有这一项 → 系统静默返回，不弹框、不授予、也不报错。
 * 于是 {@code requestPermissions()} 这条路在小米 / 澎湃上永远走不通，用户只看到「点了没反应」。
 *
 * <p>2026-12-05 在 Redmi Note 12 Turbo（HyperOS 3.0 / Android 15）上实测确认：
 * {@code pm list permissions -g -d} 把它列在 {@code ungrouped:} 段下。
 *
 * <p><b>三条路分别是什么</b>：
 * <ul>
 *   <li>{@link Mode#SHIZUKU}：设备装了 Shizuku 且服务在跑。它以 shell 身份运行，
 *       而 shell 有 {@code GRANT_RUNTIME_PERMISSIONS}，所以能替我们调 {@code pm grant}。
 *       用户只需在 Shizuku 里给本 App 授权一次。</li>
 *   <li>{@link Mode#ROOT}：设备已 root，{@code su -c pm grant} 等价于 adb。用户点一下就完事。</li>
 *   <li>{@link Mode#ADB}：兜底。把命令显示出来让用户去电脑上跑，永远可用。</li>
 * </ul>
 *
 * <p><b>实测依据</b>（同一台机器，2026-12-05 00:42）：授权之后 App 自己发
 * {@code SET_ALARM}，{@code dumpsys activity broadcasts} 记录
 * {@code caller=…weekdayalarm uid=10308} → {@code DELIVERED +2ms} →
 * {@code PowerOffAlarmBroadcastReceiver}，{@code reason: remote app}，无 Permission Denial。
 * 也就是说「授权拿到 → 广播送达 → vendor 写 RTC」这条链是通的，缺的从来只是授权这一步。
 */
final class PowerGrant {

    /** 三条授权路径。顺序就是探测优先级：能用 Shizuku 就不麻烦用户去开 root。 */
    enum Mode {
        /** 设备装了 Shizuku，且本 App 已获得 Shizuku 授权。 */
        SHIZUKU,
        /** 设备已 root，su 可用。 */
        ROOT,
        /** 都没有：只能把命令给用户，让他自己去电脑上跑。 */
        ADB
    }

    /** 探测结果。{@code available} 为 false 时 {@code reason} 说明为什么这条路走不了。 */
    static final class Probe {
        final Mode mode;
        final boolean available;
        final String reason;

        Probe(Mode mode, boolean available, String reason) {
            this.mode = mode;
            this.available = available;
            this.reason = reason;
        }
    }

    /** 授权结果回调。在主线程回调，调用方可以直接改界面。 */
    interface Callback {
        /**
         * @param ok     true = 权限已授予（调用方应重排一次，把下一次响铃交给 vendor）
         * @param detail 失败原因，成功时为 null
         */
        void onResult(boolean ok, String detail);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private PowerGrant() {}

    // ================= 探测 =================

    /**
     * 三条路各自能不能走。列表顺序固定为 SHIZUKU / ROOT / ADB，界面按这个顺序画。
     *
     * <p>为什么每次都重新探测而不是缓存：Shizuku 服务可能中途被杀、root 授权可能被撤销，
     * 缓存下来的「可用」会在界面上骗人。探测本身很轻（一次 binder ping / 一次 which）。
     */
    static Probe[] probeAll(Context c) {
        return new Probe[]{probeShizuku(c), probeRoot(), probeAdb()};
    }

    /** 当前最该用的那条路：第一个可用的。全都不可用时返回 ADB（它永远可用）。 */
    static Mode preferred(Context c) {
        for (Probe p : probeAll(c)) {
            if (p.available) return p.mode;
        }
        return Mode.ADB;
    }

    static Probe probeShizuku(Context c) {
        if (!installed(c, ShizukuSupport.PACKAGE)) {
            return new Probe(Mode.SHIZUKU, false, "没装 Shizuku");
        }
        if (!ShizukuSupport.binderAlive()) {
            return new Probe(Mode.SHIZUKU, false, "Shizuku 没在运行，先打开它");
        }
        // 装了、服务也在跑，就算「可用」——没授权只是多一步（点授权时由
        // Shizuku.requestPermission 弹它自己的框），不该把整条路判死。
        // 2026-12-05 实测踩到：判死之后 preferred() 永远落到 ADB，
        // 用户根本没机会看到 Shizuku 这条路。
        if (!ShizukuSupport.hasPermission()) {
            return new Probe(Mode.SHIZUKU, true, "还要在 Shizuku 里允许本应用");
        }
        return new Probe(Mode.SHIZUKU, true, null);
    }

    /**
     * root 探测：{@code su -c id} 能不能跑通。
     *
     * <p>不能只看 {@code /system/bin/su} 在不在——很多机器上它存在但被策略拦住，
     * 或者需要用户在弹窗里点允许。真跑一次拿 uid 才作数。
     */
    static Probe probeRoot() {
        String out = exec("su", "-c", "id");
        if (out != null && out.contains("uid=0")) {
            return new Probe(Mode.ROOT, true, null);
        }
        return new Probe(Mode.ROOT, false, "设备没有 root");
    }

    /** ADB 永远可用：它不需要设备上有任何东西，只需要用户有台电脑。 */
    static Probe probeAdb() {
        return new Probe(Mode.ADB, true, null);
    }

    // ================= 执行 =================

    /**
     * 用指定模式授权。结果走 {@code cb}，主线程回调。
     *
     * <p>ADB 模式不会真的执行任何东西（用户得自己去电脑上跑），
     * 调用方应把它当作「已把命令给用户」而不是「授权成功」——所以这里直接回 false，
     * detail 是那句「请按命令在电脑上执行」。
     */
    static void grant(Context c, Mode mode, Callback cb) {
        String pkg = c.getPackageName();
        String perm = PowerOffAlarm.PERMISSION;
        switch (mode) {
            case SHIZUKU:
                // Shizuku 自己的授权（API_V23）必须先拿到，否则后面 transactRemote 会被拒。
                // 没授权时弹它自己的框；用户点完允许，再回来点一次授权即可。
                if (!ShizukuSupport.hasPermission()) {
                    ShizukuSupport.requestPermission();
                    cb.onResult(false, "已向 Shizuku 申请授权，允许后再点一次「授权」");
                    return;
                }
                runAsync(cb, () -> {
                    // 让 Shizuku 以 shell 身份跑 pm grant——和用户在电脑上跑 adb 完全等价。
                    String err = ShizukuSupport.grantRuntimePermission(pkg, perm);
                    return new String[]{checkGranted(c), err};
                });
                break;
            case ROOT:
                runAsync(cb, () -> {
                    String out = exec("su", "-c", "pm grant " + pkg + " " + perm);
                    return new String[]{checkGranted(c), out};
                });
                break;
            case ADB:
            default:
                cb.onResult(false, "需要在电脑上执行：" + PowerOffAlarm.adbCommand(c));
                break;
        }
    }

    /**
     * 权限现在到底授没授上。
     *
     * <p>不用 {@code checkSelfPermission} 直接返回——它在本进程可能被缓存，
     * 而 {@code pm grant} 是另一个进程改的。这里重新问一次 PackageManager。
     */
    static String checkGranted(Context c) {
        try {
            boolean ok = c.checkSelfPermission(PowerOffAlarm.PERMISSION)
                    == PackageManager.PERMISSION_GRANTED;
            return ok ? "ok" : "denied";
        } catch (Throwable t) {
            return "denied";
        }
    }

    /** 在后台线程跑一段会产生 shell 输出的活，再把结论丢回主线程。 */
    private interface Work {
        /** @return [granted 状态, 命令输出] */
        String[] run();
    }

    private static void runAsync(Callback cb, Work work) {
        new Thread(() -> {
            String[] r;
            try {
                r = work.run();
            } catch (Throwable t) {
                r = new String[]{"denied", t.getMessage()};
            }
            final boolean ok = "ok".equals(r[0]);
            final String detail = ok ? null : describeFailure(r[1]);
            MAIN.post(() -> cb.onResult(ok, detail));
        }, "power-grant").start();
    }

    /**
     * 把命令输出翻成一句人话。
     *
     * <p>失败原因就那么几种，逐一给出可操作的提示；认不出来的原样带上输出，
     * 别把真正的报错吞掉——用户拿着它能搜，我拿着它能改。
     */
    static String describeFailure(String output) {
        String out = output == null ? "" : output.trim();
        String low = out.toLowerCase();
        if (low.contains("permission denial") || low.contains("securityexception")) {
            return "系统拒绝了这次授权：" + out;
        }
        if (low.contains("not found") || low.contains("inaccessible")) {
            return "找不到可用的提权通道：" + out;
        }
        if (low.contains("unknown") || low.contains("error")) {
            return "命令执行失败：" + out;
        }
        return out.isEmpty() ? "命令没有返回结果，权限仍未授予" : out;
    }

    // ================= 工具 =================

    /** 跑一条命令并取标准输出（含 stderr，方便看报错）。失败返回 null。 */
    static String exec(String... cmd) {
        Process p = null;
        try {
            p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(line);
                }
            }
            p.waitFor();
            return sb.toString().trim();
        } catch (Throwable t) {
            return null;
        } finally {
            if (p != null) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                    // 已经结束了，销毁失败不影响结果
                }
            }
        }
    }

    static boolean installed(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

}
