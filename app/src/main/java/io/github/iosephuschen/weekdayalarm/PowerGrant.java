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
        return preferred(probeAll(c));
    }

    /**
     * 从已有的探测结果里挑第一条可用的（v1.27.7）。
     *
     * <p>为什么单独留一个重载：{@link #probeRoot} 会真跑一次 {@code su -c id}，
     * 在有 root 的设备上那可能弹一次授权框。调用方如果先 {@code probeAll} 拿结果、
     * 再调无参 {@code preferred}，就等于探测两遍、弹两次框。
     * 2026-12-05 自查发现 SettingsActivity 正是这么写的。
     */
    static Mode preferred(Probe[] probes) {
        for (Probe p : probes) {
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
     * root 探测（v1.27.7 重写）：<b>不执行 su</b>，只判断有没有 su 可执行文件。
     *
     * <p><b>为什么改成不执行</b>：原来的写法是 {@code su -c id} 真跑一次。
     * 但这一步发生在「进页面 / 点授权」时，而 su 首次执行会弹授权框——
     * 用户在探测阶段看到的那个框，他还没意识到是干什么的，很容易不点或点慢，
     * 3 秒超时一到就被判「没有 root」，ROOT 这条路在本次进程里彻底消失。
     *
     * <p>现在的判据：{@code which su} 能不能找到。找不到 = 肯定没有；
     * 找到了 = 可能有，真正执行时再让 su 自己弹框——那时候用户已经明确点了「授权」，
     * 他知道自己在干什么，而且 {@link #GRANT_TIMEOUT_MS} 给了他 20 秒。
     *
     * <p>代价：没有 root 但装了 su 的机器（如某些第三方 su 残留）会显示「ROOT 可用」，
     * 点下去才失败。这比「有 root 却永远显示不可用」好——后者用户完全没救。
     */
    /**
     * root 探测结果的缓存（v1.27.7）。
     *
     * <p>为什么缓存：{@code which su} 虽然不弹框，但每次进页面都要 fork 一个 sh，
     * 而 {@code probeAll} 在设置页弹框和实验页刷新时都会调。缓存省掉这些 fork。
     *
     * <p>为什么可以缓存：root 能力在一个进程生命周期里不会变。用户中途去装 Magisk
     * 的情况极少，真发生了重启 App 就重探。
     */
    private static volatile Probe rootCache;

    static Probe probeRoot() {
        Probe cached = rootCache;
        if (cached != null) return cached;
        // which su 不弹授权框、不阻塞，可以在探测阶段放心跑
        String out = exec("/system/bin/sh", "-c", "which su 2>/dev/null || echo none");
        Probe p = (out != null && !out.trim().isEmpty() && !out.contains("none"))
                ? new Probe(Mode.ROOT, true, null)
                : new Probe(Mode.ROOT, false, "设备没有 root");
        rootCache = p;
        return p;
    }

    /**
     * 模式的中文名（v1.27.7）。
     *
     * <p>为什么收在这里：设置页的说明框和实验功能页都要显示这三个名字，
     * 各写一份的话改一处漏一处，用户会看到同一个模式两个叫法。
     */
    static String name(Mode m) {
        switch (m) {
            case SHIZUKU: return "Shizuku";
            case ROOT: return "ROOT";
            default: return "ADB";
        }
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
                // Shizuku 自己的授权（API_V23）必须先拿到，否则 newProcess 会被拒。
                // 没授权时弹它自己的框，并在拿到结果后自动接着走——用户只需点一次。
                if (!ShizukuSupport.hasPermission()) {
                    ShizukuSupport.awaitPermission(() -> grant(c, Mode.SHIZUKU, cb));
                    ShizukuSupport.requestPermission();
                    cb.onResult(false, "已在 Shizuku 里申请授权，允许后会自动继续");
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
                    // 用 GRANT_TIMEOUT_MS 而不是探测那个 3 秒：用户点了按钮在等结果，
                    // su 首次会弹授权框，3 秒不够他点完。
                    String out = execWithTimeout(GRANT_TIMEOUT_MS,
                            "su", "-c", "pm grant " + pkg + " " + perm);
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

    /**
     * 探测超时（v1.27.7）：只用于 {@code su -c id} 这种「问一下有没有 root」的场景。
     *
     * <p>为什么短：探测发生在进页面时，用户没打算等。3 秒还没回来说明 su 在等授权，
     * 这时候判「没有 root」比让界面卡着好——用户真授权了，下次进来就对了（缓存会被清，见下）。
     */
    private static final long PROBE_TIMEOUT_MS = 3000;

    /**
     * 执行超时（v1.27.7）：用于真正执行 {@code pm grant} 的场景。
     *
     * <p>为什么比探测长得多：这一步用户是<b>明确点了「授权」按钮</b>的，
     * 他在等结果，不是路过。而 {@code su} 首次执行会弹授权框，
     * 用户看清、点「允许」通常要 5–10 秒。3 秒的探测超时在这里会误杀——
     * 用户刚点完允许，我们这边已经放弃了。
     *
     * <p>20 秒是留够的：即使手慢也点完了；真卡死也不至于让界面转圈半分钟。
     */
    private static final long GRANT_TIMEOUT_MS = 20000;

    /** 跑一条命令并取标准输出（含 stderr）。用探测超时（短）。失败返回 null。 */
    static String exec(String... cmd) {
        return execWithTimeout(PROBE_TIMEOUT_MS, cmd);
    }

    /** 跑一条命令，指定超时。超时或失败返回 null。 */
    static String execWithTimeout(long timeoutMs, String... cmd) {
        Process p = null;
        try {
            p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            final Process proc = p;
            StringBuilder sb = new StringBuilder();
            // 读放在子线程，主线程只等超时——读和 waitFor 都在主线程的话，
            // 命令不输出又不停住时，readLine 会一直阻塞，超时判据根本轮不到执行。
            Thread reader = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        synchronized (sb) {
                            if (sb.length() > 0) sb.append('\n');
                            sb.append(line);
                        }
                    }
                } catch (Throwable ignored) {
                    // 进程被 destroy 时读会抛，正常情况
                }
            }, "power-grant-exec");
            reader.setDaemon(true);
            reader.start();

            if (!p.waitFor(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                return null; // 超时：当这条命令不可用
            }
            reader.join(200);
            synchronized (sb) {
                return sb.toString().trim();
            }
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
