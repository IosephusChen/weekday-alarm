package io.github.iosephuschen.weekdayalarm;

import android.os.Parcel;

import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;
import rikka.shizuku.SystemServiceHelper;

/**
 * Shizuku 的薄封装（v1.27.7）：只做「探测 + 借 shell 身份调 pm grant」两件事。
 *
 * <p><b>为什么不直接跑 shell</b>：Shizuku v13 的 {@code newProcess} 是 private 的，
 * 公开 API 里没有「执行任意命令」这一条。能用的正路是
 * {@link SystemServiceHelper#getSystemService} 拿到 {@code package} 服务的 binder，
 * 再用 {@link Shizuku#transactRemote} 以 shell 身份调用它的 {@code grantRuntimePermission}。
 *
 * <p><b>为什么要反射拿 IPackageManager</b>：那是一个 hidden 接口，本仓库不引 AIDL 桩
 * （见 {@code app/build.gradle} 无 aidl 配置）。用 {@code IBinder.queryLocalInterface} 的
 * 代理方式太重，而 {@code transactRemote} 只要求「知道 transaction code」——
 * {@link SystemServiceHelper#getTransactionCode} 就是为这个准备的，它按方法名反查，
 * 所以系统升级导致 code 变化时它自己会重新解析，不会像写死常量那样静默失效。
 */
final class ShizukuSupport {

    /** Shizuku 自己的包名。它不一定叫这个（Suí 是 fork），但探测时先认这个。 */
    static final String PACKAGE = "moe.shizuku.privileged.api";

    private ShizukuSupport() {}

    /** Shizuku 服务活着吗。{@code pingBinder} 会抛异常（没装 / 没启动），统一吞成 false。 */
    static boolean binderAlive() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    /** 本 App 有没有拿到 Shizuku 的授权（这是 Shizuku 自己的权限，不是 POWER_OFF_ALARM）。 */
    static boolean hasPermission() {
        try {
            return Shizuku.checkSelfPermission() == 0; // 0 = PERMISSION_GRANTED
        } catch (Throwable t) {
            return false;
        }
    }

    /** 向 Shizuku 申请它自己的权限。它会弹它自己的框，结果走 Shizuku 的 listener。 */
    static void requestPermission() {
        try {
            Shizuku.requestPermission(0);
        } catch (Throwable ignored) {
            // 没装 / 服务没跑：调用方已经用 probe 挡在前面了，这里失败不额外处理
        }
    }

    /**
     * 借 shell 身份执行 {@code pm grant <pkg> <perm>}。
     *
     * <p>等价于 adb 里那条命令。成功与否不看返回的 Parcel（它只带一个 void），
     * 由调用方 {@link PowerGrant#checkGranted} 复查真实状态——那是唯一可信的判据。
     *
     * @return 出错时是异常描述；正常返回 null
     */
    static String grantRuntimePermission(String pkg, String perm) {
        try {
            // 1. 拿 package 服务的 binder（这个 binder 是本进程的，权限不够）
            android.os.IBinder pm = SystemServiceHelper.getSystemService("package");
            if (pm == null) return "拿不到 package 服务";

            // 2. 反查 grantRuntimePermission 的 transaction code
            Integer code = SystemServiceHelper.getTransactionCode(
                    "android.content.pm.IPackageManager",
                    "grantRuntimePermission(java.lang.String,java.lang.String,int)");
            if (code == null) return "查不到 grantRuntimePermission 的 transaction code";

            // 3. 拼参数。顺序必须与 AIDL 声明一致：包名、权限名、userId
            Parcel data = Parcel.obtain();
            Parcel reply = Parcel.obtain();
            try {
                data.writeInterfaceToken("android.content.pm.IPackageManager");
                data.writeString(pkg);
                data.writeString(perm);
                data.writeInt(0); // UserHandle.USER_SYSTEM

                // 4. transactRemote 会把这个调用转发到 Shizuku 服务进程（shell 身份）执行
                Shizuku.transactRemote(data, reply, code);
                return null;
            } finally {
                data.recycle();
                reply.recycle();
            }
        } catch (Throwable t) {
            return t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    /**
     * 备用路径：{@code IPackageManager} 的接口名在不同 ROM 上偶有差异
     * （个别机型写成 {@code android.content.pm.IPackageManager$Stub}）。
     * 主路径失败时用这个再试一次，仍然是反查 code，不写死数字。
     */
    static String grantRuntimePermissionAlt(String pkg, String perm) {
        for (String iface : new String[]{
                "android.content.pm.IPackageManager$Stub",
                "com.android.server.pm.IPackageManager"}) {
            try {
                Integer code = SystemServiceHelper.getTransactionCode(iface,
                        "grantRuntimePermission(java.lang.String,java.lang.String,int)");
                if (code == null) continue;
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(iface);
                    data.writeString(pkg);
                    data.writeString(perm);
                    data.writeInt(0);
                    Shizuku.transactRemote(data, reply, code);
                    return null;
                } finally {
                    data.recycle();
                    reply.recycle();
                }
            } catch (Throwable t) {
                // 换下一个接口名
            }
        }
        return "所有 IPackageManager 接口名都试过了，均失败";
    }

    /**
     * 反射调 {@code IPackageManager} 的兜底（2026-12 保留，正常情况下用不到）。
     *
     * <p>为什么留着：{@code transactRemote} 依赖 transaction code 反查，而反查本身
     * 也要读 AIDL 元数据；个别加固 ROM 上那套元数据被裁过。反射走的是正常接口调用，
     * 不依赖 code，代价是多一层 wrapper。两条路都失败才真的没救。
     */
    static String grantViaReflection(String pkg, String perm) {
        try {
            Class<?> stub = Class.forName("android.content.pm.IPackageManager$Stub");
            Method asInterface = stub.getMethod("asInterface", android.os.IBinder.class);
            Object pm = asInterface.invoke(null,
                    new rikka.shizuku.ShizukuBinderWrapper(
                            SystemServiceHelper.getSystemService("package")));
            Method grant = pm.getClass().getMethod("grantRuntimePermission",
                    String.class, String.class, int.class);
            grant.invoke(pm, pkg, perm, 0);
            return null;
        } catch (Throwable t) {
            return t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }
}
