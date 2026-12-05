package io.github.iosephuschen.weekdayalarm;

import android.content.pm.PackageManager;

import rikka.shizuku.Shizuku;
import rikka.shizuku.SystemServiceHelper;

/**
 * Shizuku 的薄封装（v1.27.7）：只做「探测 + 借 shell 身份调 pm grant」两件事。
 *
 * <p><b>2026-12-05 真机踩过的四个坑，按顺序记</b>（每一条都花了一轮才找到）：
 *
 * <ol>
 *   <li><b>provider 的 permission 必须是 {@code INTERACT_ACROSS_USERS_FULL}</b>。
 *       写成 {@code moe.shizuku.manager.permission.API_V23} 时 Shizuku 推不进 binder，
 *       {@code pingBinder()} 恒 false，界面一直显示「Shizuku 没在运行」。
 *       见 {@code AndroidManifest.xml} 里那段注释。</li>
 *   <li><b>必须注册 {@link Shizuku#addBinderReceivedListenerSticky}</b>。
 *       binder 是 Shizuku 进程异步推进来的，不注册就永远是 null——
 *       光把 provider 写进 manifest 不够。这是本类 {@link #init} 存在的理由。</li>
 *   <li><b>不能用反射调 {@code IPackageManager.grantRuntimePermission}</b>。
 *       它在 Android 的隐藏 API 黑名单里（logcat: {@code max-target-r, reflection, denied}），
 *       targetSdk 37 下直接被拒。必须走 {@link ShizukuBinderWrapper}——
 *       那是把调用转发给 Shizuku 进程，绕开本进程的隐藏 API 限制。</li>
 *   <li><b>{@code Shizuku.newProcess} 从 13.1.1 起已废弃</b>，官方要求用 UserService。
 *       本项目只需要「授一个权限」这一件事，用 {@link ShizukuBinderWrapper} 就够了，
 *       不必引 UserService（那要额外写 AIDL 桩）。</li>
 * </ol>
 *
 * <p>官方写法见 <a href="https://github.com/RikkaApps/Shizuku-API">Shizuku-API README</a>：
 * <pre>
 * Shizuku.addBinderReceivedListenerSticky(() -&gt; {
 *     if (Shizuku.checkSelfPermission() != PERMISSION_GRANTED) {
 *         Shizuku.requestPermission(1000);
 *         return;
 *     }
 *     IPackageManager pm = IPackageManager.Stub.asInterface(
 *         new ShizukuBinderWrapper(SystemServiceHelper.getSystemService("package")));
 * });
 * </pre>
 */
final class ShizukuSupport {

    /** Shizuku 自己的包名。Sui 是 Magisk 模块，包名不同，这里只认 Shizuku 本体。 */
    static final String PACKAGE = "moe.shizuku.privileged.api";

    /** 授权请求的 requestCode。Shizuku 用它回调 {@code OnRequestPermissionResultListener}。 */
    static final int REQUEST_CODE = 1001;

    /** binder 到了没有。由 {@link #init} 里注册的 sticky listener 置位。 */
    private static volatile boolean binderReady;

    private ShizukuSupport() {}

    /**
     * 进程启动时调一次：注册 binder listener 并申请 Shizuku 授权。
     *
     * <p>为什么必须调：binder 由 Shizuku 进程异步推给我们的 provider，
     * 不注册 listener 就永远拿不到。{@code Sticky} 版本的好处是——
     * 如果 binder 在我们注册之前就已经到了，它会立刻回调一次，不会漏。
     *
     * <p>为什么放在 {@link App#onCreate}：binder 来得早，用户点「授权」时通常已经就绪；
     * 放 Activity 里每次进页面都要重注册，还得管反注册。
     */
    static void init() {
        try {
            Shizuku.addBinderReceivedListenerSticky(() -> binderReady = true);
            Shizuku.addBinderDeadListener(() -> binderReady = false);
            // 用户在 Shizuku 的框里点「允许 / 拒绝」后，结果从这里回来。
            // 不注册的话 requestPermission() 发出去就没了下文——界面停在「未授权」，
            // 用户以为没生效，只能再点一次（2026-12-05 自查发现的）。
            Shizuku.addRequestPermissionResultListener((code, grantResult) -> {
                if (code != REQUEST_CODE) return;
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    // 授权拿到了，通知界面可以继续走「真授权」那一步
                    notifyPermissionGranted();
                }
            });
        } catch (Throwable ignored) {
            // 没装 Shizuku 时这些注册不抛，但保险起见
        }
    }

    /** 授权结果回调。界面注册它来接着走下一步，不用让用户再点一次。 */
    interface OnGranted {
        void onGranted();
    }

    private static volatile OnGranted pending;

    /** 界面在点「授权」前注册，拿到结果后自动清掉（只回调一次）。 */
    static void awaitPermission(OnGranted cb) {
        pending = cb;
    }

    /**
     * 界面销毁时清掉挂起的回调（v1.27.7）。
     *
     * <p>不清的话：用户点「授权」→ 直接退出 App → 下次进来 Shizuku 才返回结果，
     * 那个回调指向的是已经销毁的 Activity，轻则白跑一次授权，重则 NPE。
     * static 字段的生命周期比 Activity 长，必须手动断。
     */
    static void clearPending() {
        pending = null;
    }

    private static void notifyPermissionGranted() {
        OnGranted cb = pending;
        pending = null;
        if (cb != null) cb.onGranted();
    }

    /**
     * Shizuku 服务活着吗。
     *
     * <p>三个条件都要：listener 已回调（binder 到手）、{@code pingBinder()} 通。
     * 只看 {@code pingBinder()} 会在 binder 还没到时误判——它内部读的就是同一个 static 字段。
     */
    static boolean binderAlive() {
        try {
            return binderReady && Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    /** 本 App 有没有拿到 Shizuku 的授权（Shizuku 自己的权限，不是 POWER_OFF_ALARM）。 */
    static boolean hasPermission() {
        try {
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 向 Shizuku 申请它自己的权限。它会弹它自己的框，结果走 listener。 */
    static void requestPermission() {
        try {
            Shizuku.requestPermission(REQUEST_CODE);
        } catch (Throwable ignored) {
            // 没装 / 服务没跑：调用方已用 probe 挡在前面，这里失败不额外处理
        }
    }

    /**
     * 借 shell 身份执行 {@code pm grant <pkg> <perm>}。
     *
     * <p><b>为什么反射 {@code newProcess}</b>：它是 {@code rikka.shizuku.Shizuku} 的私有方法，
     * 而那个类<b>在我们自己的 APK 里</b>——不是 Android framework 的接口，
     * 所以不受 hidden API 策略管辖（对比：直接反射 {@code IPackageManager.grantRuntimePermission}
     * 会被 logcat 记 {@code max-target-r, reflection, denied} 而拒绝）。
     *
     * <p><b>为什么不用官方推荐的 IPackageManager + ShizukuBinderWrapper</b>：
     * 那需要完整的 {@code IPackageManager.aidl} 桩。自己写只声明一个方法的话，
     * AIDL 生成的 transaction code 是 1，而真实接口里它在第几百位，必然对不上。
     * 本项目只需要「授一个权限」，为它引入整份 AIDL 不划算。
     *
     * <p><b>为什么之前调不通</b>：{@code newProcess} 内部走 {@code requireService()}，
     * binder 为 null 时直接抛 {@code IllegalStateException: binder haven't been received}。
     * 2026-12-05 补上 {@link #init} 的 listener 之后才有 binder。
     *
     * @return 出错时是异常描述；成功返回 null
     */
    static String grantRuntimePermission(String pkg, String perm) {
        // 用绝对路径 + 把 stderr 也收进来：Shizuku 的 sh 环境比 adb 干净，
        // PATH 里可能没有 /system/bin，直接写 pm 会「exit 0 但什么都没做」。
        String command = "/system/bin/pm grant " + pkg + " " + perm + " 2>&1";
        try {
            java.lang.reflect.Method m = Shizuku.class.getDeclaredMethod(
                    "newProcess",
                    String[].class, String[].class, String.class);
            m.setAccessible(true);
            // newProcess 的第一个参数是 argv 数组，不是一整条命令字符串。
            // 直接传 {"pm grant x y"} 会被当成可执行文件名去找，报 error=2 No such file。
            // 2026-12-05 实测踩到，logcat: Cannot run program "pm grant ..."。
            Process p = (Process) m.invoke(null,
                    new String[]{"sh", "-c", command}, null, null);
            if (p == null) return "newProcess 返回 null";

            StringBuilder out = new StringBuilder();
            try (java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(
                            new java.io.SequenceInputStream(
                                    p.getInputStream(), p.getErrorStream())))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (out.length() > 0) out.append('\n');
                    out.append(line);
                }
            }
            int code = p.waitFor();
            String text = out.toString().trim();
            // pm grant 成功时静默无输出；有输出基本就是错误
            if (code != 0 || !text.isEmpty()) {
                return "exit=" + code + (text.isEmpty() ? "" : " " + text);
            }
            return null;
        } catch (Throwable t) {
            // InvocationTargetException 把真正的原因包在 cause 里，
            // 只打外层等于什么都没说（2026-12-05 踩过）。
            Throwable cause = t instanceof java.lang.reflect.InvocationTargetException
                    && t.getCause() != null ? t.getCause() : t;
            return cause.getClass().getSimpleName() + ": " + cause.getMessage();
        }
    }
}
