package io.github.iosephuschen.weekdayalarm;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

/**
 * 关机闹钟页（v1.27.7 建，当时叫「实验功能」；v1.27.8 改名并换入口）：
 * <b>设置 → 响铃 → 关机闹钟</b>。
 *
 * <p><b>为什么单独一页而不塞进设置页</b>：这一页有状态、开关、三条授权路、诊断信息，
 * 塞进设置页那张卡会把「响铃」这一组撑得没法看。设置页那行只留状态和入口，
 * 真正的操作都在这一页。
 *
 * <p><b>为什么不再叫「实验功能」</b>：v1.27.8 删掉了「更多设置」里那个入口，
 * 这一页只从「响铃 → 关机闹钟」进。既然入口就是关机闹钟、内容也只有关机闹钟，
 * 标题还叫「实验功能」会让人以为里面还有别的。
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
        findViewById(R.id.btn_lab_copy).setOnClickListener(v -> PowerOffAlarm.copyAdbCommand(this));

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
            tvMode.setText(getString(R.string.lab_mode_current, PowerGrant.name(best)) + detail);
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
        // 这里只探一次，结果直接传给 grant()——否则 preferred() 会跑一次 su -c id、
        // grant(ROOT) 再跑一次 su -c pm grant，用户要点两次授权框。
        // 用 preferred(Mode[]) 重载而不是无参版本，就是为了拿到这份探测结果。
        PowerGrant.Probe[] probes = PowerGrant.probeAll(this);
        PowerGrant.Mode mode = PowerGrant.preferred(probes);
        if (mode == PowerGrant.Mode.ADB) {
            // ADB 得用户自己去电脑上跑。不能只把命令塞进剪贴板就完事——
            // 用户不知道为什么要去电脑上跑、跑完会怎样。先弹说明框，框里给复制按钮。
            // 2026-12-05 自查发现：v1.27.8 把说明框随设置页一起删了，实验页这边
            // 只复制命令不解释，等于把「点了没反应」换成了「复制了但不知道干嘛」。
            showGrantGuide(probes, mode);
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


    /**
     * 三条授权路的说明框（v1.27.8 从 SettingsActivity 搬来）。
     *
     * <p>内容分两层：先说「为什么手机上授不了」，再列三条路并标出当前哪条能走。
     * 可用的那条直接给按钮点一下执行；不可用的写明原因，不让人白点。
     *
     * <p>ADB 那条永远是兜底——它不依赖设备上装了什么，只要求用户有台电脑。
     */
    private void showGrantGuide(PowerGrant.Probe[] probes, PowerGrant.Mode best) {
        StringBuilder sb = new StringBuilder();
        sb.append("这条权限由系统里那颗关机闹钟应用定义，但它没有登记权限分组，"
                + "所以系统不会为它弹出授权框——这就是点了开关没反应的原因。\n\n");

        for (PowerGrant.Probe p : probes) {
            sb.append("· ").append(PowerGrant.name(p.mode));
            if (p.available) {
                sb.append("：可用");
                if (p.mode == best) sb.append("（推荐）");
            } else {
                sb.append("：").append(p.reason);
            }
            sb.append('\n');
        }

        sb.append("\n在电脑上执行这条命令：\n").append(PowerOffAlarm.adbCommand(this));

        RoundedDialog.Builder b = new RoundedDialog.Builder(this);
        b.setView(DialogKit.messageView(this,
                getString(R.string.power_grant_title), sb.toString().trim()));
        b.setPositiveButton(getString(R.string.power_grant_copy),
                (d, w) -> PowerOffAlarm.copyAdbCommand(this));
        b.setNegativeButton(getString(R.string.button_not_now), null);
        b.show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // 用户在 Shizuku 的框里还没点，就先退出了：把挂起的回调断掉，
        // 否则它指向已销毁的 Activity（ShizukuSupport 里那个字段是 static）。
        ShizukuSupport.clearPending();
    }

    /** Shizuku 卡在哪一段：没装 / 服务没连上 / 没授权。三段分开说，别混成一句。 */
    private String shizukuDiagnosis() {
        if (!PowerGrant.installed(this, ShizukuSupport.PACKAGE)) return "没装 Shizuku";
        if (!ShizukuSupport.binderAlive()) return "Shizuku 服务未连接";
        if (!ShizukuSupport.hasPermission()) return "未在 Shizuku 中授权";
        return "Shizuku 可用";
    }

}
