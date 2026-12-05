package io.github.iosephuschen.weekdayalarm;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

/**
 * 实验功能页（v1.27.7）：设置 → 更多 → 实验功能。
 *
 * <p><b>为什么单独一页而不塞进设置页</b>：设置页已经三组二十多行，而关机闹钟这件事
 * 在「正常路径」下是零操作（授权一次就再也不管）。放主设置页等于为一次性的事常驻一行，
 * 还挤掉了高频项。收进「实验功能」还顺带说明白了它的性质——依赖 vendor 组件，
 * 机型不支持就没有，不是所有设备都能用的常规功能。
 *
 * <p><b>为什么不叫「高级设置」</b>：那样会招来「把别的高级项也放进来」。
 * 「实验功能」这个词自带「不保证 / 看机型」的含义，符合这一页只有一件事的现实。
 *
 * <p>页内只做一件事：管关机闹钟。状态、开关、三条授权路都在这儿。
 */
public class LabActivity extends AppCompatActivity {

    private TextView tvSupport;
    private TextView tvGrantState;
    private TextView tvArmed;
    private TextView tvMode;
    private SwitchCompat swPowerOff;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lab);
        EdgeToEdge.apply(this, R.id.lab_scroll);

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());

        tvSupport = findViewById(R.id.tv_lab_support);
        tvGrantState = findViewById(R.id.tv_lab_grant_state);
        tvArmed = findViewById(R.id.tv_lab_armed);
        tvMode = findViewById(R.id.tv_lab_mode);
        swPowerOff = findViewById(R.id.sw_lab_power_off);

        View rowPowerOff = findViewById(R.id.row_lab_power_off);
        if (rowPowerOff != null) rowPowerOff.setOnClickListener(v -> togglePowerOff());
        if (swPowerOff != null) {
            // 开关本身不消费点击，整行点击转发过来（与设置页那行同一套做法）
            swPowerOff.setOnCheckedChangeListener(null);
        }

        findViewById(R.id.btn_lab_grant).setOnClickListener(v -> doGrant());
        findViewById(R.id.btn_lab_copy).setOnClickListener(v -> copyCommand());

        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 用户可能去 Shizuku / 系统设置里授权完再回来，每次回来重探一次
        refresh();
    }

    /** 把这一页所有状态重算一遍。探测很轻，每次刷新都重做，不缓存。 */
    private void refresh() {
        boolean supported = PowerOffAlarm.supported(this);
        boolean granted = PowerOffAlarm.granted(this);

        tvSupport.setText(supported
                ? getString(R.string.lab_support_yes)
                : getString(R.string.lab_support_no));

        if (granted) {
            tvGrantState.setText(R.string.lab_grant_yes);
        } else {
            tvGrantState.setText(R.string.lab_grant_no);
        }

        // 开关只在「支持且已授权」时可操作：没授权时点它没有意义（发不出广播）
        boolean canToggle = supported && granted;
        if (swPowerOff != null) {
            swPowerOff.setEnabled(canToggle);
            swPowerOff.setChecked(canToggle && PowerOffAlarm.enabled(this));
        }

        // 已交给 RTC 的时刻。0 = 还没交出去（没闹钟 / 没授权 / 开关关着）
        long armed = Prefs.getPowerOffArmed(this);
        if (armed > 0) {
            java.time.LocalDateTime t = java.time.Instant.ofEpochMilli(armed)
                    .atZone(java.time.ZoneId.systemDefault()).toLocalDateTime();
            tvArmed.setText(getString(R.string.lab_armed_yes,
                    TimeText.monthDay(t.toLocalDate()) + " "
                            + TimeText.clock(t.getHour(), t.getMinute())));
        } else {
            tvArmed.setText(R.string.lab_armed_no);
        }

        // 当前能走哪条授权路。已授权时不显示这条——没有要授的了
        if (granted) {
            tvMode.setText(R.string.lab_mode_granted);
        } else {
            PowerGrant.Mode best = PowerGrant.preferred(this);
            // 把 Shizuku 的两段状态也带上：装了 / 服务活着 / 已授权是三个不同的问题，
            // 只显示「当前可用：ADB」看不出卡在哪一段。诊断时这一行比翻 logcat 快。
            String detail = best == PowerGrant.Mode.SHIZUKU
                    ? "（服务已连接）" : "（" + shizukuDiagnosis() + "）";
            tvMode.setText(getString(R.string.lab_mode_current, modeName(best)) + detail);
        }
    }

    /** 点整行：已授权就在开 / 关之间切；没授权就去授权。 */
    private void togglePowerOff() {
        if (!PowerOffAlarm.supported(this)) return;
        if (!PowerOffAlarm.granted(this)) {
            doGrant();
            return;
        }
        Prefs.setPowerOffEnabled(this, !PowerOffAlarm.enabled(this));
        // 改完立即重排：关掉时 sync() 会把已交给 vendor 的那条 CANCEL 掉
        Reschedule.run(this, this::refresh);
        refresh();
    }

    /**
     * 授权。按 {@link PowerGrant#preferred} 选出来的那条路走：
     * Shizuku / ROOT 直接执行，ADB 则只把命令复制好并提示。
     */
    private void doGrant() {
        if (!PowerOffAlarm.supported(this)) return;
        if (PowerOffAlarm.granted(this)) {
            Toast.makeText(this, R.string.lab_already_granted, Toast.LENGTH_SHORT).show();
            return;
        }
        PowerGrant.Mode mode = PowerGrant.preferred(this);
        if (mode == PowerGrant.Mode.ADB) {
            // ADB 得用户自己去电脑上跑，这里只能把命令送到剪贴板
            copyCommand();
            return;
        }
        PowerGrant.grant(this, mode, (ok, detail) -> {
            if (isFinishing() || isDestroyed()) return;
            if (ok) {
                Prefs.setPowerOffEnabled(this, true);
                Reschedule.run(this, this::refresh);
                Toast.makeText(this, R.string.power_grant_ok, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, detail == null
                        ? getString(R.string.power_grant_failed) : detail,
                        Toast.LENGTH_LONG).show();
            }
            refresh();
        });
    }

    private void copyCommand() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText("pm grant", PowerOffAlarm.adbCommand(this)));
        Toast.makeText(this, R.string.power_grant_copied, Toast.LENGTH_SHORT).show();
    }

    /** Shizuku 卡在哪一段：没装 / 服务没连上 / 没授权。三段分开说，别混成一句。 */
    private String shizukuDiagnosis() {
        if (!PowerGrant.installed(this, ShizukuSupport.PACKAGE)) return "没装 Shizuku";
        if (!ShizukuSupport.binderAlive()) return "Shizuku 服务未连接";
        if (!ShizukuSupport.hasPermission()) return "未在 Shizuku 中授权";
        return "Shizuku 可用";
    }

    private String modeName(PowerGrant.Mode m) {
        switch (m) {
            case SHIZUKU: return "Shizuku";
            case ROOT: return "ROOT";
            default: return "ADB";
        }
    }
}
