package io.github.iosephuschen.weekdayalarm;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 「关于」页（v0.87.1）。
 *
 * <p>1.0 前补的门面。原来设置页底部只有一行「版本 x.y.z (code)」——没有作者、没有源码、
 * 没有许可、没有反馈入口。开源项目缺这些，别人想报问题都不知道去哪。
 *
 * <p>更要紧的是<b>免责声明</b>：闹钟类应用的实际响铃取决于系统后台策略、厂商省电设置、
 * 权限是否被撤销，这些都不由本应用控制。不写清楚，等于默认承诺「一定响」——
 * 而闹钟恰恰是「响不了会误事」的那类工具。
 *
 * <p>页面只有五行：源代码 / 许可协议 / 免责声明 / 隐私说明 / 导出崩溃日志。
 * 前两行给出处，中间两行给边界，最后一行给反馈通道。全是长文本的都用对话框展示，
 * 不塞进这一页——关于页的作用是「列清单」，不是「读长文」。
 */
public class AboutActivity extends AppCompatActivity {

    /** 源码地址：仓库还没推，但地址是先定好的（见交接文档）。 */
    private static final String SOURCE_URL = "https://github.com/IosephusChen/weekday-alarm";

    /**
     * 进来就拉起「导出崩溃日志」（v1.0.1）。
     *
     * <p>主页那条「上次运行崩溃过」的提示条点进来时带这个 extra。带 extra 而不是让主页
     * 自己做导出：导出要走系统文件选择器，{@code CreateDocument} 的结果必须回到注册它的
     * Activity，而这套东西现成就在本页。
     */
    public static final String EXTRA_EXPORT_CRASH = "export_crash";

    /** 待写入的崩溃日志内容；用户选完保存位置后由回调取用。 */
    private String pendingCrash;

    private ActivityResultLauncher<String> crashExport;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);
        EdgeToEdge.apply(this, R.id.about_root);

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());

        bindVersion();
        bindRows();
        refreshUpdateLabel();
        if (BuildConfig.DEBUG) appendIslandDiagnostics();

        // 必须在 STARTED 之前注册，这是 ActivityResult API 的硬性要求（onCreate 里即可）
        crashExport = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("text/plain"), uri -> {
                    if (uri == null || pendingCrash == null) return;
                    writeCrash(uri);
                });

        // 从主页提示条进来的，直接把文件选择器拉起来，省掉再点一次「导出崩溃日志」
        if (getIntent().getBooleanExtra(EXTRA_EXPORT_CRASH, false)) exportCrash();
    }

    private void bindVersion() {
        TextView v = findViewById(R.id.tv_version);
        try {
            android.content.pm.PackageInfo pi = getPackageManager()
                    .getPackageInfo(getPackageName(), 0);
            // 用 Compat 版本：PackageInfo.getLongVersionCode 要 API 28，本项目 minSdk 26
            v.setText("v" + pi.versionName + " ("
                    + androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(pi) + ")");
        } catch (Exception e) {
            v.setText("v—");
        }
    }

    /**
     * debug 包专用：关于页底部贴一份「超级岛自检」。
     *
     * <p>2026-12-24：真机测试时手机没法连 adb（用户在正常用手机），只能靠截图读：
     * 协议版本、canPostPromotedNotifications、当前通知的 promotable / promoted、
     * 小米的 canShowFocus。release 包不显示。
     */
    private void appendIslandDiagnostics() {
        android.view.ViewGroup scroll = null;
        android.view.View root = findViewById(R.id.about_root);
        if (root instanceof android.view.ViewGroup) scroll = (android.view.ViewGroup) root;
        if (scroll == null || scroll.getChildCount() == 0
                || !(scroll.getChildAt(0) instanceof android.widget.LinearLayout)) return;
        android.widget.LinearLayout box = (android.widget.LinearLayout) scroll.getChildAt(0);

        TextView tv = new TextView(this);
        tv.setText(IslandNotice.diagnostics(this));
        tv.setTextSize(12);
        tv.setTextColor(0xFF333333);
        tv.setPadding(0, 48, 0, 0);
        tv.setTextIsSelectable(true);
        box.addView(tv);

        TextView open = new TextView(this);
        open.setText("打开「实时动态」设置");
        open.setTextSize(14);
        open.setPadding(0, 24, 0, 0);
        open.setTextColor(0xFF6750A4);
        open.setOnClickListener(v -> openPromotionSettings());
        box.addView(open);
    }

    @android.annotation.SuppressLint("InlinedApi") // debug 自检入口，常量是 API 36+ 的
    private void openPromotionSettings() {
        try {
            Intent i = new Intent(android.provider.Settings
                    .ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS);
            i.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "打不开实时动态设置：" + e.getClass().getSimpleName(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void bindRows() {
        findViewById(R.id.row_check_update).setOnClickListener(v -> checkUpdate());
        findViewById(R.id.row_source).setOnClickListener(v -> openSource());
        // 这三条走 showSections（2026-11-10，C5）：正文都是三段，抬头在 *_heads 里，
        // 顺序与 body 的 \n\n 拆段一一对应。以前三段全是 13sp 灰字，读不出重点。
        findViewById(R.id.row_license).setOnClickListener(v ->
                DialogKit.showSections(this, getString(R.string.about_license),
                        getResources().getStringArray(R.array.about_license_heads),
                        getString(R.string.about_license_body).split("\n\n")));
        findViewById(R.id.row_disclaimer).setOnClickListener(v ->
                DialogKit.showSections(this, getString(R.string.about_disclaimer),
                        getResources().getStringArray(R.array.about_disclaimer_heads),
                        getString(R.string.about_disclaimer_body).split("\n\n")));
        findViewById(R.id.row_privacy).setOnClickListener(v ->
                DialogKit.showSections(this, getString(R.string.about_privacy),
                        getResources().getStringArray(R.array.about_privacy_heads),
                        getString(R.string.about_privacy_body).split("\n\n")));
        findViewById(R.id.row_export_crash).setOnClickListener(v -> exportCrash());
    }

    // ================= 检查更新（v0.89.0）=================

    /**
     * 「检查更新」那行的值。
     *
     * <p>打开页面时<b>不现查</b>：网络往返挂在页面打开路径上，弱网时这一行会先空着再跳变。
     * 静默检查的结果已经落在 Prefs 里，这里只读。
     */
    private void refreshUpdateLabel() {
        TextView v = findViewById(R.id.tv_check_update_value);
        String known = UpdateChecker.knownUpdateToShow(this);
        if (!known.isEmpty()) {
            v.setText(getString(R.string.about_check_update_available, known));
            styleUpdateValue(v, true);
        } else {
            // v1.10.1：无更新 / 未检查过时值留空，右侧只剩那个紫尖角。
            // 原来这里的值就是「›」。既然箭头已经由 SettingsChevron 统一提供，
            // 再把一个字符塞进值里，这一行就会有两个箭头、且大小颜色都不同。
            v.setText("");
            styleUpdateValue(v, false);
        }
    }

    /**
     * 「检查更新」那行的值：有更新时做成实心胶囊，平时是普通灰字。
     *
     * <p>v1.1.0：原来两种情况只差一个字色——全页最该被看见的一行，和「源代码」
     * 「许可协议」长得完全一样，扫过去只会看到三个右对齐的蓝字。现在有更新时
     * 值变成深紫胶囊 + 白字，同一张卡里只有它一块实心色。
     *
     * <p>无更新 / 检查中要把背景和 padding 一起还原，否则胶囊消失但文字还缩在
     * 胶囊留下的内边距里，右侧那列会突出一截。
     */
    private void styleUpdateValue(TextView v, boolean highlighted) {
        float d = getResources().getDisplayMetrics().density;
        int h = Math.round(9 * d);
        int vpad = Math.round(4 * d);
        if (highlighted) {
            v.setBackgroundResource(R.drawable.bg_pill_solid);
            v.setTextColor(getColor(R.color.white));
            v.setPadding(h, vpad, h, vpad);
        } else {
            v.setBackground(null);
            v.setTextColor(getColor(R.color.sub));
            v.setPadding(0, 0, 0, 0);
        }
    }

    private void checkUpdate() {
        TextView value = findViewById(R.id.tv_check_update_value);
        android.view.View row = findViewById(R.id.row_check_update);
        // 关掉点击再查：连续点会起多个线程，最后一个回来的结果覆盖前一个，显示会跳
        row.setEnabled(false);
        value.setText(R.string.about_check_update_checking);
        // 之前可能正高亮着（有更新），开查时先还原成普通灰字
        styleUpdateValue(value, false);

        UpdateChecker.check(this, result -> {
            // v0.91.9：同 SettingsActivity 的节假日检查——回来时页面可能已经关了，
            // 后面既要刷视图又要弹对话框，不判就是 BadTokenException。
            if (isFinishing() || isDestroyed()) return;
            row.setEnabled(true);
            // 2026-12-05：先刷这一行，再决定要不要弹框。
            // 原来这行在 AVAILABLE 分支之后，而那个分支直接 return——用户点空白把
            // 更新框关掉，那一行就一直停在「检查中…」，退出重进才由 onResume 刷回来。
            refreshUpdateLabel();
            if (result == UpdateChecker.Result.AVAILABLE) {
                showUpdateDialog();
                return;
            }
            if (result == UpdateChecker.Result.UP_TO_DATE) {
                // A5（2026-11-10）：原来压在底部版本 / MIT 许可小字上，改应用内提示条
                Hint.show(this,
                        getString(R.string.about_check_update_latest_toast, versionNameOnly()));
            } else {
                showUpdateFailed();
            }
        });
    }

    /**
     * 发现新版本。
     *
     * <p>v1.24.0 起对话框本体搬去 {@link UpdateUi}：首页那行也要弹同一个框，
     * 两份拷贝迟早一处改了另一处没改。
     */
    private void showUpdateDialog() {
        UpdateChecker.Info info = UpdateChecker.lastInfo();
        if (info == null) {
            // AVAILABLE 必然带 info，这里只是兜底：宁可不动，也不要空指针闪退
            refreshUpdateLabel();
            return;
        }
        UpdateUi.show(this, info);
    }

    /**
     * 检查失败。
     *
     * <p>和节假日数据那套一样：说清原因、说明闹钟照常工作、给个「重试」。
     * 更新检查失败是最不影响使用的一种失败，不该只甩一句「网络错误」。
     */
    private void showUpdateFailed() {
        String reason = UpdateChecker.lastFailureReason();
        if (reason == null || reason.isEmpty()) reason = "网络请求未成功";
        DialogKit.showMessage(this,
                getString(R.string.about_update_failed_title),
                getString(R.string.about_update_failed_body, reason),
                getString(R.string.about_update_retry), (d, w) -> checkUpdate(),
                getString(R.string.about_update_ok), null);
    }

    private String versionNameOnly() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "—";
        }
    }

    /**
     * 打开源码页。
     *
     * <p>没有浏览器时不能静默失败——Toast 里给出地址本身，至少能让用户手动抄走。
     */    private void openSource() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "没有可用的浏览器，地址：" + SOURCE_URL, Toast.LENGTH_LONG).show();
        }
    }

    /**
     * 导出崩溃日志。
     *
     * <p>崩溃日志写在 App 内部 {@code files/}（v1.23.36 起；更早是外部私有目录），
     * 用户自己够不到——写是写了，拿不出来，等于没写。这里合并成一份让用户自己选去处。
     *
     * <p>没有崩溃记录时直接说明，不生成空文件——空文件发到 issue 里只会让人困惑。
     */
    private void exportCrash() {
        if (CrashLog.files(this).isEmpty()) {
            DialogKit.showMessage(this, getString(R.string.about_export_crash),
                    getString(R.string.about_crash_none));
            return;
        }
        pendingCrash = CrashLog.merge(this);
        // v0.92.0：与「打工人闹钟-配置-…json」统一成中文前缀，日期也统一成 yyyy-MM-dd_HHmm
        String name = "打工人闹钟-崩溃日志-"
                + new SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(new Date()) + ".txt";
        crashExport.launch(name);
    }


    private void writeCrash(Uri uri) {
        try (OutputStream os = getContentResolver().openOutputStream(uri)) {
            if (os == null) throw new java.io.IOException("openOutputStream 返回 null");
            os.write(pendingCrash.getBytes(StandardCharsets.UTF_8));
            // 用户手里已经有这份文件了：主页不必再提示，日志也不必无限攒着
            Prefs.setCrashSeen(this, CrashLog.latestName(this));
            CrashLog.trim(this, CrashLog.KEEP);
            Toast.makeText(this, R.string.about_crash_done, Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, R.string.about_crash_failed, Toast.LENGTH_LONG).show();
        } finally {
            pendingCrash = null;
        }
    }
}
